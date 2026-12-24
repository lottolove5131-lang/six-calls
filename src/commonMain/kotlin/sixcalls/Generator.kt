package sixcalls

/** Small xorshift generator, so a seed gives the same match on every platform. */
class Dice(seed: Int) {
    private var s = if (seed == 0) 0x1F123BB5 else seed

    fun next(from: Int, to: Int): Int {
        s = s xor (s shl 13)
        s = s xor (s ushr 17)
        s = s xor (s shl 5)
        return from + ((s ushr 1) % (to - from + 1))
    }

    fun shuffle(items: List<Int>): List<Int> {
        val out = items.toMutableList()
        for (i in out.lastIndex downTo 1) {
            val j = next(0, i)
            out[i] = out[j].also { out[j] = out[i] }
        }
        return out
    }
}

data class Match(val seed: Int, val scenes: List<Scene>, val perfect: Int, val trap: Trap? = null) {
    /** The same boards with the last call guarded by the player before. The best possible score moves with it. */
    fun guardedBy(trap: Trap?) = copy(trap = trap, perfect = Solver(scenes, trap).perfect)
}

/** Nobody before you, or two guards in any of the lanes. */
val possibleTraps: List<Trap?> = listOf(null) + List(LANES) { Trap(it) }

/** Upper limits, as a percentage of perfect, for how well each habit may score. */
val HABIT_LIMITS = mapOf(
    Habit.FEWEST_GUARDS to 55,
    Habit.BIGGEST_PRIZE to 55,
    Habit.SMALLEST_PRIZE to 40,
    Habit.BEST_WITHOUT_PLAYS to 80,
)

fun generateMatch(seed: Int): Match {
    val dice = Dice(seed)
    repeat(20_000) {
        val scenes = List(ROUNDS) { round -> generateScene(dice, round) }
        if (possibleTraps.all { isFair(scenes, it) }) return Match(seed, scenes, Solver(scenes).perfect)
    }
    error("No fair match for seed $seed")
}

private fun isFair(scenes: List<Scene>, trap: Trap?): Boolean {
    val perfect = Solver(scenes, trap).perfect
    return HABIT_LIMITS.all { (habit, limit) -> playOut(scenes, trap, habit.choose) * 100 <= perfect * limit }
}

const val LONGEST_TRAVEL = 6

/** One time in this many, a later call is as simple as it looks. Otherwise the call number would give the trap away. */
private const val HONEST_ONE_IN = 4

/** One time in this many, the next player's play changes nothing. Otherwise first sight would always be wrong. */
private const val PLAIN_ONE_IN = 5

private fun generateScene(dice: Dice, round: Int): Scene {
    val honest = round >= 2 && dice.next(1, HONEST_ONE_IN) == 1
    val last = if (round == ROUNDS - 1) LastCall(dice) else null
    while (true) {
        val values = dice.shuffle(listOf(100, 200, 300))
        val scene = Scene(values.map { generateLane(dice, it, round) }, last?.play)
        // The quick checks come first: most drawings fail one of them.
        val shape = if (honest) looksRightAndIs(scene, round) else fitsTheCurve(scene, round)
        if (shape && (last == null || last.fits(scene) && trapIsAChoice(scene)) && alwaysPlayable(
                scene,
                round
            )
        ) return scene
    }
}

/**
 * What kind of read the seventh tap asks for, settled before any lane is drawn. Mostly the lane that is best
 * at first sight is the wrong one to guard, because the next player has a play for a better one.
 */
private class LastCall(dice: Dice) {
    private val plain = dice.next(1, PLAIN_ONE_IN) == 1
    val play = if (plain || dice.next(1, 2) == 1) Play.SPRINT else Play.FEINT
    private val prize = if (dice.next(1, 2) == 1) 200 else 300

    fun fits(scene: Scene): Boolean {
        val wanted = wantedLane(scene)
        return scene.lanes[wanted].value == prize && (wanted == bestLane(
            MatchState(round = ROUNDS - 1),
            scene
        )) == plain
    }
}

private fun generateLane(dice: Dice, value: Int, round: Int): Lane {
    val travel = dice.next(2, LONGEST_TRAVEL)
    if (round == 0) return Lane(value, dice.next(1, 6), 0, 0, travel)
    val backup = if (dice.next(1, 5) == 1) 0 else dice.next(1, 4)
    val backupTime = if (backup == 0) 0 else dice.next(1, 6)
    return Lane(value, dice.next(1, 5), backup, backupTime, travel)
}

