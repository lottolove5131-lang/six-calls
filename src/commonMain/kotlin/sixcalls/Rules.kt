package sixcalls

const val ROUNDS = 6
const val LANES = 3
const val FULL_SQUAD = 5
const val SHORT_SQUAD = 4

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

/** [alert] is the lane called last round: the rivals post one extra guard there. */
data class MatchState(
    val round: Int = 0,
    val squad: Int = FULL_SQUAD,
    val alert: Int? = null,
    val plays: Set<Play> = Play.entries.toSet(),
    val points: Int = 0,
) {
    val finished get() = round >= ROUNDS
}

/** The lane after the extra guard and the chosen play are applied. This is exactly what the board shows. */
data class LaneView(
    val value: Int,
    val guards: Int,
    val expected: Boolean,
    val backup: Int,
    val backupTime: Int,
    val travel: Int,
) {
    val backupInTime get() = backup > 0 && backupTime <= travel
    val defenders get() = guards + if (backupInTime) backup else 0
}

data class Outcome(
    val call: Call?,
    val attackers: Int,
    val view: LaneView?,
    val taken: Boolean,
    val points: Int,
)

fun viewLane(state: MatchState, scene: Scene, lane: Int, play: Play?): LaneView {
    val base = scene.lanes[lane]
    val expected = state.alert == lane
    val posted = base.guards + if (expected) 1 else 0
    return LaneView(
        value = if (play == Play.DOUBLE) base.value * 2 else base.value,
        guards = if (play == Play.FEINT) maxOf(0, posted - 2) else posted,
        expected = expected,
        backup = base.backup,
        backupTime = base.backupTime,
        travel = if (play == Play.SPRINT) maxOf(1, base.travel - 2) else base.travel,
    )
}

/** You take a lane when you arrive with more players than the rivals have there. A null call is a missed clock. */
fun resolve(state: MatchState, scene: Scene, call: Call?): Outcome {
    if (call == null) return Outcome(null, state.squad, null, taken = false, points = 0)
    require(call.play == null || call.play in state.plays) { "${call.play} was already used" }
    val view = viewLane(state, scene, call.lane, call.play)
    val taken = state.squad > view.defenders
    return Outcome(call, state.squad, view, taken, if (taken) view.value else 0)
}

fun advance(state: MatchState, outcome: Outcome) = MatchState(
    round = state.round + 1,
    squad = if (outcome.taken) FULL_SQUAD else SHORT_SQUAD,
    alert = outcome.call?.lane,
    plays = outcome.call?.play?.let { state.plays - it } ?: state.plays,
    points = state.points + outcome.points,
)

fun legalCalls(state: MatchState): List<Call> =
    (0 until LANES).flatMap { lane -> listOf(Call(lane)) + state.plays.map { Call(lane, it) } }
