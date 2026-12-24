package sixcalls

enum class Phase { ATTRACT, COUNT, DECIDE, RESOLVE, TRAP, RESULT }

data class LoggedCall(val call: Call?, val usedMs: Int)

/**
 * What the player's window tells the crowd's window. A match is fully described by its seed and the calls so far,
 * so this short line is enough to rebuild the board, the score and the fight on the other side.
 * [trap] is who guards the last call of that match. In the TRAP phase [seed] is already the next player's match,
 * and between matches [trap] is what waits for the next player.
 */
data class Feed(
    val source: String,
    val phase: Phase,
    val ageMs: Int,
    val seed: Int = 0,
    val play: Play? = null,
    val calls: List<LoggedCall> = emptyList(),
    val trap: Trap? = null,
) {
    fun encode(): String {
        val log = calls.joinToString(",") { (call, usedMs) ->
            if (call == null) "x:$usedMs" else "${call.lane}${call.play?.ordinal ?: "-"}:$usedMs"
        }
        return listOf(
            VERSION,
            source,
            phase.name,
            ageMs,
            seed,
            play?.ordinal ?: "-",
            log,
            trap?.let { "${it.lane}${it.by}" } ?: "-").joinToString("|")
    }

    fun replay(): Session {
        val session = Session(generateMatch(seed).guardedBy(trap))
        calls.forEach { session.submit(it.call, it.usedMs) }
        return session
    }

    companion object {
        private const val VERSION = "six3"

        /** Null for anything that is not a complete, legal feed. */
        fun decode(line: String): Feed? = try {
            val parts = line.split("|")
            require(parts.size == 8 && parts[0] == VERSION)
            Feed(
                source = parts[1],
                phase = Phase.valueOf(parts[2]),
                ageMs = parts[3].toInt().also { require(it >= 0) },
                seed = parts[4].toInt(),
                play = play(parts[5]),
                calls = if (parts[6].isEmpty()) emptyList() else parts[6].split(",").map(::loggedCall)
                    .also { require(it.size <= ROUNDS) },
                trap = trap(parts[7]),
            )
        } catch (_: IllegalArgumentException) {
            null
        }

        private fun play(code: String) = if (code == "-") null else requireNotNull(Play.entries.getOrNull(code.toInt()))

        private fun trap(code: String): Trap? {
            if (code == "-") return null
            require(code.isNotEmpty() && code[0] in '0' until '0' + LANES)
            return Trap(
                code[0] - '0',
                code.drop(1)
                    .also { name -> require(name.isEmpty() || (name.length == 3 && name.all { it in 'A'..'Z' })) })
        }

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
