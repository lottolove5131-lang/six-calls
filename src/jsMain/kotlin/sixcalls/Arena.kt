package sixcalls

import kotlinx.browser.window
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.CanvasTextAlign
import org.w3c.dom.CENTER
import org.w3c.dom.START
import org.w3c.dom.HTMLCanvasElement
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private const val INK = "#14263D"
private const val SOFT = "#46586E"
private const val PAPER = "#F6FAFC"
private const val RAIL = "#A9BAC7"
private const val BLUE = "#1551C4"
private const val RED = "#C8321F"
private const val GOLD = "#FFC629"

/** Seconds of travel that fit across a lane: six each way, the gate, and room for the squads. */
private const val SPAN = 16.8

/** Pixels. Below this there is no room for the lane numbers. */
private const val SMALLEST = 120

/** [note] says who posted the extra guards. */
class LaneScene(val view: LaneView, val doubled: Boolean, val note: String = "")

/** Draws the three lanes for the crowd. Every picture depends only on its arguments, never on the frame before. */
class Arena(private val canvas: HTMLCanvasElement, private val calm: Boolean) {
    private val pen = canvas.getContext("2d") as CanvasRenderingContext2D
    private var width = 0.0
    private var height = 0.0

    fun waiting(lanes: List<LaneScene>, ageMs: Double) {
        if (!prepare()) return
        rows(List(LANES) { 1.0 }) { lane, top, tall ->
            strip(top, tall)
            val view = lanes[lane].view
            val road = Road(top, tall, 1.0)
            ground(road, view, 0.0)
            labels(road, view, lanes[lane].note)
            val newcomers = SQUAD + view.guards - view.extra until SQUAD + view.guards
            waiting(view).forEachIndexed { index, fighter ->
                val walk = if (index in newcomers && !calm) 1.6 * (1 - ease(ageMs / 900)) else 0.0
                pawn(road, fighter.copy(x = fighter.x + walk), if (walk > 0) ageMs else 0.0, index in newcomers)
            }
            plate(lanes[lane], lane, top, tall)
        }
    }

    fun fighting(lanes: List<LaneScene>, record: RoundRecord, ageMs: Double) {
        if (!prepare()) return
        val chosen = record.outcome.call?.lane
        val payoffs = lanePayoffs(record)
        val focus = if (chosen == null) 0.0 else if (calm) 1.0 else ease(ageMs / 220)
        rows(List(LANES) { if (it == chosen) 1 + 1.7 * focus else 1 - 0.45 * focus }) { lane, top, tall ->
            if (lane == chosen) fight(lanes[lane], lane, record, ageMs, top, tall) else {
                pen.globalAlpha = 1 - 0.68 * (if (chosen == null) 1.0 else focus)
                strip(top, tall)
                val road = Road(top, tall, 1.0)
                ground(road, lanes[lane].view, 0.0)
                waiting(lanes[lane].view).forEach { pawn(road, it, 0.0) }
                plate(lanes[lane], lane, top, tall)
                pen.globalAlpha = 1.0
                if (record.outcome.view.let { it == null || ageMs >= if (calm) CALM_HOLD_MS else settledMs(it).toDouble() }) {
                    val posted = record.state.posted
                    if (posted == null) reveal(
                        if (payoffs[lane] > 0) "Open: +${payoffs[lane]}" else "Red held it",
                        payoffs[lane] > 0,
                        top,
                        tall
                    )
                    else if (lane == posted) reveal("Guards waited here", false, top, tall)
                }
            }
        }
    }

