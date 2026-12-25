package sixcalls

import kotlin.test.*

/** The seventh tap: guess the lane an earlier player really called, from the board and from their other calls. */
class ReadTest {
    private val played by lazy { (1..200).flatMap { seed -> LEANS.map { scripted(seed, it) } } }
    private val studies by lazy { played.mapNotNull { game -> study(game, "ACE")?.let { game to it } } }

    @Test
    fun mostMatchesContainACallWorthAskingAbout() {
        assertTrue(studies.size * 100 >= played.size * 80, "${studies.size} of ${played.size}")
    }

    /** The hidden call really happened: same numbers, same play, same ending, only the lanes in a new order. */
    @Test
    fun theHiddenCallIsOneTheyReallyMade() {
        for ((game, study) in studies) {
            val real = game.records.filter { record ->
                record.state.round == study.record.state.round && record.outcome.points == study.record.outcome.points
            }.single()
            assertEquals(real.scene.lanes.toSet(), study.record.scene.lanes.toSet())
            assertEquals(real.scene.lanes[real.outcome.call!!.lane], study.record.scene.lanes[study.call.lane])
            assertEquals(real.outcome.call.play, study.call.play)
            assertEquals(real.outcome.view, study.record.outcome.view)
        }
    }

    @Test
    fun theEvidenceCountsOnlyTheirOtherCalls() {
        for ((game, study) in studies) for (clue in study.clues) {
            val others = game.records.filter { it.state.round != study.record.state.round }
            assertEquals(others.size, clue.of)
            assertEquals(others.count { clue.pull.lane(it) == it.outcome.call!!.lane }, clue.times)
            assertEquals(clue.pull.lane(study.record), clue.lane)
        }
    }

    @Test
    fun thePullsDisagreeAndTheRivalFollowedOneOfThem() {
        for ((_, study) in studies) {
            val lanes = study.clues.map { it.lane }.toSet()
            assertTrue(lanes.size > 1 && study.call.lane in lanes)
        }
    }

    @Test
    fun guardsInTheRightLaneAlwaysStopThemAndElsewhereChangeNothing() {
        for ((_, study) in studies) for (lane in 0 until LANES) {
            val guarded = study.guarded(lane)
            if (lane == study.call.lane) {
                assertFalse(guarded.outcome.taken)
                assertEquals("You read ACE!", study.headline(lane))
            } else {
                assertEquals(study.record.outcome, guarded.outcome)
                assertEquals("ACE went to lane ${study.call.lane + 1}!", study.headline(lane))
            }
        }
    }

    /** The board alone must not give the answer away, and the evidence must be worth reading. */
    @Test
    fun knowingThePersonBeatsSolvingTheBoard() {
        fun right(choose: (Study) -> Int) = studies.count { (_, it) -> choose(it) == it.call.lane } * 100 / studies.size
        val person = right { study -> study.clues.maxBy { it.times }.lane }
        for (pull in Pull.entries) {
            val board = right { it.clues[pull.ordinal].lane }
            assertTrue(person >= board + 10, "person $person%, always ${pull.title} $board%")
        }
        assertTrue(person <= 90, "the evidence is a lean, not an answer: $person%")
    }

    /** The likely lane and the valuable lane are often different, so the tap is a bet and not a lookup. */
    @Test
    fun likelyAndValuableOftenPullApart() {
        val apart = studies.count { (_, study) ->
            val likely = study.clues.maxBy { it.times }
            study.clues.any { it.bonus > likely.bonus }
        }
        assertTrue(apart * 100 / studies.size in 30..80, "$apart of ${studies.size}")
        for ((_, study) in studies) for (clue in study.clues) {
            assertEquals(if (clue.lane == study.call.lane) clue.bonus else 0, study.bonus(clue.lane))
            assertTrue(clue.bonus in READ_BASE..READ_BEST)
        }
    }

    @Test
    fun theReasonNamesAPullThatPointsAtTheirLane() {
        for ((_, study) in studies) {
            val clue = study.clues.filter { it.lane == study.call.lane }.maxBy { it.times }
            assertTrue(clue.pull.title in study.reason())
            assertEquals(clue.times > 0, "${clue.times} of ${clue.of}" in study.reason())
        }
    }

    @Test
    fun aMatchWithoutCallsHasNothingToRead() {
        val session = Session(matches.first())
        while (!session.state.finished) session.submit(null, 0)
        assertNull(study(session, "ACE"))
        assertEquals("", habitsSoFar(session.records))
    }

    @Test
    fun theHouseIsAlwaysReadable() {
        for (seed in 1..60) assertNotNull(study(house(seed), HOUSE))
    }

    @Test
    fun theCrowdSeesTheSameQuestion() {
        for ((game, study) in studies.take(60)) for (posted in listOf(null, 0, 1, 2)) {
            val calls = game.records.map { LoggedCall(it.outcome.call, it.usedMs) }
            val feed = Feed("a1", Phase.TRAP, 10, game.match.seed, null, calls, "ACE", posted, 20)
            val received = Feed.decode(feed.encode())
            assertEquals(feed, received)
            assertEquals(study, study(received!!.replay(), received.rival!!))
        }
    }
}
