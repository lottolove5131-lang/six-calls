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

private const val DEMO_READ_MS = 3_200.0
private const val MAX_FRAME_MS = 250.0
private const val HEARTBEAT_MS = 1_000
private const val MISSES_BEFORE_RESET = 3
private val BLOCKED = setOf("ASS", "FAG", "FUK", "FUC", "CUM", "KKK", "NIG", "TIT", "SEX")

/** A tap this soon after the last fight was meant for the fight. */
private const val TRAP_DEAF_MS = 350.0
private const val DEMO_LINE = "Blue is you. The shorter rail arrives first. A tie goes to red."

class Game(private val fixedSeed: Int?, private val idleMs: Double) {
    private val calm = window.matchMedia("(prefers-reduced-motion: reduce)").matches
    private val wide = window.matchMedia("(min-width: 900px) and (min-aspect-ratio: 5/4)")
    private var phase = Phase.ATTRACT
    private var elapsed = 0.0
    private var lastFrame = 0.0
    private var session = Session(newMatch())
    private var play: Play? = null
    private var shown: RoundRecord? = null
    private var judged = false

    /** Someone who played earlier, and one of their calls with the lane hidden. The seventh tap is about them. */
    private var rivalGame: Pair<Study, SavedGame>? = null
    private var posted: Int? = null
    private var read = 0
    private val source = Random.nextInt(1, Int.MAX_VALUE).toString(36)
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
        el("share").addEventListener("click", { saveShareCard(session.report(read), session.records) })
        el("entry").addEventListener("submit", { event -> event.preventDefault(); saveScore() })
        document.addEventListener("keydown", { event -> key(event as KeyboardEvent) })
        document.addEventListener("pointerdown", { if (phase == Phase.RESULT) elapsed = 0.0 })
        el("sound").addEventListener("click", { Sound.toggle(); showSound() })
        wide.addListener({ if (shown == null) drawBoard() })
        showSound()
        Link.listen { line ->
            if (line == Link.SCORES) showTop() else if (line == Link.HELLO) publish()
        }
        attract()
        window.setInterval({ publish() }, HEARTBEAT_MS)
        window.addEventListener("pagehide", { Link.send(Feed(source, Phase.ATTRACT, 0).encode()) })
        window.requestAnimationFrame(::frame)
    }

    private fun newMatch() = generateMatch(fixedSeed ?: Random.nextInt(1, Int.MAX_VALUE))

    /** Opens on a scene with backup, so the waiting screen shows the whole idea. */
    private fun demoSession(): Session {
        val match = newMatch()
        return Session(match.copy(scenes = match.scenes.drop(1) + match.scenes.take(1)))
    }

    private fun enter(next: Phase) {
        phase = next
        elapsed = 0.0
        document.body!!.setAttribute("data-phase", next.name.lowercase())
    }

    /** Tells the crowd's window where the match is. Repeated every second, so a window that opens late catches up. */
    private fun publish() {
        val feed = when (phase) {
            Phase.ATTRACT -> Feed(source, phase, 0, rival = rivalGame?.first?.name)
            Phase.TRAP -> rivalGame!!.let { (study, game) ->
                Feed(source, phase, elapsed.toInt(), game.seed, null, game.calls, study.name, posted)
            }

            else -> Feed(
                source,
                phase,
                elapsed.toInt(),
                session.match.seed,
                play,
                logged(session),
                read = read
            )
        }
        Link.send(feed.encode())
    }

    private fun logged(session: Session) = session.records.map { LoggedCall(it.outcome.call, it.usedMs) }

    /** The next frame is booked first, so one bad frame cannot stop the booth. */
    private fun frame(now: Double) {
        window.requestAnimationFrame(::frame)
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
                if (elapsed >= resolveMs(shown!!)) when {
                    abandoned() -> attract()
                    session.state.finished -> askForRead()
                    else -> startRound()
                }
            }

            Phase.TRAP -> shown.let { answer ->
                if (answer == null) countDown(TRAP_MS) { finish() } else {
                    animate(elapsed)
                    if (elapsed >= settledMs(answer.outcome.view!!) + TRAP_READ_MS) finish()
                }
            }

            Phase.RESULT -> {
                val left = ceil((idleMs - elapsed) / 1000).toInt()
                el("idle").textContent = "Next player in ${left}s. Touch anywhere to stay."
                if (elapsed >= idleMs) attract()
            }
        }
    }

    private fun abandoned() = session.records.takeLast(MISSES_BEFORE_RESET)
        .let { last -> last.size == MISSES_BEFORE_RESET && last.all { it.outcome.call == null } }

    private fun attract() {
        session = demoSession()
        shown = null
        rivalGame = findRival()
        enter(Phase.ATTRACT)
        showTop()
        drawBoard()
        el("message").textContent = DEMO_LINE
        el("dare").textContent =
            rivalGame?.first?.let { "After your six calls you get one tap to read ${it.owner}." } ?: ""
        publish()
    }

    private fun demo() {
        if (shown == null && elapsed >= DEMO_READ_MS) {
            commit(session.solver.best(session.state), 0)
            elapsed = 0.0
        } else if (shown != null) {
            animate(elapsed)
            if (elapsed >= resolveMs(shown!!)) {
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
        session = Session(newMatch())
        read = 0
        shown = null
        play = null
        initials.fill(0)
        slot = 0
        window.scrollTo(0.0, 0.0)
        enter(Phase.COUNT)
        drawStatus()
        drawBoard()
        el("message").textContent = "Your squad is blue. Theirs is red."
        publish()
    }

    private fun startRound() {
        shown = null
        play = null
        enter(Phase.DECIDE)
        drawStatus()
        drawBoard()
        el("message").textContent = hint()
        publish()
    }

    private fun hint(): String {
        val state = session.state
        return when {
            state.round == 0 -> "Tap a lane where your 5 beats their guards. Ties go to red."
            state.round == 1 -> "Backup counts if it arrives first or with you." + if (state.alert != null) " Red adds 1 guard where you just were." else ""
            state.round == 2 -> "Plays below work once each. Tap one, then a lane."
            state.round == ROUNDS - 1 && state.plays.isNotEmpty() -> "Last call. Unused plays are worth nothing after it."
            state.round == ROUNDS - 1 -> "Last call. Check the times."
            state.round == ROUNDS - 2 -> "From here on, one second decides it. Check the times."
            state.alert != null -> "They expect you in lane ${state.alert + 1}, so it has 1 more guard."
            else -> "Tap a lane."
        }
    }

    private fun runClock() = clockMs(session.state.round).let { limit -> countDown(limit) { commit(null, limit) } }

    private fun countDown(limit: Int, over: () -> Unit) {
        val left = (limit - elapsed).coerceAtLeast(0.0)
        val second = ceil(left / 1000).toInt()
        if (second != lastSecond && second in 1..3) Sound.tick()
        lastSecond = second
        el("clockfill").style.transform = "scaleX(${left / limit})"
        el("clocknum").textContent = "$second"
        el("clock").classList.toggle("late", second <= 3)
        if (left <= 0.0) over()
    }

    /** The newest match of today that holds a good question. Without one, a scripted player stands in, and is called that. */
    private fun findRival(): Pair<Study, SavedGame>? = Store.games().firstNotNullOfOrNull { game ->
        try {
            study(replay(game.seed, game.calls), game.name)?.let { it to game }
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IllegalStateException) {
            null
        }
    }

    private fun houseRival() =
        house(newMatch().seed).let { study(it, HOUSE)!! to SavedGame(HOUSE, it.match.seed, logged(it)) }

    /** The seventh tap. The player changes sides and guards the lane they think an earlier player called. */
    private fun askForRead() {
        val rival = findRival() ?: houseRival()
        rivalGame = rival
        Store.keep(SavedGame("", session.match.seed, logged(session)))
        posted = null
        shown = null
        play = null
        enter(Phase.TRAP)
        val study = rival.first
        el("turncoat").textContent =
            if (study.name.isEmpty()) "Now read the last player!" else "Now read ${study.name}!"
        el("theirs").textContent =
            (if (study.name == HOUSE) "House is a scripted player. " else "") +
                    "Which lane did they pick here? In ${study.clues.first().of} other calls they went for:"
        fillClues(el("clues"), study)
        el("message").textContent =
            "${study.played()}Tap where they went. Right adds the blue number, wrong adds nothing."
        drawStudy()
        publish()
    }

    private fun post(lane: Int) {
        val (study, _) = rivalGame!!
        posted = lane
        shown = study.guarded(lane)
        judged = false
        read = study.bonus(lane)
        elapsed = 0.0
        drawStudy()
        panels.forEachIndexed { at, panel -> panel.mark(if (at == study.call.lane) "chosen" else if (at == lane) "waited" else "off") }
        el("message").textContent = "Here they come!"
        Sound.trap()
        buzz(20)
        publish()
    }

    private fun drawStudy() {
        val study = rivalGame!!.first
        panels.forEachIndexed { lane, panel ->
            panel.show(
                study.view(lane, posted),
                study.call.play == Play.DOUBLE,
                wide.matches,
                if (study.name.length == 3) study.name else "Them",
                if (lane == posted) "$POSTED_GUARDS yours" else NEW_GUARD
            )
        }
    }

    private fun toggle(option: Play) {
        if (phase != Phase.DECIDE || option !in session.state.plays) return
        play = if (play == option) null else option
        drawBoard()
        publish()
    }

    private fun pick(lane: Int) {
        when (phase) {
            Phase.ATTRACT -> begin()
            Phase.DECIDE -> commit(Call(lane, play), elapsed.toInt())
            Phase.TRAP -> if (posted == null && elapsed >= TRAP_DEAF_MS) post(lane)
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
            panel.show(
                viewLane(record.state, record.scene, lane, used),
                used == Play.DOUBLE,
                wide.matches
            )
        }
        panels.forEachIndexed { lane, panel -> panel.mark(if (lane == call?.lane) "chosen" else "off") }
        el("message").textContent =
            if (call == null) "${headline(record)} ${explain(record.outcome)}" else "Lane ${call.lane + 1}, go!"
        if (phase != Phase.RESOLVE) return
        if (call == null) Sound.held() else Sound.go()
        if (call == null) {
            drawStatus()
            reveal(record)
        }
        buzz(20)
        publish()
    }

    private fun animate(ms: Double) {
        val record = shown ?: return
        val call = record.outcome.call ?: return
        val view = record.outcome.view!!
        if (judged) return
        val shot = stage(record.outcome, if (calm) settledMs(view).toDouble() else ms)
        panels[call.lane].play(view, record.outcome, shot, if (calm) view.travel.toDouble() else ms / STEP_MS)
        if (shot.fight < 1.0) return
        judged = true
        panels[call.lane].settle(record.outcome)
        if (phase == Phase.TRAP) return settleRead()
        reveal(record)
        el("message").textContent = "${headline(record)} ${explain(record.outcome)}"
        if (phase == Phase.RESOLVE) {
            if (record.outcome.taken) Sound.taken() else Sound.held()
            buzz(if (record.outcome.taken) 40 else 120)
            drawStatus()
        }
    }

    private fun settleRead() {
        val study = rivalGame!!.first
        el("message").textContent = "${study.headline(posted!!)}${if (read > 0) " +$read." else ""} ${study.reason()}"
        if (read > 0) Sound.taken() else Sound.held()
        buzz(if (read > 0) 40 else 120)
        if (read == 0) {
            Store.creditFooled(study.name)
            showTop()
        }
    }

    /** Shows what the other lanes would have paid, so the player sees the call and not only the fight. */
    private fun reveal(record: RoundRecord) = lanePayoffs(record).forEachIndexed { lane, points ->
        if (lane != record.outcome.call?.lane) panels[lane].reveal(points)
    }

    private fun buzz(ms: Int) {
        val device: dynamic = window.navigator
        if (device.vibrate != null) device.vibrate(ms)
    }

    private fun drawBoard() {
        val state = session.state
        panels.forEachIndexed { lane, panel ->
            panel.show(
                viewLane(state, session.scene, lane, play),
                play == Play.DOUBLE,
                wide.matches
            )
        }
        playButtons.forEach { (option, button) ->
            button.disabled = option !in session.state.plays
            button.setAttribute("aria-pressed", "${play == option}")
        }
    }

    private fun drawStatus() {
        el("score").textContent = "${session.state.points}"
        fillPips(el("pips"), session)
    }

    private fun finish() {
        val report = session.report(read)
        enter(Phase.RESULT)
        el("rating").textContent = "${report.rating}"
        el("style").textContent = report.style.name
        el("evidence").textContent = report.style.evidence
        el("tip").textContent = report.style.tip
        fillCalls(el("calls"), session, read) { it.outcome.call?.let { call -> "Lane ${call.lane + 1}" } ?: "No call" }
        val miss = report.visibleMiss
        el("turning").textContent = when {
            report.points == report.perfect -> "${report.points} points. Nobody can score more on this match."
            miss == null -> "${report.points} of ${report.perfect} points. You took the best open lane every time. Plays make the rest."
            else -> "${report.points} of ${report.perfect} points. The one to remember, call ${miss.round + 1}:"
        }
        showMiss(miss)
        el("entry").classList.toggle("open", Store.qualifies(report.rating))
        el("saved").textContent = ""
        drawSlots()
        el("result").focus()
        window.scrollTo(0.0, 0.0)
        publish()
    }

    private fun showMiss(miss: VisibleMiss?) {
        val compare = el("compare")
        compare.textContent = ""
        if (miss == null) return
        val record = session.records[miss.round]
        fun card(title: String, outcome: Outcome) = make("div", style = if (outcome.taken) "won" else "").also { box ->
            val call = outcome.call
            val where =
                if (call == null) "No call" else "Lane ${call.lane + 1}" + (call.play?.let { " with ${it.title}" }
                    ?: "")
            box.append(
                make("span", title),
                make("b", where),
                make("b", if (outcome.taken) "+${outcome.points}" else "0"),
                make("span", explain(outcome))
            )
        }
        compare.append(
            card("Your call", record.outcome),
            card("Better", resolve(record.state, record.scene, miss.better))
        )
    }

    private fun saveScore() {
        if (!el("entry").classList.contains("open")) return
        val name = initials.map { 'A' + it }.joinToString("")
        if (name in BLOCKED) {
            el("saved").textContent = "Pick different initials."
            return
        }
        val entry = Entry(name, session.report(read).rating, Date.now(), if (read > 0) rivalGame!!.first.name else "")
        Store.add(entry)
        Store.nameNewestGame(name)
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

    private fun drawSlots() =
        initials.forEachIndexed { index, letter -> el("slot$index").textContent = "${'A' + letter}" }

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

            Phase.TRAP -> when (pressed) {
                "1", "2", "3" -> pick(pressed.toInt() - 1)
                "arrowleft", "arrowup" -> moveFocus(-1)
                "arrowright", "arrowdown" -> moveFocus(1)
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

fun main() {
    val query = URLSearchParams(window.location.search)
    if (query.get("view") == "board") {
        Board()
    } else {
        Game(query.get("seed")?.toIntOrNull(), (query.get("idle")?.toDoubleOrNull() ?: 10.0) * 1000)
    }
    if (window.location.protocol != "file:") {
        val worker: dynamic = window.navigator.asDynamic().serviceWorker
        if (worker != null) worker.register("sw.js")
    }
}