/** Every lane the rivals could be expecting you in when this round starts. */
fun possibleAlerts(round: Int): List<Int?> = if (round == 0) listOf(null) else listOf(null, 0, 1, 2)

/** Every way the extra guards can stand when this round starts, including the ones a player posted. */
fun possibleStates(round: Int): List<MatchState> =
    possibleAlerts(round).map { MatchState(round = round, alert = it) } +
            if (round == ROUNDS - 1) possibleTraps.filterNotNull()
                .map { MatchState(round = round, alert = it.lane, trap = it) } else emptyList()

/** However the match has gone so far, at least one lane can be taken without spending a play of your own. */
fun alwaysPlayable(scene: Scene, round: Int): Boolean = possibleStates(round).all { state ->
    (0 until LANES).any { bestIn(state.copy(plays = emptySet()), scene, it) > 0 }
}

private fun mostPoints(state: MatchState, scene: Scene) = (0 until LANES).maxOf { bestIn(state, scene, it) }

/** The lane worth most to the next player on their last call, with the play they will have there. */
fun wantedLane(scene: Scene): Int = (0 until LANES).maxBy { bestIn(MatchState(round = ROUNDS - 1), scene, it) }

/** Points that two guards in [lane] take away from the best last call the next player can make. */
fun trapCost(scene: Scene, lane: Int): Int {
    val last = MatchState(round = ROUNDS - 1)
    return mostPoints(last, scene) - mostPoints(last.copy(alert = lane, trap = Trap(lane)), scene)
}

/** One lane hurts the next player and another does not, so where the guards go is a real decision. */
fun trapIsAChoice(scene: Scene): Boolean =
    (0 until LANES).map { trapCost(scene, it) }.let { it.max() > 0 && it.min() == 0 }

/** The lane a first-time player reaches for: the one that looks emptiest right now. */
fun emptiestLane(state: MatchState, scene: Scene): Int =
    (0 until LANES).minBy { viewLane(state, scene, it, null).guards * 1000 - scene.lanes[it].value }

/** The most points on the board without spending a play. */
fun bestLane(state: MatchState, scene: Scene): Int =
    (0 until LANES).maxBy { resolve(state, scene, Call(it)).points }

/** Seconds between their backup and you. Positive means they were first. */
private fun lead(lane: Lane) = lane.travel - lane.backupTime

private fun Lane.isTrap() = guards < SQUAD && backup > 0 && lead(this) >= 0 && guards + backup >= SQUAD
private fun Lane.looksShutButIsOpen() = guards < SQUAD && lead(this) < 0 && guards + backup >= SQUAD

/** The emptiest lane is the right one, with a trap or a late backup elsewhere to make you wonder. */
fun looksRightAndIs(scene: Scene, round: Int): Boolean {
    val calm = MatchState(round = round)
    val emptiest = emptiestLane(calm, scene)
    return emptiest == bestLane(calm, scene) && scene.lanes.withIndex()
        .any { (lane, it) -> lane != emptiest && (it.isTrap() || it.looksShutButIsOpen()) }
}

/**
 * Calls 1 and 2: the emptiest lane is the right answer, whatever happened before.
 * Calls 3 and 4: the emptiest lane is a trap, and the backup beats you there by 2 seconds or more.
 * Calls 5 and 6: the trap closes by 1 second or less, and the best lane is one that opens by 1 second.
 */
fun fitsTheCurve(scene: Scene, round: Int): Boolean {
    val calm = MatchState(round = round)
    val emptiest = scene.lanes[emptiestLane(calm, scene)]
    return when (round) {
        0, 1 -> possibleAlerts(round).all { alert ->
            val state = MatchState(round = round, alert = alert)
            emptiestLane(state, scene) == bestLane(state, scene) && scene.lanes.any { it.guards >= SQUAD }
        }

        2, 3 -> emptiest.isTrap() && lead(emptiest) >= 2
        else -> {
            val best = scene.lanes[bestLane(calm, scene)]
            emptiest.isTrap() && lead(emptiest) <= 1 && best.looksShutButIsOpen() && lead(best) == -1
        }
    }
}