    private fun fight(scene: LaneScene, lane: Int, record: RoundRecord, ageMs: Double, top: Double, tall: Double) {
        val view = scene.view
        val outcome = record.outcome
        val moment = momentOf(record)
        val begins = fightStartMs(view)
        val ms = if (!calm) ageMs else if (ageMs < CALM_HOLD_MS) 0.0 else settledMs(view).toDouble()
        val shot = stage(outcome, ms)
        val settled = ease((shot.fight - 0.75) * 4)
        val wash = if (settled == 0.0) "" else if (outcome.taken) BLUE else RED

        pen.save()
        if (!calm && shot.fight > 0 && shot.fight < 1) {
            val power = if (moment == Moment.SWEEP || moment == Moment.AMBUSHED) 9.0 else 4.0
            pen.translate(sin(ageMs / 17) * power * (1 - shot.fight), cos(ageMs / 23) * power * 0.6 * (1 - shot.fight))
        }
        strip(top, tall, wash, settled)
        val road =
            Road(top, tall, if (calm) (if (ms > 0) 1.45 else 1.0) else 1 + 0.75 * ease((ms - begins + 300) / 420))
        ground(road, view, shot.flag)
        if (moment == Moment.SWEEP && !calm) shockwave(road, shot.fight)
        if (moment == Moment.AMBUSHED) {
            val ambush = shot.fighters.takeLast(view.backup).map { it.x }.average()
            spotlight(road, ambush, if (calm) 0.0 else pulse(shot.fight, 0.3), RED)
        }
        if (moment == Moment.JUST_IN_TIME || (view.backup > 0 && !view.backupInTime && outcome.taken)) shutter(
            road,
            shot.flag
        )

        val marching = !calm && ms < begins
        shot.fighters.forEach { pawn(road, it, if (marching) ageMs else 0.0) }
        if (outcome.margin == 1 && outcome.taken) {
            shot.fighters.firstOrNull { it.side == Side.US && it.fall < 0.5 && settled > 0 }
                ?.let { spotlight(road, it.x, settled, GOLD) }
        }
        if (outcome.call?.play == Play.SPRINT && marching) speedLines(road, shot.fighters.first().x, ageMs)
        if (record.state.posted == null && isBestLane(record) && !calm) confetti(
            road,
            shot.fight,
            ageMs - begins,
            if (moment == Moment.SWEEP || scene.doubled) 70 else 26
        )
        plate(scene, lane, top, tall)
        pen.restore()
    }

    private inner class Road(val top: Double, val tall: Double, val zoom: Double) {
        val left = labelWidth
        val step = (width - left) / SPAN * zoom
        val size = min(step * 0.29, tall * 0.135)
        val middle = top + tall * 0.56
        fun x(seconds: Double) = left + (width - left) / 2 + seconds * step
        fun y(across: Double) = middle + across * tall * 0.46

        /** Files lean back a little, so players side by side do not hide each other. */
        fun x(fighter: Fighter) = x(fighter.x) + fighter.y * size * (if (fighter.side == Side.US) 0.9 else -0.9)
    }

    private val labelWidth get() = max(90.0, width * 0.085)

    /** False while the window is too small to draw in, as when it is being minimized or moved to another monitor. */
    private fun prepare(): Boolean {
        val ratio = min(window.devicePixelRatio, 2.0)
        val wide = canvas.clientWidth
        val high = canvas.clientHeight
        if (wide < SMALLEST || high < SMALLEST) return false
        if (canvas.width != (wide * ratio).toInt() || canvas.height != (high * ratio).toInt()) {
            canvas.width = (wide * ratio).toInt()
            canvas.height = (high * ratio).toInt()
        }
        width = wide.toDouble()
        height = high.toDouble()
        pen.setTransform(ratio, 0.0, 0.0, ratio, 0.0, 0.0)
        pen.clearRect(0.0, 0.0, width, height)
        pen.globalAlpha = 1.0
        pen.lineCap = js("'round'")
        return true
    }

    private fun rows(weights: List<Double>, draw: (lane: Int, top: Double, tall: Double) -> Unit) {
        val gap = height * 0.018
        val unit = (height - gap * (LANES - 1)) / weights.sum()
        var top = 0.0
        weights.forEachIndexed { lane, weight ->
            pen.save()
            val tall = weight * unit
            box(0.0, top, width, tall, 14.0)
            pen.clip()
            draw(lane, top, tall)
            pen.restore()
            top += tall + gap
        }
    }

    private fun strip(top: Double, tall: Double, wash: String = "", strength: Double = 0.0) {
        pen.fillStyle = PAPER
        pen.fillRect(-20.0, top - 20, width + 40, tall + 40)
        if (wash.isNotEmpty()) tinted(0.22 * strength) {
            pen.fillStyle = wash
            pen.fillRect(-20.0, top - 20, width + 40, tall + 40)
        }
    }

    /** Lane number and prize. Drawn last, so nothing on the road covers it. */
    private fun plate(scene: LaneScene, lane: Int, top: Double, tall: Double) {
        pen.fillStyle = if (scene.doubled) GOLD else "#E3EBF0"
        pen.fillRect(-20.0, top - 20, labelWidth + 20, tall + 40)
        val middle = top + tall / 2
        if (tall < 140) return text(
            "${lane + 1}:  ${scene.view.value}",
            labelWidth / 2,
            middle + tall * 0.13,
            tall * 0.38,
            INK
        )
        text("LANE ${lane + 1}", labelWidth / 2, middle - tall.coerceAtMost(260.0) * 0.17, min(24.0, tall * 0.15), SOFT)
        text(
            "${scene.view.value}",
            labelWidth / 2,
            middle + min(24.0, tall * 0.13),
            min(labelWidth * 0.46, tall * 0.42),
            INK
        )
    }

