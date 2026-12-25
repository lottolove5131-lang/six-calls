package sixcalls

import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.HTMLCanvasElement
import kotlin.math.ceil
import kotlin.random.Random

private const val SILENCE_MS = 3_500.0
private const val STANDINGS_MS = 9_000.0
private const val PUZZLE_MS = 6_000.0
private const val ANSWER_MS = 5_000.0
private const val DRIFT_MS = 180.0

/** The crowd's screen. Shows the match in the other window, or a puzzle and the standings when nobody is playing. */
class Board {
    private val calm = window.matchMedia("(prefers-reduced-motion: reduce)").matches
    private val arena = Arena(el("arena") as HTMLCanvasElement, calm)
    private var feed: Feed? = null
    private var session: Session? = null
    private var startedAt = 0.0
    private var heardAt = Double.NEGATIVE_INFINITY
    private var stakes = ""

    /** Who the next player can read, heard while nobody is playing. */
    private var rival: String? = null
    private var study: Study? = null

    private var puzzle = newPuzzle(0)
    private var puzzles = 0
    private var idleSince = 0.0
    private var show = ""

    init {
        document.body!!.setAttribute("data-phase", "board")
        fillTop(el("bigtop"))
        Link.listen(::hear)
        Link.send(Link.HELLO)
        window.requestAnimationFrame(::frame)
    }

    private fun live(now: Double) = now - heardAt < SILENCE_MS && feed.let { it != null && it.phase != Phase.ATTRACT }

    private fun hear(line: String) {
        if (line == Link.SCORES) return refreshScores()
        val news = Feed.decode(line) ?: return
        val now = window.performance.now()
        val current = feed
        if (current != null && news.source != current.source && live(now)) return
        heardAt = now
        if (news.phase == Phase.ATTRACT) rival = news.rival
        val started = now - news.ageMs
        if (current != null && current.copy(ageMs = news.ageMs) == news) {
            if (started - startedAt !in -DRIFT_MS..DRIFT_MS) startedAt = started
            return
        }
        val replayed = if (news.phase == Phase.ATTRACT) null else try {
            news.replay()
        } catch (_: IllegalArgumentException) {
            return
        } catch (_: IllegalStateException) {
            return
        }
        val samePhase = current != null && current.copy(ageMs = 0, play = null) == news.copy(ageMs = 0, play = null)
        val asked = if (news.phase == Phase.TRAP) study(replayed!!, news.rival ?: return) ?: return else null
        feed = news
        session = replayed
        study = asked
        if (!samePhase) startedAt = started
        if (replayed != null && news.phase != Phase.TRAP) refreshStatus(replayed, news.phase)
    }

    private fun refreshScores() {
        fillTop(el("bigtop"))
        val current = session ?: return
        if (feed!!.phase != Phase.TRAP) refreshStatus(current, feed!!.phase)
    }

    private fun refreshStatus(session: Session, phase: Phase) {
        val settled = if (phase == Phase.RESOLVE) before(session) else session
        fillPips(el("boardpips"), settled)
        say("boardscore", "${settled.state.points}")
        showPlays(if (settled.state.finished) emptySet() else settled.state.plays, feed?.play)
        val ratings = Store.today().map { it.rating }
        stakes = when {
            settled.state.finished -> ""
            ratings.isEmpty() -> "First score of the day"
            else -> placeStillPossible(settled, ratings).let { place ->
                when {
                    place > Store.SIZE -> "${settled.records.count { it.outcome.taken }} of ${settled.records.size} lanes taken so far"
                    settled.state.round == ROUNDS - 1 -> "Last call. Can still finish #$place today"
                    else -> "Can still finish #$place today"
                }
            }
        }
        if (phase == Phase.RESULT) fillResult(session, ratings)
    }

    private fun showPlays(left: Set<Play>, ready: Play?) {
        val plays = el("boardplays")
        plays.textContent = ""
        Play.entries.forEach { play ->
            plays.appendChild(make("li", play.title, if (play !in left) "used" else if (play == ready) "ready" else ""))
        }
    }

