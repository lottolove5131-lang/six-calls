package sixcalls

import kotlinx.browser.document
import org.w3c.dom.Element
import org.w3c.dom.HTMLButtonElement
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val RING = 25.0

/** Already counted in the number on the disc. */
const val NEW_GUARD = "1 is new"
private const val US = "#1551C4"
private const val THEM = "#C8321F"

private class Spot(val x: Double, val y: Double)

/** Where things sit on a lane. Tall lanes run bottom to top, wide lanes run left to right. */
private class Layout(
    val viewBox: String,
    val step: Double,
    val gate: List<Double>,
    val prize: Spot,
    val guards: Spot,
    val wide: Boolean
) {
    fun us(seconds: Double) =
        if (wide) Spot(gate[0] - RING - 2 - seconds * step, guards.y) else Spot(
            guards.x,
            gate[1] + gate[3] + RING + 2 + seconds * step
        )

    fun backup(seconds: Double) =
        if (wide) Spot(gate[0] + gate[2] + RING + 2 + seconds * step, guards.y) else Spot(
            guards.x,
            gate[1] - RING - 2 - seconds * step
        )

    /** From the edge of the gate to its middle, as the squad pushes in. */
    fun push(progress: Double) =
        us(0.0).let { Spot(it.x + (guards.x - it.x) * progress, it.y + (guards.y - it.y) * progress) }

    val sum = if (wide) Spot(prize.x, prize.y + 20) else Spot(guards.x + 29, guards.y + 6)

    fun title(token: Spot) = if (wide) Spot(token.x, token.y + 42) else Spot(token.x + 31, token.y - 3)
    fun time(token: Spot) = if (wide) Spot(token.x, token.y - 31) else Spot(token.x + 31, token.y + 15)
}

private val TALL =
    Layout("0 0 120 520", 26.0, listOf(4.0, 212.0, 112.0, 92.0), Spot(60.0, 238.0), Spot(44.0, 273.0), false)
private val WIDE =
    Layout("0 0 680 104", 33.5, listOf(262.0, 4.0, 156.0, 96.0), Spot(303.0, 63.0), Spot(378.0, 50.0), true)

/** Draws one lane. Every tick on a rail is one second, so the shorter rail gets there first. */
class LanePanel(private val index: Int, onPick: () -> Unit) {
    val button = document.createElement("button") as HTMLButtonElement
    private val svg = svg("svg", "aria-hidden" to "true")
    private val rails = svg("g")
    private val gate = svg("rect", "class" to "gate", "rx" to "7")
    private val prize = svg("text", "class" to "prize")
    private val unit = svg("text", "class" to "small")
    private val number = svg("text", "class" to "number", "x" to "10", "y" to "20")
    private val backup = Token(THEM)
    private val guards = Token(THEM)
    private val us = Token(US)
    private var layout = TALL
    private var runners = "You"
    private var posted = ""

    init {
        button.type = "button"
        button.className = "lane"
        button.addEventListener("click", { onPick() })
        listOf(rails, number, gate, prize, unit, guards.group, backup.group, us.group).forEach { svg.appendChild(it) }
        button.appendChild(svg)
    }

    fun show(view: LaneView, doubled: Boolean, wide: Boolean, runners: String = "You", posted: String = NEW_GUARD) {
        this.runners = runners
        this.posted = posted
        layout = if (wide) WIDE else TALL
        svg.setAttribute("viewBox", layout.viewBox)
        button.className = if (doubled) "lane doubled" else "lane"
        button.setAttribute("aria-label", describe(view))
        val (x, y, width, height) = layout.gate
        gate.setAttribute("x", "$x")
        gate.setAttribute("y", "$y")
        gate.setAttribute("width", "$width")
        gate.setAttribute("height", "$height")
        write(prize, if (wide) "${view.value}" else "${view.value} pts", layout.prize)
        write(unit, if (wide) "points" else "", Spot(layout.prize.x, layout.prize.y + 20))
        number.textContent = "${index + 1}"
        rails.textContent = ""
        rail(view.travel) { layout.us(it) }
        if (view.backup > 0) rail(view.backupTime) { layout.backup(it) }
        place(view, 0.0)
    }

    /** Moves both groups to where they are [seconds] into the push. */
    private fun place(view: LaneView, seconds: Double) {
        val spin = seconds * 0.9
        val backupLeft = view.backupTime - seconds
        val joined = view.backup > 0 && backupLeft <= 0
        guards.show(if (joined) view.guards + view.backup else view.guards, "", layout.guards, 0.0)
        guards.caption(if (view.expected) posted else "Guards", "", layout, view.expected)
        if (view.backup == 0 || joined) backup.hide() else {
            backup.show(view.backup, "+", layout.backup(backupLeft), -spin)
            backup.caption("Backup", "${view.backupTime}s", layout)
        }
        us.show(SQUAD, "", layout.us(maxOf(0.0, view.travel - seconds)), spin)
        us.caption(runners, "${view.travel}s", layout)
    }

    fun mark(role: String) = button.classList.add(role)

