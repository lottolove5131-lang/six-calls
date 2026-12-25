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

data class Match(val seed: Int, val scenes: List<Scene>, val perfect: Int)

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
        if (isFair(scenes)) return Match(seed, scenes, Solver(scenes).perfect)
    }
    error("No fair match for seed $seed")
}

private fun isFair(scenes: List<Scene>): Boolean {
    val perfect = Solver(scenes).perfect
    return HABIT_LIMITS.all { (habit, limit) -> playOut(scenes, habit.choose) * 100 <= perfect * limit }
}

const val LONGEST_TRAVEL = 6

/** One time in this many, a later call is as simple as it looks. Otherwise the call number would give the trap away. */
private const val HONEST_ONE_IN = 4

private fun generateScene(dice: Dice, round: Int): Scene {
    val honest = round >= 2 && dice.next(1, HONEST_ONE_IN) == 1
    while (true) {
        val values = dice.shuffle(listOf(100, 200, 300))
        val scene = Scene(values.map { generateLane(dice, it, round) })
        val shape = if (honest) looksRightAndIs(scene, round) else fitsTheCurve(scene, round)
        if (shape && alwaysPlayable(scene, round)) return scene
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

/** However the match has gone so far, at least one lane can be taken without spending a play. */
fun alwaysPlayable(scene: Scene, round: Int): Boolean = possibleAlerts(round).all { alert ->
    (0 until LANES).any { resolve(MatchState(round = round, alert = alert), scene, Call(it)).taken }
}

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
