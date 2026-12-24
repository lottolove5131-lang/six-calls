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
        val perfect = Solver(scenes).perfect
        val fair = HABIT_LIMITS.all { (habit, limit) -> playOut(scenes, habit.choose) * 100 <= perfect * limit }
        if (fair) return Match(seed, scenes, perfect)
    }
    error("No fair match for seed $seed")
}

private fun generateScene(dice: Dice, round: Int): Scene {
    while (true) {
        val values = dice.shuffle(listOf(100, 200, 300))
        val scene = Scene(values.map { generateLane(dice, it, round) })
        if (alwaysPlayable(scene, round) && worthReading(scene, round)) return scene
    }
}

private fun generateLane(dice: Dice, value: Int, round: Int): Lane {
    val travel = dice.next(2, 6)
    if (round == 0) return Lane(value, dice.next(1, 6), 0, 0, travel)
    val backup = if (dice.next(1, 5) == 1) 0 else dice.next(1, 4)
    val backupTime = if (backup == 0) 0 else dice.next(1, 6)
    return Lane(value, dice.next(1, 5), backup, backupTime, travel)
}

/** However the match has gone so far, at least one lane can be taken without a play. */
fun alwaysPlayable(scene: Scene, round: Int): Boolean {
    val squads = if (round == 0) listOf(FULL_SQUAD) else listOf(FULL_SQUAD, SHORT_SQUAD)
    val alerts = if (round == 0) listOf(null) else listOf(null, 0, 1, 2)
    return squads.all { squad ->
        alerts.all { alert ->
            val state = MatchState(round = round, squad = squad, alert = alert)
            (0 until LANES).any { resolve(state, scene, Call(it)).taken }
        }
    }
}

/** After the opening round, at least one lane must look different from what it turns out to be. */
private fun worthReading(scene: Scene, round: Int): Boolean {
    if (round == 0) return scene.lanes.any { it.guards >= FULL_SQUAD }
    val trap = scene.lanes.any { it.guards < FULL_SQUAD && it.backupTime <= it.travel && it.guards + it.backup >= FULL_SQUAD }
    val opening = scene.lanes.any { it.guards < FULL_SQUAD && it.backupTime > it.travel && it.guards + it.backup >= FULL_SQUAD }
    return trap || opening
}
