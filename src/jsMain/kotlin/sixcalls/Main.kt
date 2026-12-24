package sixcalls

import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.Element
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.KeyboardEvent
import org.w3c.dom.url.URLSearchParams
import kotlin.js.Date
import kotlin.math.ceil
import kotlin.random.Random

private const val STEP_MS = 340.0
private const val CLASH_MS = 450.0
private const val DEMO_READ_MS = 3_200.0
private const val MAX_FRAME_MS = 250.0
private val BLOCKED = setOf("ASS", "FAG", "FUK", "FUC", "CUM", "KKK", "NIG", "TIT", "SEX")

private const val DEMO_LINE = "Blue is you. The shorter rail arrives first. A tie goes to red."

private fun el(id: String) = document.getElementById(id) as HTMLElement

private fun make(tag: String, value: String = "", style: String = ""): HTMLElement =
    (document.createElement(tag) as HTMLElement).also {
        it.textContent = value
        if (style.isNotEmpty()) it.className = style
    }

enum class Phase { ATTRACT, COUNT, DECIDE, RESOLVE, RESULT }

class Game(private val fixedSeed: Int?, private val idleMs: Double) {
    private val calm = window.matchMedia("(prefers-reduced-motion: reduce)").matches
    private val wide = window.matchMedia("(min-width: 900px) and (min-aspect-ratio: 5/4)")
    private var phase = Phase.ATTRACT
    private var elapsed = 0.0
    private var lastFrame = 0.0
    private var session = newSession()
    private var play: Play? = null
    private var shown: RoundRecord? = null
    private var judged = false
    private var lastSecond = 0
    private val panels = List(LANES) { LanePanel(it) { pick(it) } }
    private val initials = intArrayOf(0, 0, 0)
    private var slot = 0

    private val playButtons = Play.entries.associateWith { option ->
        (document.createElement("button") as HTMLButtonElement).also { button ->
            button.type = "button"
            button.className = "play"
            button.append(make("b", option.title), make("span", option.effect))
            button.addEventListener("click", { toggle(option) })
        }
    }

    init {
        panels.forEach { el("lanes").appendChild(it.button) }
        playButtons.values.forEach { el("plays").appendChild(it) }
        repeat(3) { buildSlot(it) }
        el("start").addEventListener("click", { begin() })
        el("again").addEventListener("click", { begin() })
        el("share").addEventListener("click", { saveShareCard(session.report(), session.records) })
        el("entry").addEventListener("submit", { event -> event.preventDefault(); saveScore() })
        document.addEventListener("keydown", { event -> key(event as KeyboardEvent) })
        document.addEventListener("pointerdown", { if (phase == Phase.RESULT) elapsed = 0.0 })
        el("sound").addEventListener("click", { Sound.toggle(); showSound() })
        wide.addListener({ if (shown == null) drawBoard() })
        showSound()
        Store.listen { if (it.isEmpty()) showTop() }
        attract()
        window.requestAnimationFrame(::frame)
    }

    private fun newSession() = Session(generateMatch(fixedSeed ?: Random.nextInt(1, Int.MAX_VALUE)))

    /** Opens on a scene with backup, so the waiting screen shows the whole idea. */
    private fun demoSession(): Session {
        val match = newSession().match
        return Session(match.copy(scenes = match.scenes.drop(1) + match.scenes.take(1)))
    }

    private fun enter(next: Phase) {
        phase = next
        elapsed = 0.0
        document.body!!.setAttribute("data-phase", next.name.lowercase())
    }

    private fun frame(now: Double) {
        elapsed += (now - lastFrame).coerceIn(0.0, MAX_FRAME_MS)
        lastFrame = now
        when (phase) {
            Phase.ATTRACT -> demo()
            Phase.COUNT -> {
                el("count").textContent = "${ceil((COUNT_IN_MS - elapsed) / 1000).toInt().coerceAtLeast(1)}"
                if (elapsed >= COUNT_IN_MS) startRound()
            }
            Phase.DECIDE -> runClock()
            Phase.RESOLVE -> {
                animate(elapsed)
                if (elapsed >= RESOLVE_MS) if (session.state.finished) finish() else startRound()
            }
            Phase.RESULT -> {
                val left = ceil((idleMs - elapsed) / 1000).toInt()
                el("idle").textContent = if (left <= 10) "Next player in ${left}s. Touch anywhere to stay." else ""
                if (elapsed >= idleMs) attract()
            }
        }
        window.requestAnimationFrame(::frame)
    }