    /** The score the crowd has seen so far, while the newest call is still being fought. */
    private fun before(session: Session) = Session(session.match).also { copy ->
        session.records.dropLast(1).forEach { copy.submit(it.outcome.call, it.usedMs) }
    }

    private fun fillResult(session: Session, ratings: List<Int>) {
        val report = session.report(feed!!.read)
        say("boardrating", "${report.rating}")
        say("boardstyle", report.style.name)
        val place = ratings.count { it > report.rating } + 1
        say(
            "boardplace",
            "${report.points} of ${report.perfect} points" + if (place <= Store.SIZE && report.rating > 0) ", #$place today" else ""
        )
        fillCalls(el("boardcalls"), session, feed!!.read) { if (isBestLane(it)) headline(it) else judgement(it) }
    }

    private fun frame(now: Double) {
        window.requestAnimationFrame(::frame)
        if (live(now)) {
            idleSince = now
            showMatch(feed!!, session!!, maxOf(0.0, now - startedAt))
        } else {
            feed = null
            session = null
            showIdle(now - idleSince, now)
        }
    }

    private fun showMatch(feed: Feed, session: Session, age: Double) {
        when (feed.phase) {
            Phase.COUNT -> {
                screen("lanes")
                val left = ceil((COUNT_IN_MS - age) / 1000).toInt().coerceAtLeast(1)
                caption(
                    "New player in $left",
                    "Call it before they do.",
                    stakes,
                    ""
                )
                waiting(session, null, 10_000.0)
                clock(0.0, 1.0)
            }

            Phase.DECIDE -> {
                screen("lanes")
                val limit = clockMs(session.state.round).toDouble()
                caption(
                    "Which lane would you call?",
                    feed.play?.let { "${it.title} is on: ${it.effect.lowercase()}" } ?: RULE,
                    lastVerdict(session, age) ?: habitsSoFar(session.records).ifEmpty { stakes },
                    ""
                )
                waiting(session, feed.play, age)
                clock(maxOf(0.0, limit - age), limit)
            }

            Phase.RESOLVE -> {
                screen("lanes")
                clock(0.0, 1.0)
                resolve(session.records.last(), age, stakes)
            }

            Phase.TRAP -> {
                screen("lanes")
                read(study!!, feed.posted, age)
            }

            Phase.RESULT -> screen("result")
            Phase.ATTRACT -> Unit
        }
    }

    /** The call before stays readable while the next one starts. */
    private fun lastVerdict(session: Session, age: Double): String? =
        session.records.lastOrNull()?.takeIf { age < VERDICT_STAYS_MS }
            ?.let { "Call ${session.records.size}: ${judgement(it)}" }

    /** The player has changed sides. The crowd sees the same evidence and can shout the answer. */
    private fun read(study: Study, posted: Int?, age: Double) {
        val scenes = List(LANES) { LaneScene(study.view(it, posted), study.call.play == Play.DOUBLE, NEW_ON_BOARD) }
        val next =
            if (study.name == HOUSE) "House is a scripted player." else "Next in line: you will read this player."
        if (posted == null) {
            caption(
                "Which lane did ${study.owner} pick?",
                study.played() + study.clues.joinToString(". ") { "Lane ${it.lane + 1}, ${it.pull.short}: ${it.times} of ${it.of}, +${it.bonus}" },
                next,
                "lost"
            )
            arena.waiting(scenes, age)
            return clock(maxOf(0.0, TRAP_MS - age), TRAP_MS.toDouble())
        }
        clock(0.0, 1.0)
        val record = study.guarded(posted)
        arena.fighting(scenes, record, age)
        val decided = if (calm) Arena.CALM_HOLD_MS else settledMs(record.outcome.view!!) - FIGHT_MS * 0.2
        if (age < decided) caption("Guards in lane ${posted + 1}. Here they come!", "", next, "")
        else caption(
            study.headline(posted) + study.bonus(posted).let { if (it > 0) " +$it" else "" },
            study.reason(),
            next,
            if (posted == study.call.lane) "won best" else "lost"
        )
    }

    private fun waiting(session: Session, play: Play?, age: Double) {
        val state = session.state
        arena.waiting(List(LANES) {
            LaneScene(
                viewLane(state, session.scene, it, play),
                play == Play.DOUBLE,
                NEW_ON_BOARD
            )
        }, age)
    }

