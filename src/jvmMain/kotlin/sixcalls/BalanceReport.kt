package sixcalls

fun main(args: Array<String>) {
    val matches = args.firstOrNull()?.toInt() ?: 5_000
    val started = System.nanoTime()
    val generated = (1..matches).map { generateMatch(it) }
    val ms = (System.nanoTime() - started) / 1_000_000
    println("$matches matches generated in $ms ms")
    val perfect = generated.map { it.perfect }.sorted()
    println("Perfect score: lowest ${perfect.first()}, middle ${perfect[matches / 2]}, highest ${perfect.last()}")
    println("Average share of a perfect score:")
    for (habit in Habit.entries) {
        val shares = generated.map { playOut(it.scenes, habit.choose) * 100.0 / it.perfect }
        println("  %-28s %5.1f%%  (highest %.0f%%)".format(habit.label, shares.average(), shares.max()))
    }
    val dice = Dice(7)
    val random = generated.map { match ->
        playOut(match.scenes) { state, _ -> legalCalls(state).let { it[dice.next(0, it.lastIndex)] } } * 100.0 / match.perfect
    }
    println("  %-28s %5.1f%%".format("Random taps", random.average()))
    println("How often each way of reading the board finds the best lane, call by call:")
    printByCall("Emptiest lane right now", generated, ::emptiestLane)
    printByCall("Fears every backup", generated, ::fearfulLane)
}

/** Counts every backup as if it always arrived. */
private fun fearfulLane(state: MatchState, scene: Scene): Int = (0 until LANES).maxBy { lane ->
    val view = viewLane(state, scene, lane, null)
    (if (view.guards + view.backup < SQUAD) 1000 else 0) + view.value - (view.guards + view.backup)
}

private fun printByCall(label: String, generated: List<Match>, choose: (MatchState, Scene) -> Int) {
    val right = (0 until ROUNDS).map { round ->
        generated.count { match ->
            val state = MatchState(round = round)
            choose(state, match.scenes[round]) == bestLane(state, match.scenes[round])
        } * 100.0 / generated.size
    }
    println("  %-28s %s".format(label, right.joinToString("  ") { "%3.0f%%".format(it) }))
}
