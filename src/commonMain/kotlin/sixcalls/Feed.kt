package sixcalls

enum class Phase { ATTRACT, COUNT, DECIDE, RESOLVE, RESULT }

data class LoggedCall(val call: Call?, val usedMs: Int)

/**
 * What the player's window tells the crowd's window. A match is fully described by its seed and the calls so far,
 * so this short line is enough to rebuild the board, the score and the fight on the other side.
 */
data class Feed(
    val source: String,
    val phase: Phase,
    val ageMs: Int,
    val seed: Int = 0,
    val play: Play? = null,
    val calls: List<LoggedCall> = emptyList(),
) {
    fun encode(): String {
        val log = calls.joinToString(",") { (call, usedMs) ->
            if (call == null) "x:$usedMs" else "${call.lane}${call.play?.ordinal ?: "-"}:$usedMs"
        }
        return listOf(VERSION, source, phase.name, ageMs, seed, play?.ordinal ?: "-", log).joinToString("|")
    }

    fun replay(): Session {
        val session = Session(generateMatch(seed))
        calls.forEach { session.submit(it.call, it.usedMs) }
        return session
    }

    companion object {
        private const val VERSION = "six1"

        /** Null for anything that is not a complete, legal feed. */
        fun decode(line: String): Feed? = try {
            val parts = line.split("|")
            require(parts.size == 7 && parts[0] == VERSION)
            Feed(
                source = parts[1],
                phase = Phase.valueOf(parts[2]),
                ageMs = parts[3].toInt().also { require(it >= 0) },
                seed = parts[4].toInt(),
                play = play(parts[5]),
                calls = if (parts[6].isEmpty()) emptyList() else parts[6].split(",").map(::loggedCall).also { require(it.size <= ROUNDS) },
            )
        } catch (_: IllegalArgumentException) {
            null
        }

        private fun play(code: String) = if (code == "-") null else requireNotNull(Play.entries.getOrNull(code.toInt()))

        private fun loggedCall(code: String): LoggedCall {
            val (call, usedMs) = code.split(":").also { require(it.size == 2) }
            if (call == "x") return LoggedCall(null, usedMs.toInt())
            require(call.length == 2 && call[0] in '0' until '0' + LANES)
            return LoggedCall(Call(call[0] - '0', play(call.substring(1))), usedMs.toInt())
        }
    }
}

/**
 * The place this player still reaches by making the best call, instantly, from here on.
 * It comes from playing the rest of the match out, so the crowd is never shown stakes that cannot happen.
 */
fun placeStillPossible(session: Session, ratings: List<Int>): Int {
    val rest = Session(session.match)
    session.records.forEach { rest.submit(it.outcome.call, it.usedMs) }
    while (!rest.state.finished) rest.submit(rest.solver.best(rest.state), 0)
    val best = rest.report().rating
    return ratings.count { it >= best } + 1
}
