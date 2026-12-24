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

/** How many guards the previous player posts on the next player's last call. */
const val TRAP_GUARDS = 2

/** The seventh tap: a lane on the next player's last call, guarded by the player before them. */
data class Trap(val lane: Int, val by: String = "") {
    val owner get() = by.ifEmpty { "the last player" }
    val ownerTitle get() = by.ifEmpty { "The last player" }
}

/**
 * [alert] is the lane with extra guards. That is the lane called last round, except on the last call
 * when the player before you set a [trap]: then it is the lane they chose.
 */
data class MatchState(
    val round: Int = 0,
    val alert: Int? = null,
    val plays: Set<Play> = Play.entries.toSet(),
    val points: Int = 0,
    val trap: Trap? = null,
) {
    val finished get() = round >= ROUNDS

    /** This call is guarded by the player before you. */
    val isDuel get() = trap != null && round == ROUNDS - 1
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
    val extra = if (state.alert != lane) 0 else if (state.isDuel) TRAP_GUARDS else 1
    val posted = base.guards + extra
    return LaneView(
        value = if (play == Play.DOUBLE) base.value * 2 else base.value,
        guards = if (play == Play.FEINT) maxOf(0, posted - 2) else posted,
        extra = extra,
        backup = base.backup,
        backupTime = base.backupTime,
        travel = if (play == Play.SPRINT) maxOf(1, base.travel - 2) else base.travel,
    )
}

/** You take a lane when you arrive with more players than the rivals have there. A null call is a missed clock. */
fun resolve(state: MatchState, scene: Scene, call: Call?): Outcome {
    if (call == null) return Outcome(null, null, taken = false, points = 0)
    require(call.play == null || call.play in state.plays) { "${call.play} was already used" }
    val view = viewLane(state, scene, call.lane, call.play)
    val taken = SQUAD > view.defenders
    return Outcome(call, view, taken, if (taken) view.value else 0)
}

fun advance(state: MatchState, outcome: Outcome) = MatchState(
    round = state.round + 1,
    alert = if (state.round + 1 == ROUNDS - 1 && state.trap != null) state.trap.lane else outcome.call?.lane,
    plays = outcome.call?.play?.let { state.plays - it } ?: state.plays,
    points = state.points + outcome.points,
    trap = state.trap,
)

fun legalCalls(state: MatchState): List<Call> =
    (0 until LANES).flatMap { lane -> listOf(Call(lane)) + state.plays.map { Call(lane, it) } }
