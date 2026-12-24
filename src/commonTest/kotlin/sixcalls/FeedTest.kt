package sixcalls

import kotlin.test.*

class FeedTest {
    @Test
    fun theCrowdRebuildsTheSameMatchFromOneLine() {
        for (match in matches.take(40)) {
            val dice = Dice(match.seed)
            val session = Session(match)
            while (true) {
                val feed = Feed(
                    "a1",
                    Phase.DECIDE,
                    1234,
                    match.seed,
                    Play.FEINT,
                    session.records.map { LoggedCall(it.outcome.call, it.usedMs) })
                val received = Feed.decode(feed.encode())
                assertEquals(feed, received)
                val copy = received!!.replay()
                assertEquals(session.state, copy.state)
                assertEquals(session.records, copy.records)
                if (session.state.finished) break
                val options = legalCalls(session.state, session.scene) + null
                session.submit(options[dice.next(0, options.lastIndex)], dice.next(0, 8000))
            }
        }
    }

    @Test
    fun brokenLinesAreIgnored() {
        val broken = listOf(
            "",
            "six1",
            "six2|a|DECIDE|0|1|-||-",
            "Playing now",
            "six0|a|DECIDE|0|1|-|",
            "six3|a|NOPE|0|1|-||-",
            "six3|a|DECIDE|-5|1|-||-",
            "six3|a|DECIDE|x|1|-||-",
            "six3|a|DECIDE|0|1|9||-",
            "six3|a|DECIDE|0|1|-|7-:10|-",
            "six3|a|DECIDE|0|1|-|0-|-",
            "six3|a|DECIDE|0|1|-|x:1,x:1,x:1,x:1,x:1,x:1,x:1|-",
            "six3|a|DECIDE|0|1|-||",
            "six3|a|DECIDE|0|1|-||3ACE",
            "six3|a|DECIDE|0|1|-||1<b>",
            "six3|a|DECIDE|0|1|-||1ACES",
        )
        for (line in broken) assertNull(Feed.decode(line), line)
    }

    @Test
    fun stakesOnlyPromiseWhatCanHappen() {
        for (match in matches.take(40)) {
            val dice = Dice(match.seed)
            val session = Session(match)
            var place = placeStillPossible(session, listOf(980, 700, 400, 100))
            while (!session.state.finished) {
                val options = legalCalls(session.state, session.scene)
                session.submit(options[dice.next(0, options.lastIndex)], 4000)
                place = placeStillPossible(session, listOf(980, 700, 400, 100))
            }
            assertEquals(listOf(980, 700, 400, 100).count { it >= session.report().rating } + 1, place)
        }
        assertEquals(1, placeStillPossible(Session(matches.first()), listOf(900)))
    }
}
