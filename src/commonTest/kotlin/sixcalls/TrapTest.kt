package sixcalls

import kotlin.test.*

/** The seventh tap: the player who just finished guards the next player's last call. */
class TrapTest {
    private val last = ROUNDS - 1

    private fun untilLastCall(match: Match): Session = Session(match).also { session ->
        while (session.state.round < last) session.submit(Call(session.state.round % LANES), 1_000)
    }

    @Test
    fun guardsStandOnlyOnTheLastCallAndOnlyInTheChosenLane() {
        for (match in matches.take(40)) for (lane in 0 until LANES) {
            val session = Session(match.guardedBy(Trap(lane, "ACE")))
            while (!session.state.finished) {
                val state = session.state
                val before = session.records.lastOrNull()?.outcome?.call?.lane
                for (at in 0 until LANES) {
                    val expected =
                        if (state.round == last) (if (at == lane) TRAP_GUARDS else 0) else if (at == before) 1 else 0
                    assertEquals(
                        session.scene.lanes[at].guards + expected,
                        viewLane(state, session.scene, at, null).guards
                    )
                }
                session.submit(Call(state.round % LANES), 0)
            }
        }
    }

    @Test
    fun withNobodyBeforeYouTheOrdinaryRuleApplies() {
        val session = untilLastCall(matches.first())
        assertFalse(session.state.isDuel)
        assertEquals((last - 1) % LANES, session.state.alert)
    }

    @Test
    fun whereTheGuardsGoAlwaysMattersAndNeverShutsEverything() {
        for (match in matches) {
            val scene = match.scenes[last]
            val costs = (0 until LANES).map { trapCost(scene, it) }
            assertTrue(costs.max() > 0 && costs.min() == 0, "seed ${match.seed}: $costs")
            for (lane in 0 until LANES) {
                val state = MatchState(round = last, alert = lane, trap = Trap(lane))
                assertTrue(
                    (0 until LANES).any { resolve(state, scene, Call(it)).taken },
                    "seed ${match.seed} lane $lane"
                )
            }
        }
    }

    @Test
    fun aGuardedMatchIsStillFairAndItsBestScoreIsReachable() {
        for (match in matches.take(100)) for (trap in possibleTraps) {
            val guarded = match.guardedBy(trap)
            for ((habit, limit) in HABIT_LIMITS) {
                assertTrue(
                    playOut(guarded.scenes, trap, habit.choose) * 100 <= guarded.perfect * limit,
                    "seed ${match.seed} $trap $habit"
                )
            }
            val session = Session(guarded)
            while (!session.state.finished) session.submit(session.solver.best(session.state), 0)
            assertEquals(guarded.perfect, session.report().points)
            assertTrue(guarded.perfect <= match.perfect + 300)
        }
    }

    @Test
    fun thePreviousPlayerIsCreditedOnlyWhenTheirGuardsMadeTheDifference() {
        var stopped = 0
        var beaten = 0
        for (match in matches) for (lane in 0 until LANES) for (call in legalCalls(MatchState())) {
            val state = MatchState(round = last, alert = lane, trap = Trap(lane, "ACE"))
            val scene = match.scenes[last]
            val record = RoundRecord(state, scene, resolve(state, scene, call), 0)
            val without = resolve(MatchState(round = last), scene, call)
            assertEquals(call.lane == lane && without.taken && !record.outcome.taken, stoppedByTrap(record))
            when {
                stoppedByTrap(record) -> {
                    stopped++; assertEquals("ACE's guards held!", headline(record))
                }

                beatTheTrap(record) -> {
                    beaten++; assertEquals("Beat ACE's guards!", headline(record))
                }

                else -> assertFalse("ACE" in headline(record))
            }
        }
        assertTrue(stopped > 0 && beaten > 0)
    }

    @Test
    fun goingAroundTheGuardsPaysThemExactlyWhatItCosts() {
        for (match in matches) for (lane in 0 until LANES) {
            val scene = match.scenes[last]
            val state = MatchState(round = last, alert = lane, trap = Trap(lane, "ACE"))
            val open = MatchState(round = last)
            val around = bestLane(state, scene)
            val record = RoundRecord(state, scene, resolve(state, scene, Call(around)), 0)
            val cost = resolve(open, scene, Call(bestLane(open, scene))).points - record.outcome.points
            if (around == lane) assertEquals(0, detourCost(record)) else {
                assertEquals(cost, detourCost(record), "seed ${match.seed} lane $lane")
                assertEquals(cost > 0, guardsPaidOff(record))
                assertEquals(cost > 0, "ACE's guards cost you $cost " in explain(record))
            }
        }
    }

    @Test
    fun feintSendsThePostedGuardsAway() {
        val scene = matches.first().scenes[last]
        for (lane in 0 until LANES) {
            val state = MatchState(round = last, alert = lane, trap = Trap(lane))
            assertEquals(scene.lanes[lane].guards, viewLane(state, scene, lane, Play.FEINT).guards)
        }
    }

    @Test
    fun theVerdictAfterTheTapNamesTheRealCost() {
        for (match in matches.take(60)) for (lane in 0 until LANES) {
            val scene = match.scenes[last]
            val cost = trapCost(scene, lane)
            val verdict = trapVerdict(scene, lane)
            assertEquals(cost > 0, "Good read" in verdict)
            if (cost > 0) assertTrue(" $cost points" in verdict)
        }
    }

    @Test
    fun theCrowdSeesTheSameGuards() {
        for (match in matches.take(40)) for (by in listOf("", "ACE")) {
            val session = untilLastCall(match.guardedBy(Trap(match.seed % LANES, by)))
            val feed = Feed(
                "a1",
                Phase.DECIDE,
                10,
                match.seed,
                null,
                session.records.map { LoggedCall(it.outcome.call, it.usedMs) },
                session.match.trap
            )
            val received = Feed.decode(feed.encode())
            assertEquals(feed, received)
            assertEquals(session.state, received!!.replay().state)
            assertEquals(session.match, received.replay().match)
        }
    }
}
