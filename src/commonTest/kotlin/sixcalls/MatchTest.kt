package sixcalls

import kotlin.test.*

class MatchTest {
    private val matches = (1..300).map { generateMatch(it) }

    @Test fun sameSeedSameMatch() {
        for (match in matches.take(50)) assertEquals(match, generateMatch(match.seed))
    }

    @Test fun knownSeedStaysFixedAcrossPlatforms() {
        assertEquals(KNOWN_SEED_FINGERPRINT, fingerprint(generateMatch(2027)))
    }

    @Test fun sameCallsSameReport() {
        for (match in matches.take(50)) {
            val runs = List(2) {
                val dice = Dice(match.seed)
                val session = Session(match)
                while (!session.state.finished) {
                    val options = legalCalls(session.state)
                    session.submit(options[dice.next(0, options.lastIndex)], dice.next(0, 9000))
                }
                session.report()
            }
            assertEquals(runs[0], runs[1])
        }
    }

    @Test fun everyReachableSituationHasALaneYouCanTakeWithoutAPlay() {
        for (match in matches) match.scenes.forEachIndexed { round, scene ->
            assertTrue(alwaysPlayable(scene, round), "seed ${match.seed} round $round")
        }
    }

    @Test fun everyPathReachesTheEndInSixCalls() {
        for (match in matches.take(20)) {
            var frontier = setOf(MatchState())
            repeat(ROUNDS) {
                frontier = frontier.flatMap { state ->
                    (legalCalls(state) + null).map { advance(state, resolve(state, match.scenes[state.round], it)).copy(points = 0) }
                }.toSet()
            }
            assertTrue(frontier.isNotEmpty() && frontier.all { it.finished })
        }
    }

    @Test fun solverAgreesWithBruteForce() {
        fun brute(match: Match, state: MatchState): Int = if (state.finished) 0 else legalCalls(state).maxOf {
            val outcome = resolve(state, match.scenes[state.round], it)
            outcome.points + brute(match, advance(state, outcome))
        }
        for (match in matches.take(3)) {
            val late = MatchState(round = 2, alert = 1)
            assertEquals(brute(match, late), Solver(match.scenes).remaining(late))
        }
    }

    @Test fun habitsNeverBeatReading() {
        for (match in matches) for ((habit, limit) in HABIT_LIMITS) {
            assertTrue(playOut(match.scenes, habit.choose) * 100 <= match.perfect * limit, "seed ${match.seed} $habit")
        }
    }

    @Test fun perfectPlayRatesNineHundredPlusSpeed() {
        for (match in matches.take(50)) {
            val session = Session(match)
            while (!session.state.finished) session.submit(session.solver.best(session.state), 0)
            val report = session.report()
            assertEquals(match.perfect, report.points)
            assertNull(report.turningPoint)
            assertTrue(report.rating in 900..1000)
        }
    }

    @Test fun missingEveryClockStillEndsWithAReport() {
        val session = Session(matches.first())
        while (!session.state.finished) session.submit(null, CLOCK_MS)
        val report = session.report()
        assertEquals(0, report.rating)
        assertEquals("The Overthinker", report.style.name)
        assertNotNull(report.turningPoint)
    }

    @Test fun slowestMatchFitsInNinetySeconds() {
        assertTrue(LONGEST_MATCH_MS <= 90_000, "$LONGEST_MATCH_MS ms")
    }

    private fun fingerprint(match: Match) = match.scenes.joinToString("|") { scene ->
        scene.lanes.joinToString(",") { "${it.value / 100}${it.guards}${it.backup}${it.backupTime}${it.travel}" }
    }

    private companion object {
        const val KNOWN_SEED_FINGERPRINT = "11004,36004,26002|24322,15455,32252|34416,21145,12343|11252,21352,32355|22005,15256,33423|33365,23456,11004"
    }
}
