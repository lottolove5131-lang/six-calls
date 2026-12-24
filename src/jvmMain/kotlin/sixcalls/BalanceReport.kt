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
        val shares = generated.map { playOut(it.scenes, choose = habit.choose) * 100.0 / it.perfect }
        println("  %-28s %5.1f%%  (highest %.0f%%)".format(habit.label, shares.average(), shares.max()))
    }
    val dice = Dice(7)
    val random = generated.map { match ->
        playOut(match.scenes) { state, scene ->
            legalCalls(state, scene).let {
                it[dice.next(
                    0,
                    it.lastIndex
                )]
            }
        } * 100.0 / match.perfect
    }
    println("  %-28s %5.1f%%".format("Random taps", random.average()))
    println("How often each way of reading the board finds the best lane, call by call:")
    printByCall("Emptiest lane right now", generated, ::emptiestLane)
    printByCall("Fears every backup", generated, ::fearfulLane)
    println("The seventh tap, 2 guards against the next player's last call. How often each habit finds the most damaging lane:")
    printTraps("The 300 lane", generated) { scene -> (0 until LANES).maxBy { scene.lanes[it].value } }
    printTraps("The emptiest lane", generated) { scene -> emptiestLane(MatchState(round = ROUNDS - 1), scene) }
    printTraps("Best lane, their play ignored", generated) { scene -> bestLane(MatchState(round = ROUNDS - 1), scene) }
    printTraps("Best lane with their play", generated, ::wantedLane)
    printTraps("Any lane at random", generated) { dice.next(0, LANES - 1) }
    println("What well-placed guards do, by how the next player makes the last call:")
    printStops("Finds the best lane left", generated) { state, scene ->
        legalCalls(state, scene).maxBy { resolve(state, scene, it).points }
    }
    printStops("Always the 300 lane", generated) { _, scene ->
        Call((0 until LANES).maxBy { scene.lanes[it].value }, scene.lastPlay)
    }
    printStops("Taps at random", generated) { _, scene -> Call(dice.next(0, LANES - 1), scene.lastPlay) }
    val costs =
        generated.groupingBy { match -> (0 until LANES).maxOf { trapCost(match.scenes.last(), it) } }.eachCount()
            .toSortedMap()
    println("  Points the best placement takes away: " + costs.entries.joinToString { (cost, count) -> "$cost in ${count * 100 / matches}%" })
    val guards = generated.groupingBy { match ->
        match.scenes.last().let { it.lanes[wantedLane(it)].guards }
    }.eachCount().toSortedMap()
    println("  Guards already in the wanted lane: " + guards.entries.joinToString { (size, count) -> "$size in ${count * 100 / matches}%" })
}

private fun printTraps(label: String, generated: List<Match>, choose: (Scene) -> Int) {
    val right = generated.count { match ->
        val scene = match.scenes.last()
        trapCost(scene, choose(scene)) == (0 until LANES).maxOf { trapCost(scene, it) }
    }
    println("  %-28s %5.1f%%".format(label, right * 100.0 / generated.size))
}

private fun printStops(label: String, generated: List<Match>, choose: (MatchState, Scene) -> Call) {
    val records = generated.map { match ->
        val scene = match.scenes.last()
        val lane = wantedLane(scene)
        val state = MatchState(round = ROUNDS - 1, alert = lane, trap = Trap(lane))
        RoundRecord(state, scene, resolve(state, scene, choose(state, scene)), 0)
    }
    val met = records.count(::stoppedByTrap) * 100.0 / records.size
    val around = records.count { detourCost(it) > 0 } * 100.0 / records.size
    println(
        "  %-28s stop %5.1f%%, detour %5.1f%%".format(
            label,
            met,
            around
        )
    )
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