    private fun attract() {
        session = demoSession()
        shown = null
        enter(Phase.ATTRACT)
        showTop()
        drawBoard()
        el("message").textContent = DEMO_LINE
        Store.announce("")
    }

    private fun demo() {
        if (shown == null && elapsed >= DEMO_READ_MS) {
            commit(session.solver.best(session.state), 0)
            elapsed = 0.0
        } else if (shown != null) {
            animate(elapsed)
            if (elapsed >= RESOLVE_MS) {
                if (session.state.finished) session = demoSession()
                shown = null
                elapsed = 0.0
                drawBoard()
                el("message").textContent = DEMO_LINE
            }
        }
    }

    private fun begin() {
        if (phase != Phase.ATTRACT && phase != Phase.RESULT) return
        session = newSession()
        shown = null
        play = null
        initials.fill(0)
        slot = 0
        window.scrollTo(0.0, 0.0)
        enter(Phase.COUNT)
        drawStatus()
        drawBoard()
        el("message").textContent = "Your squad is blue. Theirs is red."
    }

    private fun startRound() {
        shown = null
        play = null
        enter(Phase.DECIDE)
        drawStatus()
        drawBoard()
        el("message").textContent = hint()
        Store.announce("Playing now: call ${session.state.round + 1} of $ROUNDS, ${session.state.points} points")
    }

    private fun hint(): String {
        val state = session.state
        return when {
            state.round == 0 -> "Tap a lane where your 5 beats their guards."
            state.round == 1 -> "Red backup is coming. If you arrive together, it counts."
            state.squad < FULL_SQUAD -> "One player down for this call only: you have 4."
            state.round == 2 -> "Plays below work once each. Tap one, then a lane."
            state.alert != null -> "They expect you in lane ${state.alert + 1}, so it has 1 more guard."
            else -> "Tap a lane."
        }
    }

    private fun runClock() {
        val limit = clockMs(session.state.round)
        val left = (limit - elapsed).coerceAtLeast(0.0)
        val second = ceil(left / 1000).toInt()
        if (second != lastSecond && second in 1..3) Sound.tick()
        lastSecond = second
        el("clockfill").style.transform = "scaleX(${left / limit})"
        el("clocknum").textContent = "$second"
        el("clock").classList.toggle("late", second <= 3)
        if (left <= 0.0) commit(null, limit)
    }

    private fun toggle(option: Play) {
        if (phase != Phase.DECIDE || option !in session.state.plays) return
        play = if (play == option) null else option
        drawBoard()
    }

    private fun pick(lane: Int) {
        when (phase) {
            Phase.ATTRACT -> begin()
            Phase.DECIDE -> commit(Call(lane, play), elapsed.toInt())
            else -> Unit
        }
    }

    private fun commit(call: Call?, usedMs: Int) {
        val record = session.submit(call, usedMs)
        shown = record
        judged = false
        if (phase == Phase.DECIDE) enter(Phase.RESOLVE)
        if (call?.play != null) panels.forEachIndexed { lane, panel ->
            val used = call.play.takeIf { lane == call.lane }
            panel.show(viewLane(record.state, record.scene, lane, used), record.state.squad, used == Play.DOUBLE, wide.matches)
        }
        panels.forEachIndexed { lane, panel -> panel.mark(if (lane == call?.lane) "chosen" else "off") }
        el("message").textContent = if (call == null) explain(record.outcome) else "Lane ${call.lane + 1}, go!"
        if (phase == Phase.RESOLVE) if (call == null) Sound.held() else Sound.go()
        if (call == null) drawStatus()
    }