    private fun resolve(record: RoundRecord, age: Double, stakes: String) {
        val call = record.outcome.call
        val scenes = List(LANES) { lane ->
            val play = call?.play.takeIf { lane == call?.lane }
            LaneScene(viewLane(record.state, record.scene, lane, play), play == Play.DOUBLE)
        }
        arena.fighting(scenes, record, age)
        val view = record.outcome.view
        val decided = if (view == null) 0.0 else if (calm) Arena.CALM_HOLD_MS else settledMs(view) - FIGHT_MS * 0.2
        when {
            age >= decided -> {
                val mood = if (!record.outcome.taken) "lost" else if (isBestLane(record)) "won best" else "won"
                val points = if (record.outcome.taken) " +${record.outcome.points}" else ""
                caption(headline(record) + points, explain(record.outcome), judgement(record), mood)
            }

            call != null -> caption("Lane ${call.lane + 1}${call.play?.let { " with ${it.title}" } ?: ""}!",
                "",
                stakes,
                "")
        }
    }

    private fun showIdle(age: Double, now: Double) {
        val turn = age % (STANDINGS_MS + PUZZLE_MS + ANSWER_MS)
        if (turn < STANDINGS_MS) {
            say(
                "bigdare",
                rival?.let { name -> "Six calls, then one tap to read ${name.ifEmpty { "the last player" }}." } ?: "")
            return screen("standings")
        }
        val number = (age / (STANDINGS_MS + PUZZLE_MS + ANSWER_MS)).toInt() + 1
        if (number != puzzles) {
            puzzles = number
            puzzle = newPuzzle(number)
        }
        screen("lanes")
        val at = turn - STANDINGS_MS
        val left = "Next player: step up. Six calls, 90 seconds."
        if (at < PUZZLE_MS) {
            caption("Which lane would you call?", RULE, left, "")
            waiting(puzzle.first, null, at)
            clock(PUZZLE_MS - at, PUZZLE_MS)
        } else {
            clock(0.0, 1.0)
            resolve(puzzle.second, at - PUZZLE_MS, left)
        }
    }

    /** A real position from a real match, answered in a different style each time so the crowd sees every kind of ending. */
    private fun newPuzzle(number: Int): Pair<Session, RoundRecord> {
        val wanted = PUZZLE_ENDINGS[number % PUZZLE_ENDINGS.size]
        while (true) {
            val match = generateMatch(Random.nextInt(1, Int.MAX_VALUE))
            val session = Session(match.copy(scenes = match.scenes.drop(2) + match.scenes.take(2)))
            val record = (0 until LANES).map {
                RoundRecord(
                    session.state,
                    session.scene,
                    resolve(session.state, session.scene, Call(it)),
                    0
                )
            }
                .firstOrNull { momentOf(it) == wanted }
            if (record != null) return session to record
        }
    }

    private fun screen(name: String) {
        if (show == name) return
        show = name
        el("board").setAttribute("data-show", name)
        if (name != "lanes") say("stakes", "")
        el("board").classList.toggle("unattended", feed == null)
    }

    private fun caption(cue: String, why: String, stakes: String, mood: String) {
        say("cue", cue)
        say("why", why)
        say("stakes", stakes)
        if (el("cue").className != mood) el("cue").className = mood
        el("board").classList.toggle("unattended", feed == null || feed!!.phase == Phase.TRAP)
    }

    private fun clock(left: Double, limit: Double) {
        el("boardclockfill").style.transform = "scaleX(${left / limit})"
        say("boardclocknum", if (left > 0) "${ceil(left / 1000).toInt()}" else "")
        el("boardclock").classList.toggle("late", left <= 3_000)
    }

    private companion object {
        const val VERDICT_STAYS_MS = 2_200.0
        const val NEW_ON_BOARD = "+1: they expect you here"
        const val RULE = "Blue needs more players than red on arrival. Ties go to red."
        val PUZZLE_ENDINGS = listOf(Moment.JUST_IN_TIME, Moment.AMBUSHED, Moment.BY_ONE, Moment.SWEEP)
    }
}
