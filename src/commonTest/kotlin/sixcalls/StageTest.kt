package sixcalls

import kotlin.math.abs
import kotlin.test.*

class StageTest {
    private val records by lazy {
        matches.take(60).flatMap { match ->
            match.scenes.flatMapIndexed { round, scene ->
                (possibleAlerts(round).map { MatchState(round, it) } + MatchState(
                    round,
                    0,
                    posted = 1
                )).flatMap { state ->
                    legalCalls(state).map { RoundRecord(state, scene, resolve(state, scene, it), 0) }
                }
            }
        }
    }

    @Test
    fun whoIsLeftStandingIsTheArithmetic() {
        for (record in records) {
            val outcome = record.outcome
            val view = outcome.view!!
            val shot = stage(outcome, settledMs(view).toDouble())
            val late = if (view.backupInTime) 0 else view.backup
            assertEquals(maxOf(0, outcome.margin), shot.standing(Side.US), "$view")
            assertEquals(maxOf(0, -outcome.margin) + late, shot.standing(Side.THEM), "$view")
            assertEquals(if (outcome.taken) 1.0 else 0.0, shot.flag, "$view")
        }
    }

    @Test
    fun nobodyJumpsBetweenFrames() {
        for (record in records.filterIndexed { index, _ -> index % 37 == 0 }) {
            val view = record.outcome.view!!
            var before = stage(record.outcome, 0.0)
            for (ms in 10..resolveMs(record) step 10) {
                val now = stage(record.outcome, ms.toDouble())
                now.fighters.zip(before.fighters).forEach { (a, b) ->
                    assertTrue(a.x.isFinite() && a.y.isFinite() && a.fall in 0.0..1.0)
                    assertTrue(abs(a.x - b.x) < 0.9, "$view at $ms: ${b.x} to ${a.x}")
                }
                before = now
            }
        }
    }

    @Test
    fun fightsStartWhereTheCrowdLastSawThem() {
        for (record in records.take(500)) {
            val view = record.outcome.view!!
            assertEquals(waiting(view).map { it.x }, stage(record.outcome, 0.0).fighters.map { it.x })
        }
    }

    @Test
    fun lateBackupStopsOutsideTheGate() {
        for (record in records.filter { it.outcome.view!!.run { backup > 0 && !backupInTime } }.take(200)) {
            val shot = stage(record.outcome, resolveMs(record).toDouble())
            assertTrue(shot.fighters.takeLast(record.outcome.view!!.backup).all { it.x > GATE })
        }
    }

    @Test
    fun aPlayThatChangedNothingIsPointedOut() {
        for (record in records) {
            val call = record.outcome.call!!
            val without = resolve(record.state, record.scene, call.copy(play = null)).points
            val expected =
                call.play != null && record.outcome.taken && without == record.outcome.points
            assertEquals(expected, wasUnneeded(record))
            if (expected && isBestLane(record)) assertTrue(call.play.title in judgement(record))
        }
    }

    @Test
    fun aWonFightCanStillBeTheWrongCall() {
        val wrongWins = records.filter { it.state.posted == null && it.outcome.taken && !isBestLane(it) }
        assertTrue(wrongWins.isNotEmpty())
        for (record in records.filter { it.state.posted == null }) {
            val best = (0 until LANES).maxOf {
                resolve(
                    record.state,
                    record.scene,
                    Call(it, record.outcome.call!!.play)
                ).points
            }
            assertEquals(record.outcome.points == best, isBestLane(record))
            assertTrue(best > 0)
            if (!isBestLane(record)) assertTrue("$best" in judgement(record))
        }
    }

    @Test
    fun everyMomentHappensAndMatchesItsResult() {
        val seen = records.groupBy(::momentOf)
        assertEquals(Moment.entries.toSet() - Moment.NO_CALL, seen.keys)
        val lost = setOf(Moment.AMBUSHED, Moment.DEAD_EVEN, Moment.OUTNUMBERED)
        for ((moment, group) in seen) assertTrue(group.all { it.outcome.taken == moment !in lost }, "$moment")
        assertTrue(seen.getValue(Moment.BY_ONE).all { it.outcome.margin == 1 })
        assertTrue(seen.getValue(Moment.SWEEP).all { it.outcome.margin >= SWEEP_MARGIN })
        assertTrue(seen.getValue(Moment.STEAL).all { it.outcome.call!!.play in setOf(Play.SPRINT, Play.FEINT) })
    }
}
