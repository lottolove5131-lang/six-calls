package sixcalls

private val CLOCKS_MS = listOf(15_000, 12_000, 10_000, 9_000, 8_000, 8_000)
const val RESOLVE_MS = 4_000
const val COUNT_IN_MS = 3_000

fun clockMs(round: Int) = CLOCKS_MS[round]

val LONGEST_MATCH_MS = COUNT_IN_MS + (0 until ROUNDS).sumOf { clockMs(it) + RESOLVE_MS }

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

    fun report(): Report {
        check(state.finished) { "The match is still running" }
        return buildReport(match, records)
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

/** 0 to 1000: 900 for points against the best possible match, 100 for speed on lanes taken. */
fun rating(points: Int, perfect: Int, records: List<RoundRecord>): Int {
    val accuracy = points * 900 / perfect
    val speed = records.withIndex().filter { it.value.outcome.taken }
        .sumOf { (round, record) -> (clockMs(round) - record.usedMs) * 1000L / clockMs(round) }
    return accuracy + (speed * 100 / (ROUNDS * 1000L)).toInt()
}

private fun buildReport(match: Match, records: List<RoundRecord>): Report {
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
        rating = rating(points, match.perfect, records),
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
            CoachStyle("The Overthinker", "The clock beat you on $missed calls.", "A lost lane costs the same as no call. Guess.")
        big >= 4 ->
            CoachStyle("The Big-Game Caller", "You went for the 300 lane $big times.", if (doubled) "Now try a 200 lane they are not watching." else "Save Double for a 300 lane that is already open.")
        repeats >= 3 ->
            CoachStyle("The Hammer", "You called the same lane twice running $repeats times.", "They add a guard where you just were. Move.")
        small >= 3 ->
            CoachStyle("The Banker", "You took the 100 lane $small times.", "Look for big backup that arrives after you do.")
        playsUsed <= 1 ->
            CoachStyle("The Purist", "You used $playsUsed of 3 plays.", "Unused plays are worth nothing at the end.")
        average < 3_500 ->
            CoachStyle("The Quick Trigger", "$seconds per call on average.", "Spend one more second counting their backup.")
        else ->
            CoachStyle("The Reader", "$seconds per call, $playsUsed plays used, no lane overplayed.", "Next: plan which lane you want two calls from now.")
    }
}

/** One sentence built only from numbers that were on the board. */
fun explain(outcome: Outcome): String {
    val view = outcome.view ?: return "No call before the clock ran out. One player sits out the next call."
    val us = outcome.attackers
    val them = view.defenders
    val lead = view.travel - view.backupTime
    val closeCall = us <= view.guards + view.backup && lead == -1
    return when {
        outcome.taken && closeCall -> "Just in time! Their backup was 1s too late."
        outcome.taken && view.backup > 0 -> "$us beats $them. Their backup was still ${-lead}s away.".takeIf { !view.backupInTime }
            ?: "$us beats $them, even with their backup there."
        outcome.taken -> "$us beats $them."
        view.backupInTime && us > view.guards && lead == 0 -> "Backup arrived when you did. $us against $them."
        view.backupInTime && us > view.guards -> "Backup got there ${lead}s before you. $us against $them."
        us == them -> "$us against $them. You need more, not equal."
        else -> "$us against $them. Too many guards."
    }
}
