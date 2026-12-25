package sixcalls

private val CLOCKS_MS = listOf(14_000, 11_000, 10_000, 9_000, 8_000, 8_000)
const val READ_MS = 900

/** Time for the seventh tap, then time to see whether it was right. */
const val TRAP_MS = 10_000
const val TRAP_READ_MS = 1_800
const val COUNT_IN_MS = 3_000

/** A right read adds this to the rating, and more if the call you stopped was going to pay. */
const val READ_BASE = 10
const val READ_BEST = 50

/** Stopping someone on their way to 300 is worth more than catching them where red would have held anyway. */
fun readBonus(stopped: Int): Int = minOf(READ_BEST, READ_BASE + stopped / 10)

fun clockMs(round: Int) = CLOCKS_MS[round]

/** The fight, then time to read the result. Short roads are over sooner. */
fun resolveMs(record: RoundRecord) =
    (record.outcome.view?.let(::settledMs) ?: 0) + READ_MS

val LONGEST_MATCH_MS =
    COUNT_IN_MS + (0 until ROUNDS).sumOf { clockMs(it) + LONGEST_TRAVEL * STEP_MS + FIGHT_MS + READ_MS } +
            TRAP_MS + LONGEST_TRAVEL * STEP_MS + FIGHT_MS + TRAP_READ_MS

data class RoundRecord(val state: MatchState, val scene: Scene, val outcome: Outcome, val usedMs: Int)

/** One player's match. Holds no timers, so the same calls always give the same result. */
class Session(val match: Match) {
    val solver = Solver(match.scenes)
    var state = MatchState()
        private set
    private val log = mutableListOf<RoundRecord>()
    val records: List<RoundRecord> get() = log
    val scene get() = match.scenes[state.round]

    fun submit(call: Call?, usedMs: Int): RoundRecord {
        check(!state.finished) { "The match is over" }
        val record = RoundRecord(state, scene, resolve(state, scene, call), usedMs.coerceIn(0, clockMs(state.round)))
        log += record
        state = advance(state, record.outcome)
        return record
    }

    /** [read] is the bonus of the seventh tap, 0 if it was wrong. */
    fun report(read: Int = 0): Report {
        check(state.finished) { "The match is still running" }
        return buildReport(match, records, read)
    }
}

data class CoachStyle(val name: String, val evidence: String, val tip: String)

/** The round where the most points were left on the board, judged only from what that round showed. */
data class VisibleMiss(val round: Int, val better: Call, val gain: Int)

data class Report(
    val points: Int,
    val perfect: Int,
    val rating: Int,
    val lanesTaken: Int,
    val style: CoachStyle,
    val visibleMiss: VisibleMiss?,
)

/** 0 to 1000: 850 for points against the best possible match, 100 for speed on lanes taken, up to 50 for the seventh tap. */
fun rating(points: Int, perfect: Int, records: List<RoundRecord>, read: Int): Int {
    val accuracy = points * 850 / perfect
    val speed = records.withIndex().filter { it.value.outcome.taken }
        .sumOf { (round, record) -> (clockMs(round) - record.usedMs) * 1000L / clockMs(round) }
    return accuracy + (speed * 100 / (ROUNDS * 1000L)).toInt() + read
}

private fun buildReport(match: Match, records: List<RoundRecord>, read: Int): Report {
    val points = records.sumOf { it.outcome.points }
    val miss = records.withIndex().map { (round, record) ->
        val plays = listOf(null, record.outcome.call?.play).distinct()
        val (better, available) = plays.flatMap { play -> (0 until LANES).map { Call(it, play) } }
            .map { it to resolve(record.state, record.scene, it).points }
            .maxBy { it.second }
        VisibleMiss(round, better, available - record.outcome.points)
    }.maxBy { it.gain }.takeIf { it.gain > 0 }
    return Report(
        points = points,
        perfect = match.perfect,
        rating = rating(points, match.perfect, records, read),
        lanesTaken = records.count { it.outcome.taken },
        style = coachStyle(points, match.perfect, records),
        visibleMiss = miss,
    )
}

fun coachStyle(points: Int, perfect: Int, records: List<RoundRecord>): CoachStyle {
    val called = records.filter { it.outcome.call != null }
    val missed = records.size - called.size
    val prizes = called.map { it.scene.lanes[it.outcome.call!!.lane].value }
    val big = prizes.count { it == 300 }
    val small = prizes.count { it == 100 }
    val repeats = called.count { it.state.alert == it.outcome.call!!.lane }
    val playsUsed = called.count { it.outcome.call!!.play != null }
    val doubled = called.any { it.outcome.taken && it.outcome.call!!.play == Play.DOUBLE }
    val average = if (called.isEmpty()) 0 else called.sumOf { it.usedMs } / called.size
    val seconds = "${average / 1000}.${average % 1000 / 100}s"
    return when {
        points * 100 >= perfect * 95 ->
            CoachStyle("The Mastermind", "$points of $perfect possible points.", "Nothing left to fix. Do it faster.")

        missed >= 2 ->
            CoachStyle(
                "The Overthinker",
                "The clock beat you on $missed calls.",
                "A lost lane scores the same as no call. Guess."
            )

        big >= 4 ->
            CoachStyle(
                "The Big-Game Caller",
                "You went for the 300 lane $big times.",
                if (doubled) "Now try a 200 lane they are not watching." else "Save Double for a 300 lane that is already open."
            )

        repeats >= 3 ->
            CoachStyle(
                "The Hammer",
                "You called the same lane twice running $repeats times.",
                "They add a guard where you just were. Move."
            )

        small >= 3 ->
            CoachStyle(
                "The Banker",
                "You took the 100 lane $small times.",
                "Look for big backup that arrives after you do."
            )

        playsUsed <= 1 ->
            CoachStyle("The Purist", "You used $playsUsed of 3 plays.", "Unused plays are worth nothing at the end.")

        average < 3_500 ->
            CoachStyle(
                "The Quick Trigger",
                "$seconds per call on average.",
                "Spend one more second counting their backup."
            )

        else ->
            CoachStyle(
                "The Reader",
                "$seconds per call, $playsUsed plays used, no lane overplayed.",
                "Next: plan which lane you want two calls from now."
            )
    }
}