    private fun animate(ms: Double) {
        val record = shown ?: return
        val call = record.outcome.call ?: return
        val view = record.outcome.view!!
        val seconds = if (calm) view.travel.toDouble() else (ms / STEP_MS).coerceAtMost(view.travel.toDouble())
        if (judged) return
        panels[call.lane].place(view, record.state.squad, seconds)
        if (seconds < view.travel) return
        val progress = if (calm) 1.0 else ((ms - view.travel * STEP_MS) / CLASH_MS).coerceIn(0.0, 1.0)
        panels[call.lane].clash(record.outcome, progress)
        if (progress < 1.0) return
        judged = true
        el("message").textContent = explain(record.outcome)
        if (phase == Phase.RESOLVE) {
            if (record.outcome.taken) Sound.taken() else Sound.held()
            drawStatus()
        }
    }

    private fun drawBoard() {
        val state = session.state
        panels.forEachIndexed { lane, panel ->
            panel.show(viewLane(state, session.scene, lane, play), state.squad, play == Play.DOUBLE, wide.matches)
        }
        playButtons.forEach { (option, button) ->
            button.disabled = option !in state.plays
            button.setAttribute("aria-pressed", "${play == option}")
        }
    }

    private fun drawStatus() {
        el("score").textContent = "${session.state.points}"
        val pips = el("pips")
        pips.textContent = ""
        repeat(ROUNDS) { round ->
            val record = session.records.getOrNull(round)
            pips.appendChild(
                when {
                    record == null -> make("li", "${round + 1}", if (round == session.state.round) "now" else "")
                    record.outcome.taken -> make("li", "✓", "won")
                    else -> make("li", "✕", "lost")
                },
            )
        }
    }

    private fun finish() {
        val report = session.report()
        enter(Phase.RESULT)
        el("rating").textContent = "${report.rating}"
        el("style").textContent = report.style.name
        el("evidence").textContent = report.style.evidence
        el("tip").textContent = report.style.tip
        val calls = el("calls")
        calls.textContent = ""
        session.records.forEach { record ->
            val item = make("li", if (record.outcome.taken) "+${record.outcome.points}" else "0", if (record.outcome.taken) "won" else "")
            item.appendChild(make("small", record.outcome.call?.let { "Lane ${it.lane + 1}" } ?: "No call"))
            calls.appendChild(item)
        }
        val miss = report.visibleMiss
        el("turning").textContent = when {
            report.points == report.perfect -> "You scored all ${report.points} possible points."
            miss == null -> "You scored ${report.points} of a possible ${report.perfect}. You took the best open lane on every call. The rest comes from plays and planning ahead."
            else -> {
                val how = miss.better.play?.let { play -> " with ${play.title}" } ?: ""
                "You scored ${report.points} of a possible ${report.perfect}. Biggest miss: on call ${miss.round + 1}, lane ${miss.better.lane + 1}$how had ${miss.gain} more on the board."
            }
        }
        el("entry").classList.toggle("open", Store.qualifies(report.rating))
        el("saved").textContent = ""
        drawSlots()
        el("result").focus()
        window.scrollTo(0.0, 0.0)
        Store.announce("")
    }

    private fun saveScore() {
        if (!el("entry").classList.contains("open")) return
        val name = initials.map { 'A' + it }.joinToString("")
        if (name in BLOCKED) {
            el("saved").textContent = "Pick different initials."
            return
        }
        val entry = Entry(name, session.report().rating, Date.now())
        Store.add(entry)
        el("entry").classList.remove("open")
        el("saved").textContent = "$name is number ${Store.today().indexOf(entry) + 1} today."
        showTop(entry)
        el("again").focus()
    }

    private fun showSound() {
        el("sound").textContent = if (Sound.on) "Sound on" else "Sound off"
        el("sound").setAttribute("aria-pressed", "${Sound.on}")
    }

    private fun showTop(fresh: Entry? = null) = fillTop(el("top"), fresh)

