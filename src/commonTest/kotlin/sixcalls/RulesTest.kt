package sixcalls

import kotlin.test.*

class RulesTest {
    private val scene = Scene(
        listOf(
            Lane(100, guards = 2, backup = 3, backupTime = 5, travel = 3),
            Lane(200, guards = 2, backup = 3, backupTime = 3, travel = 3),
            Lane(300, guards = 5, backup = 0, backupTime = 0, travel = 4),
        ),
    )
    private val start = MatchState()

    @Test
    fun backupThatIsLateDoesNotCount() {
        val outcome = resolve(start, scene, Call(0))
        assertTrue(outcome.taken)
        assertEquals("5 beats 2. Their backup was 2s too late.", explain(outcome))
    }

    @Test
    fun backupThatTiesDoesCount() {
        val outcome = resolve(start, scene, Call(1))
        assertFalse(outcome.taken)
        assertEquals("Backup arrived when you did: 5 against 5.", explain(outcome))
    }

    @Test
    fun aOneSecondLeadIsExplained() {
        val close = Scene(listOf(Lane(300, guards = 2, backup = 3, backupTime = 4, travel = 3)))
        assertEquals("5 beats 2. Their backup was 1s too late.", explain(resolve(start, close, Call(0))))
    }

    @Test
    fun equalNumbersDoNotTakeTheLane() {
        val outcome = resolve(start, scene, Call(2))
        assertFalse(outcome.taken)
        assertEquals("5 against 5. You need more, not equal.", explain(outcome))
    }

    @Test
    fun eachPlayDoesWhatItsLabelSays() {
        assertTrue(resolve(start, scene, Call(1, Play.SPRINT)).taken)
        assertTrue(resolve(start, scene, Call(2, Play.FEINT)).taken)
        assertEquals(200, resolve(start, scene, Call(0, Play.DOUBLE)).points)
        assertEquals(0, resolve(start, scene, Call(2, Play.DOUBLE)).points)
    }

    @Test
    fun aPlayWorksOnlyOnce() {
        val next = advance(start, resolve(start, scene, Call(1, Play.SPRINT)))
        assertFailsWith<IllegalArgumentException> { resolve(next, scene, Call(1, Play.SPRINT)) }
    }

    @Test
    fun theLastCallHasItsOwnPlayAndNoOther() {
        val last = scene.copy(lastPlay = Play.SPRINT)
        val spent = MatchState(round = ROUNDS - 1, plays = emptySet())
        assertTrue(resolve(spent, last, Call(1, Play.SPRINT)).taken)
        assertEquals(LANES * 2, legalCalls(spent, last).size)
        val saved = MatchState(round = ROUNDS - 1)
        assertFailsWith<IllegalArgumentException> { resolve(saved, last, Call(2, Play.FEINT)) }
    }

    @Test
    fun rivalsAddAGuardWhereYouJustWere() {
        val next = advance(start, resolve(start, scene, Call(0)))
        assertEquals(3, viewLane(next, scene, 0, null).guards)
        assertEquals(2, viewLane(next, scene, 1, null).guards)
    }

    @Test
    fun losingACallCostsNothingElse() {
        val afterLoss = advance(start, resolve(start, scene, Call(2)))
        val afterMissedClock = advance(start, resolve(start, scene, null))
        assertEquals(MatchState(round = 1, alert = 2), afterLoss)
        assertEquals(MatchState(round = 1), afterMissedClock)
        assertEquals("The clock ran out.", explain(resolve(start, scene, null)))
    }
}
