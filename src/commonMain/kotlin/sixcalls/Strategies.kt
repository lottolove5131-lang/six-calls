package sixcalls

/** Simple habits a player might fall into. The generator rejects matches that reward them. */
enum class Habit(val label: String, val choose: (MatchState, Scene) -> Call) {
    FEWEST_GUARDS("Fewest guards now", { state, scene ->
        Call((0 until LANES).minBy { viewLane(state, scene, it, null).guards * 1000 - scene.lanes[it].value })
    }),
    BIGGEST_PRIZE("Always the 300 lane", { _, scene ->
        Call((0 until LANES).maxBy { scene.lanes[it].value })
    }),
    SMALLEST_PRIZE("Always the 100 lane", { _, scene ->
        Call((0 until LANES).minBy { scene.lanes[it].value })
    }),
    BEST_WITHOUT_PLAYS("Best lane, plays never used", { state, scene ->
        Call((0 until LANES).maxBy { resolve(state, scene, Call(it)).points })
    }),
}

fun playOut(scenes: List<Scene>, choose: (MatchState, Scene) -> Call?): Int {
    var state = MatchState()
    while (!state.finished) {
        val scene = scenes[state.round]
        state = advance(state, resolve(state, scene, choose(state, scene)))
    }
    return state.points
}