    private fun buildSlot(index: Int) {
        val column = make("div", style = "slot")
        fun step(sign: String, name: String, by: Int) = (make("button", sign) as HTMLButtonElement).also {
            it.type = "button"
            it.setAttribute("aria-label", "Letter ${index + 1}, $name")
            it.addEventListener("click", { turn(index, by) })
        }
        val letter = make("output")
        letter.id = "slot$index"
        column.append(step("▲", "next", 1), letter, step("▼", "previous", -1))
        el("slots").appendChild(column)
    }

    private fun turn(index: Int, by: Int) {
        initials[index] = (initials[index] + by).mod(26)
        drawSlots()
    }

    private fun drawSlots() = initials.forEachIndexed { index, letter -> el("slot$index").textContent = "${'A' + letter}" }

    private fun moveFocus(by: Int) {
        val current = panels.indexOfFirst { it.button == document.activeElement }
        val next = if (current < 0) 0 else (current + by).mod(LANES)
        panels[next].button.focus()
    }

    private fun key(event: KeyboardEvent) {
        if (event.ctrlKey || event.altKey || event.metaKey || event.repeat) return
        val pressed = event.key.lowercase()
        val onButton = (event.target as? Element)?.tagName == "BUTTON"
        when (phase) {
            Phase.ATTRACT -> if (pressed in setOf("enter", " ", "1", "2", "3") && !onButton) begin()
            Phase.DECIDE -> when (pressed) {
                "1", "2", "3" -> pick(pressed.toInt() - 1)
                "arrowleft", "arrowup" -> moveFocus(-1)
                "arrowright", "arrowdown" -> moveFocus(1)
                "q" -> toggle(Play.SPRINT)
                "w" -> toggle(Play.FEINT)
                "e" -> toggle(Play.DOUBLE)
            }
            Phase.RESULT -> {
                elapsed = 0.0
                if (el("entry").classList.contains("open") && pressed.length == 1 && pressed[0] in 'a'..'z') {
                    initials[slot] = pressed[0] - 'a'
                    slot = (slot + 1) % 3
                    drawSlots()
                } else if (pressed == "enter" && !onButton) {
                    event.preventDefault()
                    if (el("entry").classList.contains("open")) saveScore() else begin()
                }
            }
            else -> Unit
        }
    }
}

private fun fillTop(list: Element, fresh: Entry? = null) {
    list.textContent = ""
    val entries = Store.today()
    if (entries.isEmpty()) list.appendChild(make("li", "No scores yet today. Set the first one.", "none"))
    entries.forEachIndexed { index, entry ->
        val row = make("li", style = if (entry == fresh) "fresh" else "")
        row.append(make("span", "${index + 1}"), make("span", entry.name), make("span", "${entry.rating}"))
        list.appendChild(row)
    }
}

private fun showBigBoard() {
    document.body!!.setAttribute("data-phase", "board")
    val invite = "Step up: six calls, 90 seconds."
    var timer = 0
    fillTop(el("bigtop"))
    el("live").textContent = invite
    Store.listen { live ->
        fillTop(el("bigtop"))
        el("live").textContent = live.ifEmpty { invite }
        window.clearTimeout(timer)
        timer = window.setTimeout({ el("live").textContent = invite }, 30_000)
    }
    val clear = el("clear")
    var armed = false
    clear.addEventListener("click", {
        if (armed) {
            Store.clear()
            fillTop(el("bigtop"))
        }
        armed = !armed
        clear.textContent = if (armed) "Tap again to erase today's scores" else "Clear today's scores"
    })
}

fun main() {
    val query = URLSearchParams(window.location.search)
    if (query.get("view") == "board") {
        showBigBoard()
    } else {
        Game(query.get("seed")?.toIntOrNull(), (query.get("idle")?.toDoubleOrNull() ?: 45.0) * 1000)
    }
    if (window.location.protocol != "file:") {
        val worker: dynamic = window.navigator.asDynamic().serviceWorker
        if (worker != null) worker.register("sw.js")
    }
}