    /** One frame of the push and the fight. The discs count down as players cancel out. */
    fun play(view: LaneView, outcome: Outcome, shot: Shot, seconds: Double) {
        place(view, seconds.coerceAtMost(view.travel.toDouble()))
        if (shot.fight == 0.0) return
        val late = if (view.backupInTime) 0 else view.backup
        guards.show(shot.standing(Side.THEM) - late, "", layout.guards, 0.0)
        guards.clearCaption()
        us.show(
            shot.standing(Side.US),
            "",
            layout.push(if (outcome.taken) shot.fight else shot.fight * (1 - shot.fight)),
            seconds
        )
        us.clearCaption()
    }

    /** The result stays on the lane: what it paid, the two numbers, and backup that came too late. */
    fun settle(outcome: Outcome) {
        val view = outcome.view!!
        mark(if (outcome.taken) "taken" else "held")
        write(prize, if (outcome.taken) "+${outcome.points}" else "Held", layout.prize)
        write(unit, "$SQUAD v ${view.defenders}", layout.sum)
        if (outcome.margin <= 0) us.hide()
        if (outcome.margin >= 0) guards.hide()
        button.classList.remove("doubled")
        if (view.backup > 0 && !view.backupInTime) {
            backup.show(view.backup, "+", layout.backup((view.backupTime - view.travel).toDouble()), 0.0)
            backup.caption("Too late", "${view.backupTime - view.travel}s", layout)
        }
    }

    /** For a lane that was not called: what it would have paid. */
    fun reveal(points: Int) {
        mark(if (points > 0) "open" else "shut")
        write(prize, if (points > 0) "+$points" else "Held", layout.prize)
        write(unit, "", layout.prize)
    }

    private fun describe(view: LaneView): String {
        val backup = if (view.backup == 0) "No backup." else "${view.backup} backup in ${view.backupTime} seconds."
        val extra =
            if (view.extra >= POSTED_GUARDS) " $POSTED_GUARDS of them are yours." else if (view.expected) " One extra guard because of the call before." else ""
        return "Lane ${index + 1}, ${view.value} points. ${view.guards} guards. $backup ${if (runners == "You") "Your" else runners} $SQUAD arrive in ${view.travel} seconds.$extra"
    }

    private fun rail(seconds: Int, at: (Double) -> Spot) {
        val from = at(-0.9)
        val to = at(seconds.toDouble())
        rails.appendChild(
            svg(
                "line",
                "class" to "rail",
                "x1" to "${from.x}",
                "y1" to "${from.y}",
                "x2" to "${to.x}",
                "y2" to "${to.y}"
            )
        )
        repeat(seconds) { tick ->
            val spot = at(tick - 0.45)
            val (dx, dy) = if (layout.wide) 0.0 to 7.0 else 7.0 to 0.0
            rails.appendChild(
                svg(
                    "line",
                    "class" to "tick",
                    "x1" to "${spot.x - dx}",
                    "y1" to "${spot.y - dy}",
                    "x2" to "${spot.x + dx}",
                    "y2" to "${spot.y + dy}"
                ),
            )
        }
    }
}

/** A numbered disc ringed by one dot per player. */
private class Token(private val color: String) {
    val group = svg("g")
    private val body = svg("g")
    private val dots = svg("g")
    private val number = svg("text", "class" to "disc", "y" to "8")
    private val title = svg("text", "class" to "small")
    private val time = svg("text", "class" to "secs")
    private var spot = Spot(0.0, 0.0)

    init {
        body.appendChild(dots)
        body.appendChild(svg("circle", "r" to "16", "fill" to color))
        body.appendChild(number)
        listOf(body, title, time).forEach { group.appendChild(it) }
    }

    fun show(players: Int, sign: String, at: Spot, spin: Double) {
        spot = at
        group.removeAttribute("display")
        body.removeAttribute("opacity")
        body.setAttribute("transform", "translate(${at.x} ${at.y})")
        number.textContent = "$sign$players"
        if (dots.childElementCount != players) {
            dots.textContent = ""
            repeat(players) { dots.appendChild(svg("circle", "r" to "4", "fill" to color)) }
        }
        ring(RING - 4, spin)
    }

    fun caption(name: String, seconds: String, layout: Layout, alert: Boolean = false) {
        title.setAttribute("class", if (alert) "small alert" else "small")
        write(title, name, layout.title(spot))
        write(time, seconds, layout.time(spot))
    }

    fun clearCaption() {
        title.textContent = ""
        time.textContent = ""
    }

    fun hide() = group.setAttribute("display", "none")

    private fun ring(radius: Double, spin: Double) {
        val count = dots.childElementCount
        for (index in 0 until count) {
            val angle = 2 * PI * index / count - PI / 2 + spin
            val dot = dots.children.item(index)!!
            dot.setAttribute("cx", "${radius * cos(angle)}")
            dot.setAttribute("cy", "${radius * sin(angle)}")
        }
    }
}

private fun svg(name: String, vararg attributes: Pair<String, String>): Element =
    document.createElementNS("http://www.w3.org/2000/svg", name).also { element ->
        attributes.forEach { (key, value) -> element.setAttribute(key, value) }
    }

private fun write(element: Element, value: String, at: Spot) {
    element.textContent = value
    element.setAttribute("x", "${at.x}")
    element.setAttribute("y", "${at.y}")
}
