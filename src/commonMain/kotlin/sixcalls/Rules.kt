package sixcalls

const val ROUNDS = 6
const val LANES = 3
const val SQUAD = 5

/** A lane as drawn on the board. Times are in seconds. */
data class Lane(
    val value: Int,
    val guards: Int,
    val backup: Int,
    val backupTime: Int,
    val travel: Int,
)

data class Scene(val lanes: List<Lane>)

enum class Play(val title: String, val effect: String) {
    SPRINT("Sprint", "Arrive 2s sooner"),
    FEINT("Feint", "2 guards leave"),
    DOUBLE("Double", "Points ×2"),
}

data class Call(val lane: Int, val play: Play? = null)

/** How many guards the seventh tap posts. */
const val POSTED_GUARDS = 2

/**
 * [alert] is the lane called last round, where red adds 1 guard. [posted] is only used by the seventh tap:
 * the lane where the reader put [POSTED_GUARDS] more.
 */
data class MatchState(
    val round: Int = 0,
    val alert: Int? = null,
    val plays: Set<Play> = Play.entries.toSet(),
    val points: Int = 0,
    val posted: Int? = null,
) {
    val finished get() = round >= ROUNDS
}

/** The lane after the extra guards and the chosen play are applied. This is exactly what the board shows. */
data class LaneView(
    val value: Int,
    val guards: Int,
    val extra: Int,
    val backup: Int,
    val backupTime: Int,
    val travel: Int,
) {
    val expected get() = extra > 0
    val backupInTime get() = backup > 0 && backupTime <= travel
    val defenders get() = guards + if (backupInTime) backup else 0
}

data class Outcome(
    val call: Call?,
    val view: LaneView?,
    val taken: Boolean,
    val points: Int,
) {
    /** How many more players you had than they did. Zero or less loses. */
    val margin get() = if (view == null) 0 else SQUAD - view.defenders
}

fun viewLane(state: MatchState, scene: Scene, lane: Int, play: Play?): LaneView {
    val base = scene.lanes[lane]
    val extra = (if (state.alert == lane) 1 else 0) + (if (state.posted == lane) POSTED_GUARDS else 0)
    val standing = base.guards + extra
    return LaneView(
        value = if (play == Play.DOUBLE) base.value * 2 else base.value,
        guards = if (play == Play.FEINT) maxOf(0, standing - 2) else standing,
        extra = extra,
        backup = base.backup,
        backupTime = base.backupTime,
        travel = if (play == Play.SPRINT) maxOf(1, base.travel - 2) else base.travel,
    )
}

/** You take a lane when you arrive with more players than the rivals have there. A null call is a missed clock. */
fun resolve(state: MatchState, scene: Scene, call: Call?): Outcome {
    if (call == null) return Outcome(null, null, taken = false, points = 0)
    require(call.play == null || call.play in state.plays) { "${call.play} is already used" }
    val view = viewLane(state, scene, call.lane, call.play)
    val taken = SQUAD > view.defenders
    return Outcome(call, view, taken, if (taken) view.value else 0)
}

fun advance(state: MatchState, outcome: Outcome) = MatchState(
    round = state.round + 1,
    alert = outcome.call?.lane,
    plays = outcome.call?.play?.let { state.plays - it } ?: state.plays,
    points = state.points + outcome.points,
)

fun legalCalls(state: MatchState): List<Call> =
    (0 until LANES).flatMap { lane -> listOf(Call(lane)) + state.plays.map { Call(lane, it) } }