    /** What a lane nobody ran would have paid, or whose guards stood there for nothing. */
    private fun reveal(words: String, open: Boolean, top: Double, tall: Double) {
        val wide = min(420.0, width * 0.24)
        val x = labelWidth + (width - labelWidth) / 2
        pen.fillStyle = if (open) BLUE else "#5E6F83"
        box(x - wide / 2, top + tall * 0.12, wide, tall * 0.76, 8.0)
        pen.fill()
        val size = min(56.0, tall * 0.5)
        text(words, x, top + tall / 2 + size * 0.34, size, "#FFFFFF")
    }

    private fun ground(road: Road, view: LaneView, flag: Double) {
        pen.strokeStyle = RAIL
        pen.lineWidth = 3.0
        fun rail(from: Double, seconds: Int, direction: Int) {
            line(road.x(from), road.middle, road.x(from + direction * seconds), road.middle)
            for (tick in 1..seconds) line(
                road.x(from + direction * tick),
                road.middle - 8,
                road.x(from + direction * tick),
                road.middle + 8
            )
        }
        rail(-GATE, view.travel, -1)
        if (view.backup > 0) rail(GATE, view.backupTime, 1)
        val half = GATE * road.step
        val high = road.tall * 0.74
        pen.fillStyle = "#E4C8C3"
        box(road.x(0.0) - half, road.middle - high / 2, half * 2, high, 12.0)
        pen.fill()
        if (flag > 0) tinted(flag) {
            pen.fillStyle = "#A9C1EE"
            box(road.x(0.0) - half, road.middle - high / 2, half * 2, high, 12.0)
            pen.fill()
        }
        banner(road, half, high, flag)
    }

    /** The red banner comes down, then the blue one goes up. */
    private fun banner(road: Road, half: Double, high: Double, flag: Double) {
        val x = road.x(0.0) - half + 10
        val foot = road.middle + high / 2 - 6
        val top = road.middle - high / 2 - road.tall * 0.02
        pen.strokeStyle = INK
        pen.lineWidth = max(3.0, road.size * 0.16)
        line(x, foot, x, top)
        val raised = abs(1 - 2 * flag)
        val y = foot - road.size * 1.2 - (foot - top - road.size * 1.2) * raised
        pen.fillStyle = if (flag > 0.5) BLUE else RED
        pen.beginPath()
        pen.moveTo(x, y)
        pen.lineTo(x + road.size * 2.1, y + road.size * 0.55)
        pen.lineTo(x, y + road.size * 1.1)
        pen.fill()
    }

    private fun labels(road: Road, view: LaneView, note: String) {
        val size = min(44.0, road.tall * 0.2)
        val y = road.middle - size * 0.55
        text("${view.travel}s", road.x(-GATE - (view.travel - 0.35) / 2.0), y, size, BLUE)
        if (view.backup > 0) text("${view.backupTime}s", road.x(GATE + view.backupTime / 2.0), y, size, RED)
        if (!view.expected) return
        val clear = if (view.backup == 0 || view.backupTime > 3) GATE + 0.15 else GATE + view.backupTime + 1.3
        text(note, road.x(clear), road.top + size * 0.9, size * 0.7, RED, CanvasTextAlign.START)
    }

    /** Blue players have round heads and point right. Red players are square and carry a shield. */
    private fun pawn(road: Road, fighter: Fighter, walkMs: Double, marked: Boolean = false) {
        val size = road.size
        val bob = if (walkMs > 0) abs(sin(walkMs / 90 + fighter.y * 3)) * size * 0.28 else 0.0
        pen.save()
        pen.globalAlpha *= 1 - 0.78 * fighter.fall
        pen.translate(road.x(fighter), road.y(fighter.y) - bob - fighter.lift * road.tall * 0.22)
        if (fighter.fall > 0) pen.rotate((if (fighter.side == Side.US) -1 else 1) * fighter.fall * PI * 0.5)
        if (marked) {
            pen.strokeStyle = GOLD
            pen.lineWidth = size * 0.28
            pen.beginPath()
            pen.arc(0.0, 0.0, size * 1.45, 0.0, 2 * PI)
            pen.stroke()
        }
        pen.beginPath()
        if (fighter.side == Side.US) {
            pen.fillStyle = BLUE
            pen.moveTo(-size * 0.8, size)
            pen.lineTo(-size * 0.5, -size * 0.15)
            pen.lineTo(size * 0.35, -size * 0.15)
            pen.lineTo(size * 1.05, size * 0.4)
            pen.lineTo(size * 0.7, size)
            pen.closePath()
            pen.moveTo(size * 0.5, -size * 0.55)
            pen.arc(0.0, -size * 0.55, size * 0.5, 0.0, 2 * PI)
            outlined(size)
        } else {
            pen.fillStyle = RED
            pen.rect(-size * 0.55, -size * 0.1, size * 1.3, size * 1.1)
            pen.rect(-size * 0.35, -size * 1.0, size * 0.9, size * 0.8)
            outlined(size)
            pen.fillStyle = "#7E1B0E"
            pen.fillRect(-size * 0.95, -size * 0.15, size * 0.34, size * 1.0)
        }
        pen.restore()
    }

