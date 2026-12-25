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
                val options = legalCalls(session.state) + null
                session.submit(options[dice.next(0, options.lastIndex)], dice.next(0, 8000))
            }
        }
    }

    @Test
    fun brokenLinesAreIgnored() {
        val broken = listOf(
            "",
            "six1",
            "six3|a|DECIDE|0|1|-||-",
            "Playing now",
            "six4|a|NOPE|0|1|-||-|-|0",
            "six4|a|DECIDE|-5|1|-||-|-|0",
            "six4|a|DECIDE|x|1|-||-|-|0",
            "six4|a|DECIDE|0|1|9||-|-|0",
            "six4|a|DECIDE|0|1|-|7-:10|-|-|0",
            "six4|a|DECIDE|0|1|-|0-|-|-|0",
            "six4|a|DECIDE|0|1|-|x:1,x:1,x:1,x:1,x:1,x:1,x:1|-|-|0",
            "six4|a|TRAP|0|1|-||ACES|-|0",
            "six4|a|TRAP|0|1|-||<b>|-|0",
            "six4|a|TRAP|0|1|-||ACE|3|0",
            "six4|a|TRAP|0|1|-||ACE|-|51",
            "six4|a|DECIDE|0|1|-||-|-",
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
                val options = legalCalls(session.state)
                session.submit(options[dice.next(0, options.lastIndex)], 4000)
                place = placeStillPossible(session, listOf(980, 700, 400, 100))
            }
            assertEquals(listOf(980, 700, 400, 100).count { it >= session.report(READ_BASE).rating } + 1, place)
        }
        assertEquals(1, placeStillPossible(Session(matches.first()), listOf(900)))
    }
}
