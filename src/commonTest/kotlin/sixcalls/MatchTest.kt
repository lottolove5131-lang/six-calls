package sixcalls

import kotlin.test.*

internal val matches by lazy { (1..300).map { generateMatch(it) } }

class MatchTest {
    @Test
    fun sameSeedSameMatch() {
        for (match in matches.take(50)) assertEquals(match, generateMatch(match.seed))
    }

    @Test
    fun knownSeedStaysFixedAcrossPlatforms() {
        assertEquals(KNOWN_SEED_FINGERPRINT, fingerprint(generateMatch(2027)))
    }

    @Test
    fun sameCallsSameReport() {
        for (match in matches.take(50)) {
            val runs = List(2) {
                val dice = Dice(match.seed)
                val session = Session(match)
                while (!session.state.finished) {
                    val options = legalCalls(session.state, session.scene)
                    session.submit(options[dice.next(0, options.lastIndex)], dice.next(0, 9000))
                }
                session.report()
            }
            assertEquals(runs[0], runs[1])
        }
    }

    @Test
    fun everyReachableSituationHasALaneYouCanTakeWithoutYourOwnPlays() {
        for (match in matches) match.scenes.forEachIndexed { round, scene ->
            assertTrue(alwaysPlayable(scene, round), "seed ${match.seed} round $round")
        }
    }

    @Test
    fun everyPathReachesTheEndInSixCalls() {
        for (match in matches.take(20)) {
            var frontier = setOf(MatchState())
            repeat(ROUNDS) {
                frontier = frontier.flatMap { state ->
                    (legalCalls(state, match.scenes[state.round]) + null).map {
                        advance(state, resolve(state, match.scenes[state.round], it)).copy(
                            points = 0
                        )
                    }
                }.toSet()
            }
            assertTrue(frontier.isNotEmpty() && frontier.all { it.finished })
        }
    }

    @Test
    fun solverAgreesWithBruteForce() {
        fun brute(match: Match, state: MatchState): Int =
            if (state.finished) 0 else legalCalls(state, match.scenes[state.round]).maxOf {
                val outcome = resolve(state, match.scenes[state.round], it)
                outcome.points + brute(match, advance(state, outcome))
            }
        for (match in matches.take(3)) {
            val late = MatchState(round = 2, alert = 1)
            assertEquals(brute(match, late), Solver(match.scenes).remaining(late))
        }
    }

    @Test
    fun habitsNeverBeatReading() {
        for (match in matches) for ((habit, limit) in HABIT_LIMITS) {
            assertTrue(
                playOut(match.scenes, choose = habit.choose) * 100 <= match.perfect * limit,
                "seed ${match.seed} $habit"
            )
        }
    }

    @Test
    fun perfectPlayRatesNineHundredPlusSpeed() {
        for (match in matches.take(50)) {
            val session = Session(match)
            while (!session.state.finished) session.submit(session.solver.best(session.state), 0)
            val report = session.report()
            assertEquals(match.perfect, report.points)
            assertTrue(report.rating in 900..1000)
        }
    }

    @Test
    fun missingEveryClockStillEndsWithAReport() {
        val session = Session(matches.first())
        while (!session.state.finished) session.submit(null, clockMs(session.state.round))
        val report = session.report()
        assertEquals(0, report.rating)
        assertEquals("The Overthinker", report.style.name)
        assertNotNull(report.visibleMiss)
    }

    @Test
    fun visibleMissIsTheBestSamePlayCallOnThatRound() {
        for (match in matches.take(50)) {
            val dice = Dice(match.seed)
            val session = Session(match)
            while (!session.state.finished) {
                val options = legalCalls(session.state, session.scene) + null
                session.submit(options[dice.next(0, options.lastIndex)], 0)
            }
            val gaps = session.records.map { record ->
                val plays = setOf(null, record.scene.lastPlay ?: record.outcome.call?.play)
                legalCalls(record.state, record.scene).filter { it.play in plays }
                    .maxOf { resolve(record.state, record.scene, it).points } - record.outcome.points
            }
            val miss = session.report().visibleMiss
            assertEquals(gaps.max().takeIf { it > 0 }, miss?.gain, "seed ${match.seed}")
            if (miss != null) {
                val record = session.records[miss.round]
                assertEquals(gaps[miss.round], miss.gain)
                assertTrue(miss.better.play in setOf(null, record.scene.lastPlay ?: record.outcome.call?.play))
                assertEquals(record.outcome.points + miss.gain, resolve(record.state, record.scene, miss.better).points)
            }
        }
    }

    @Test
    fun perfectPlayerWhoGivesUpPointsNowStillFinishesPerfect() {
        val sacrifices = matches.count { match ->
            val session = Session(match)
            while (!session.state.finished) session.submit(session.solver.best(session.state), 0)
            val report = session.report()
            assertEquals(match.perfect, report.points, "seed ${match.seed}")
            report.visibleMiss != null
        }
        assertTrue(sacrifices > 0, "no seed makes perfect play pass up points on the board")
    }

    @Test
    fun slowestMatchFitsInNinetySeconds() {
        assertTrue(LONGEST_MATCH_MS <= 90_000, "$LONGEST_MATCH_MS ms")
    }

    private fun fingerprint(match: Match) = match.scenes.joinToString("|") { scene ->
        scene.lanes.joinToString(",") { "${it.value / 100}${it.guards}${it.backup}${it.backupTime}${it.travel}" } + (scene.lastPlay?.name?.take(
            1
        ) ?: "")
    }

    private companion object {
        const val KNOWN_SEED_FINGERPRINT =
            "22004,35004,13006|35455,12252,25005|21426,32352,12353|12113,34004,22325|32454,21412,11422|22332,31412,11004F"
    }
}
