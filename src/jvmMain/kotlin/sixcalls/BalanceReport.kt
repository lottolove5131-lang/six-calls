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
        playOut(match.scenes) { state, scene ->
            legalCalls(state).let { it[dice.next(0, it.lastIndex)] }
        } * 100.0 / match.perfect
    }
    println("  %-28s %5.1f%%".format("Random taps", random.average()))
    println("How often each way of reading the board finds the best lane, call by call:")
    printByCall("Emptiest lane right now", generated, ::emptiestLane)
    printByCall("Fears every backup", generated, ::fearfulLane)
    printReads(matches)
}

/** The seventh tap against scripted players: does it pay to look at who they are, and not only at the board? */
private fun printReads(matches: Int) {
    val studies = LEANS.map { lean -> (1..matches).map { study(scripted(it, lean), "") } }
    println("Scripted matches that contain a call worth asking about: " + studies.joinToString { "%.0f%%".format(it.count { study -> study != null } * 100.0 / matches) })
    val dice = Dice(11)
    println("The seventh tap. How often each way of choosing finds the lane of a scripted player who leans toward")
    println("  %-34s %9s %9s %9s %9s".format("", *Pull.entries.map { it.short }.toTypedArray(), "all"))
    fun line(label: String, choose: (Study) -> Int) {
        val right = studies.map { found ->
            found.filterNotNull().let { all -> all.count { choose(it) == it.call.lane } * 100.0 / all.size }
        }
        println("  %-34s %8.0f%% %8.0f%% %8.0f%% %8.0f%%".format(label, *right.toTypedArray(), right.average()))
    }
    line("The pull with the longest record") { study -> study.clues.maxBy { it.times }.lane }
    for (pull in Pull.entries) line("Always ${pull.title}") { it.clues[pull.ordinal].lane }
    line("Any lane at random") { dice.next(0, LANES - 1) }
    val all = studies.flatMap { it.filterNotNull() }
    println("Rating points the seventh tap earns on average:")
    fun bonus(label: String, choose: (Study) -> Int) =
        println("  %-34s %5.1f".format(label, all.map { it.bonus(choose(it)) }.average()))
    bonus("The most likely lane") { study -> study.clues.maxBy { it.times }.lane }
    bonus("The most valuable lane") { study -> study.clues.maxBy { it.bonus }.lane }
    bonus("Weighs both") { study -> study.clues.maxBy { it.times * it.times * it.bonus }.lane }
    bonus("Any lane at random") { dice.next(0, LANES - 1) }
    val apart = all.count { study ->
        study.clues.maxBy { it.times }.let { likely -> study.clues.any { it.bonus > likely.bonus } }
    }
    println("  The most likely lane is not the most valuable one in %.0f%%".format(apart * 100.0 / all.size))
    val lanes =
        studies.flatMap { it.filterNotNull() }.groupingBy { study -> study.clues.map { it.lane }.distinct().size }
            .eachCount()
    println("  Lanes in question: $lanes")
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
