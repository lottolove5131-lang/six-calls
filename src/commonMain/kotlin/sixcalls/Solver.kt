package sixcalls

/** Exact best play for one match, by dynamic programming over every reachable state. */
class Solver(private val scenes: List<Scene>, private val trap: Trap? = null) {
    private data class Key(val round: Int, val alert: Int?, val plays: Set<Play>, val trap: Trap?)

    private val memo = HashMap<Key, Int>()

    /** The most points still available from [state] to the end of the match. */
    fun remaining(state: MatchState): Int {
        if (state.finished) return 0
        return memo.getOrPut(Key(state.round, state.alert, state.plays, state.trap)) {
            legalCalls(state, scenes[state.round]).maxOf { worth(state, it) }
        }
    }

    /** Points from [call] now plus perfect play afterwards. */
    fun worth(state: MatchState, call: Call?): Int {
        val outcome = resolve(state, scenes[state.round], call)
        return outcome.points + remaining(advance(state, outcome))
    }

    /** The strongest call. Among equals, keep plays in hand. */
    fun best(state: MatchState): Call =
        legalCalls(state, scenes[state.round]).sortedBy { if (it.play == null) 0 else 1 }.maxBy { worth(state, it) }

    val perfect: Int get() = remaining(MatchState(trap = trap))
}