    private fun outlined(size: Double) {
        pen.strokeStyle = PAPER
        pen.lineWidth = size * 0.22
        pen.stroke()
        pen.fill()
    }

    private fun shockwave(road: Road, fight: Double) {
        if (fight <= 0 || fight >= 1) return
        tinted(1 - fight) {
            pen.strokeStyle = GOLD
            pen.lineWidth = 14 * (1 - fight) + 2
            pen.beginPath()
            pen.arc(road.x(-0.6), road.middle, road.step * 5 * ease(fight * 1.6), 0.0, 2 * PI)
            pen.stroke()
        }
    }

    private fun spotlight(road: Road, at: Double, strength: Double, color: String) {
        if (strength <= 0) return
        tinted(strength) {
            pen.strokeStyle = color
            pen.lineWidth = road.size * 0.3
            pen.beginPath()
            pen.arc(road.x(at), road.middle, road.size * (2.9 - strength * 0.6), 0.0, 2 * PI)
            pen.stroke()
        }
    }

    /** The gate closing in front of backup that came too late. */
    private fun shutter(road: Road, shut: Double) {
        if (shut <= 0) return
        val high = road.tall * 0.8
        pen.fillStyle = BLUE
        pen.fillRect(road.x(GATE) - 7, road.middle - high / 2, 14.0, high * shut)
    }

    private fun speedLines(road: Road, front: Double, ageMs: Double) {
        tinted(0.55) {
            pen.strokeStyle = GOLD
            pen.lineWidth = road.size * 0.22
            for (index in 0 until 7) {
                val back = 1.2 + (index * 0.37 + ageMs / 160) % 1.8
                val y = road.y((index - 3) * 0.24)
                line(road.x(front - back), y, road.x(front - back - 0.7), y)
            }
        }
    }

    private fun confetti(road: Road, fight: Double, sinceFight: Double, pieces: Int) {
        val seconds = sinceFight / 1000 - FIGHT_MS * 0.0009
        if (fight < 0.75 || seconds !in 0.0..1.1) return
        for (index in 0 until pieces) {
            val angle = -PI * (0.12 + 0.76 * scatter(index, 1))
            val speed = road.tall * (0.7 + 1.1 * scatter(index, 2))
            tinted(1 - seconds / 1.1) {
                pen.fillStyle = if (index % 2 == 0) GOLD else BLUE
                pen.fillRect(
                    road.x(0.0) + cos(angle) * speed * seconds * 1.7,
                    road.middle + sin(angle) * speed * seconds + road.tall * 0.8 * seconds * seconds,
                    11.0,
                    7.0
                )
            }
        }
    }

    private fun scatter(index: Int, salt: Int): Double = abs(sin(index * 127.1 + salt * 311.7) * 43758.5453) % 1.0

    private fun pulse(value: Double, peak: Double) = (1 - abs(value - peak) / 0.3).coerceIn(0.0, 1.0)

    private fun ease(value: Double) = 1 - (1 - value.coerceIn(0.0, 1.0)).pow(3)

    private fun tinted(alpha: Double, draw: () -> Unit) {
        val before = pen.globalAlpha
        pen.globalAlpha = before * alpha.coerceIn(0.0, 1.0)
        draw()
        pen.globalAlpha = before
    }

    private fun line(x1: Double, y1: Double, x2: Double, y2: Double) {
        pen.beginPath()
        pen.moveTo(x1, y1)
        pen.lineTo(x2, y2)
        pen.stroke()
    }

    private fun box(x: Double, y: Double, wide: Double, high: Double, radius: Double) {
        pen.beginPath()
        pen.asDynamic().roundRect(x, y, wide, high, radius)
    }

    private fun text(
        value: String,
        x: Double,
        y: Double,
        size: Double,
        color: String,
        align: CanvasTextAlign = CanvasTextAlign.CENTER
    ) {
        pen.font = "700 ${size}px 'Barlow Condensed', 'Arial Narrow', sans-serif"
        pen.textAlign = align
        pen.fillStyle = color
        pen.fillText(value, x, y)
    }

    companion object {
        /** With reduced motion there is no march: a still of the start, then a still of the result. */
        const val CALM_HOLD_MS = 700.0
    }
}
