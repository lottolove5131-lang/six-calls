package sixcalls

import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** Real time for one second of travel on the board. */
const val STEP_MS = 100
const val FIGHT_MS = 700

/** Half the width of the gate, in seconds of travel. */
const val GATE = 1.2

/** Backup that was in time stands in the gate before you, so you only ever press the line, never break through. */
private const val AMBUSH_PRESS = 0.2

enum class Side { US, THEM }

/**
 * One player on a lane. [x] runs along the lane in seconds of travel with the gate at zero,
 * [y] runs across it from -1 to 1. [fall] goes from 0 (standing) to 1 (out of the fight).
 */
data class Fighter(val side: Side, val x: Double, val y: Double, val fall: Double = 0.0, val lift: Double = 0.0)

/** [flag] is 0 while the rivals hold the gate and 1 once it is yours. [fight] runs from 0 to 1. */
data class Shot(val fighters: List<Fighter>, val flag: Double, val fight: Double) {
    fun standing(side: Side) = fighters.count { it.side == side && it.fall < 0.5 }
}

fun fightStartMs(view: LaneView) = view.travel * STEP_MS
fun settledMs(view: LaneView) = fightStartMs(view) + FIGHT_MS

/**
 * Where everyone is, [ms] after the call. It has no memory, so a screen that joins late shows the right picture.
 * Players pair off and cancel out, and whoever is left over has the gate: the picture is the arithmetic.
 */
fun stage(outcome: Outcome, ms: Double): Shot {
    val view = requireNotNull(outcome.view) { "Nobody moved" }
    val seconds = ms / STEP_MS
    val fight = ((ms - fightStartMs(view)) / FIGHT_MS).coerceIn(0.0, 1.0)
    val clash = clashLine(outcome, fight)
    val arrived = seconds >= view.travel
    val pairs = minOf(SQUAD, view.defenders)

    val us = List(SQUAD) { index ->
        val spot = formation(index, SQUAD)
        val x = if (arrived) clash - 0.3 - spot.first else -GATE - (view.travel - seconds) - spot.first
        fighter(Side.US, x, spot.second, knockout(outcome, index, pairs, fight), index)
    }
    val guards = List(view.guards) { index ->
        val spot = formation(index, view.guards)
        val post = 0.1 + spot.first
        val x = if (arrived) post + (clash + 0.3 + spot.first - post) * ease(fight * 4) else post
        fighter(Side.THEM, x, spot.second, knockout(outcome, index, pairs, fight), index)
    }
    val backup = List(view.backup) { index ->
        val spot = formation(index, view.backup)
        val away = view.backupTime - seconds
        val x = when {
            away > 0 -> GATE + away + spot.first
            !view.backupInTime -> GATE + 0.35 + spot.first
            else -> {
                val post = 0.9 + spot.first
                if (arrived) post + (clash + 0.9 + spot.first - post) * ease(fight * 2) else GATE + (post - GATE) * ease(
                    -away
                )
            }
        }
        val out = if (view.backupInTime) knockout(outcome, view.guards + index, pairs, fight) else 0.0
        fighter(Side.THEM, x, spot.second, out, view.guards + index)
    }
    val flag = if (outcome.taken) ease((fight - 0.75) * 4) else 0.0
    return Shot(us + guards + backup, flag, fight)
}

/** Everyone where they wait while the player decides. */
fun waiting(view: LaneView): List<Fighter> =
    List(SQUAD) { formation(it, SQUAD).let { (dx, y) -> Fighter(Side.US, -GATE - view.travel - dx, y) } } +
            List(view.guards) { formation(it, view.guards).let { (dx, y) -> Fighter(Side.THEM, 0.1 + dx, y) } } +
            List(view.backup) {
                formation(it, view.backup).let { (dx, y) ->
                    Fighter(
                        Side.THEM,
                        GATE + view.backupTime + dx,
                        y
                    )
                }
            }

/** Where the two front lines meet. It drifts toward whoever is losing. */
private fun clashLine(outcome: Outcome, fight: Double): Double {
    val edge = -GATE + 0.3
    val view = outcome.view!!
    return when {
        outcome.margin >= SWEEP_MARGIN -> edge + (GATE + 0.3) * ease(fight * 2.5)
        outcome.taken && outcome.margin == 1 -> edge + 0.35 * sin(fight * 4 * PI) * (1 - fight) + (GATE + 0.1) * ease((fight - 0.6) * 2.5)
        outcome.taken -> edge + (GATE + 0.1) * ease(fight * 1.3)
        view.backupInTime && view.guards < SQUAD && fight < 0.35 -> edge + AMBUSH_PRESS * ease(fight / 0.35)
        view.backupInTime && view.guards < SQUAD -> edge + AMBUSH_PRESS - 1.7 * ease((fight - 0.35) * 3)
        outcome.margin == 0 -> edge + 0.12 * sin(fight * 10 * PI)
        else -> edge - 1.3 * ease(fight * 2)
    }
}

/** Pairs go down together. A sweep is over at once, a one-player win goes down to the last pair. */
private fun knockout(outcome: Outcome, index: Int, pairs: Int, fight: Double): Double {
    if (index >= pairs) return 0.0
    val spread = if (outcome.margin >= SWEEP_MARGIN) 0.1 else 0.62
    val start = 0.1 + spread * index / maxOf(1, pairs - 1).toDouble()
    return ease((fight - start) / 0.2)
}

private fun fighter(side: Side, x: Double, y: Double, fall: Double, index: Int): Fighter {
    if (fall == 0.0) return Fighter(side, x, y)
    val away = if (side == Side.US) -1 else 1
    return Fighter(side, x + away * fall * (0.7 + index % 3 * 0.35), y * (1 + fall * 0.5), fall, sin(fall * PI) * 0.8)
}

/** Ranks of three, front rank first: how far behind the front, and how far across the lane. */
fun formation(index: Int, size: Int): Pair<Double, Double> {
    val rank = index / 3
    val inRank = minOf(3, size - rank * 3)
    return rank * 0.55 to (index % 3 - (inRank - 1) / 2.0) * 0.62
}

private fun ease(value: Double): Double = 1 - (1 - value.coerceIn(0.0, 1.0)).pow(3)
