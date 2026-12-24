package sixcalls

import kotlin.test.*

class CurveTest {
    private fun openingRight(match: Match, round: Int, choose: (MatchState, Scene) -> Int, alert: Int?): Boolean {
        val state = MatchState(round = round, alert = alert)
        val scene = match.scenes[round]
        return resolve(state, scene, Call(choose(state, scene))).points == resolve(
            state,
            scene,
            Call(bestLane(state, scene))
        ).points
    }

    @Test
    fun firstTwoCallsRewardTheObviousLane() {
        for (match in matches) for (round in 0..1) for (alert in possibleAlerts(round)) {
            assertTrue(
                openingRight(match, round, ::emptiestLane, alert),
                "seed ${match.seed} round $round alert $alert"
            )
        }
    }

    private fun simple(match: Match, round: Int) = openingRight(match, round, ::emptiestLane, null)

    /** Mostly a trap, but not always: otherwise the call number alone would tell a returning player what to avoid. */
    @Test
    fun laterCallsAreMostlyTrapsButNotAlways() {
        for (round in 2 until ROUNDS) {
            val share = matches.count { simple(it, round) } * 100 / matches.size
            assertTrue(share in 12..35, "round $round: $share%")
        }
    }

    @Test
    fun trapsGetTighter() {
        for (match in matches) for (round in 2 until ROUNDS) if (!simple(match, round)) {
            val scene = match.scenes[round]
            val lead = scene.lanes[emptiestLane(MatchState(round = round), scene)].let { it.travel - it.backupTime }
            assertTrue(if (round < 4) lead >= 2 else lead in 0..1, "seed ${match.seed} round $round")
        }
    }

    /** Someone who fears every backup, however late, gets the hard late calls wrong. */
    @Test
    fun lateTrapsNeedTheTimesNotJustTheNumbers() {
        for (match in matches) for (round in 4..5) if (!simple(match, round)) {
            val scene = match.scenes[round]
            val state = MatchState(round = round)
            assertTrue(
                backupJustMissed(viewLane(state, scene, bestLane(state, scene), null)),
                "seed ${match.seed} round $round"
            )
        }
    }
}
