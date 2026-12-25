package sixcalls

enum class Phase { ATTRACT, COUNT, DECIDE, RESOLVE, TRAP, RESULT }

data class LoggedCall(val call: Call?, val usedMs: Int)

fun encodeCalls(calls: List<LoggedCall>): String = calls.joinToString(",") { (call, usedMs) ->
    if (call == null) "x:$usedMs" else "${call.lane}${call.play?.ordinal ?: "-"}:$usedMs"
}

/** Throws [IllegalArgumentException] for anything that is not a list of up to six calls. */
fun decodeCalls(line: String): List<LoggedCall> =
    if (line.isEmpty()) emptyList() else line.split(",").map(::loggedCall).also { require(it.size <= ROUNDS) }

private fun loggedCall(code: String): LoggedCall {
    val (call, usedMs) = code.split(":").also { require(it.size == 2) }
    if (call == "x") return LoggedCall(null, usedMs.toInt())
    require(call.length == 2 && call[0] in '0' until '0' + LANES)
    return LoggedCall(Call(call[0] - '0', play(call.substring(1))), usedMs.toInt())
}

private fun play(code: String) = if (code == "-") null else requireNotNull(Play.entries.getOrNull(code.toInt()))

fun replay(seed: Int, calls: List<LoggedCall>): Session =
    Session(generateMatch(seed)).also { session -> calls.forEach { session.submit(it.call, it.usedMs) } }

fun isPlayerName(name: String) = name.isEmpty() || name == HOUSE || name.length == 3 && name.all { it in 'A'..'Z' }

/**
 * What the player's window tells the crowd's window. A match is fully described by its seed and the calls so far,
 * so this short line is enough to rebuild the board, the score and the fight on the other side.
 * In the TRAP phase [seed] and [calls] are the finished match of [rival], and [posted] is the lane of the seventh tap.
 * Between matches [rival] is who can be read next. In the RESULT phase [read] is the bonus of the seventh tap.
 */
data class Feed(
    val source: String,
    val phase: Phase,
    val ageMs: Int,
    val seed: Int = 0,
    val play: Play? = null,
    val calls: List<LoggedCall> = emptyList(),
    val rival: String? = null,
    val posted: Int? = null,
    val read: Int = 0,
) {
    fun encode(): String = listOf(
        VERSION,
        source,
        phase.name,
        ageMs,
        seed,
        play?.ordinal ?: "-",
        encodeCalls(calls),
        rival ?: "-",
        posted ?: "-",
        read
    ).joinToString("|")

    fun replay(): Session = replay(seed, calls)

    companion object {
        private const val VERSION = "six4"

        /** Null for anything that is not a complete, legal feed. */
        fun decode(line: String): Feed? = try {
            val parts = line.split("|")
            require(parts.size == 10 && parts[0] == VERSION)
            Feed(
                source = parts[1],
                phase = Phase.valueOf(parts[2]),
                ageMs = parts[3].toInt().also { require(it >= 0) },
                seed = parts[4].toInt(),
                play = play(parts[5]),
                calls = decodeCalls(parts[6]),
                rival = parts[7].takeIf { it != "-" }?.also { require(isPlayerName(it)) },
                posted = parts[8].takeIf { it != "-" }?.toInt()?.also { require(it in 0 until LANES) },
                read = parts[9].toInt().also { require(it in 0..READ_BEST) },
            )
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}

/**
 * The place this player still reaches by making the best call, instantly, from here on, and reading the rival right.
 * It comes from playing the rest of the match out, so the crowd is never shown stakes that cannot happen.
 */
fun placeStillPossible(session: Session, ratings: List<Int>): Int {
    val rest = Session(session.match)
    session.records.forEach { rest.submit(it.outcome.call, it.usedMs) }
    while (!rest.state.finished) rest.submit(rest.solver.best(rest.state), 0)
    val best = rest.report(READ_BASE).rating
    return ratings.count { it >= best } + 1
}
