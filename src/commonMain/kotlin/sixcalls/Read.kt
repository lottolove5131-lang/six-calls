package sixcalls

/** Name of the scripted player who is read when nobody has played yet. Real players have three letters. */
const val HOUSE = "House"

/** What pulls people to a lane. Several can point at the same lane. */
enum class Pull(val title: String, val short: String) {
    BIGGEST("the 300 lane", "300 lane"),
    EMPTIEST("the emptiest lane", "emptiest"),
    RICHEST("the best open lane", "best open");

    fun lane(record: RoundRecord): Int = when (this) {
        BIGGEST -> (0 until LANES).maxBy { record.scene.lanes[it].value }
        EMPTIEST -> emptiestLane(record.state, record.scene)
        RICHEST -> lanePayoffs(record).let { pays -> pays.indices.maxBy { pays[it] } }
    }

    /** How often these calls went that way. */
    fun times(records: List<RoundRecord>) = records.count { it.outcome.call?.lane == lane(it) }
}

/**
 * One line of evidence: this pull points at [lane] now, and decided [times] of the rival's
 * [of] other calls. Being right about it is worth [bonus].
 */
data class Clue(val pull: Pull, val lane: Int, val times: Int, val of: Int, val bonus: Int)

/**
 * One call of an earlier player, with the lane hidden. [record] is what they really did.
 * The lanes are in a new order, so remembering the number you saw on the crowd's screen does not help.
 */
data class Study(val name: String, val record: RoundRecord, val clues: List<Clue>) {
    val call get() = record.outcome.call!!
    val owner get() = name.ifEmpty { "the last player" }
    val ownerTitle get() = name.ifEmpty { "The last player" }

    /** The same call with the reader's guards on the board. */
    fun guarded(lane: Int): RoundRecord = record.state.copy(posted = lane).let { state ->
        record.copy(state = state, outcome = resolve(state, record.scene, call))
    }

    /** What guards in [lane] add to the rating, now that we know. */
    fun bonus(lane: Int) = if (lane == call.lane) readBonus(record.outcome.points) else 0

    fun view(lane: Int, posted: Int?) = viewLane(record.state.copy(posted = posted), record.scene, lane, call.play)

    fun headline(posted: Int) =
        if (posted == call.lane) "You read $owner!" else "$ownerTitle went to lane ${call.lane + 1}!"

    /** Why they went there, in the words of the evidence. */
    fun reason(): String = clues.filter { it.lane == call.lane }.maxBy { it.times }.let {
        if (it.times == 0) "It was ${it.pull.title}. They had not gone for that before."
        else "It was ${it.pull.title}, as in ${it.times} of ${it.of} other calls."
    }

    fun played() = call.play?.let { "${it.title} is on. " } ?: ""
}

/**
 * Picks the call that makes the best question: the pulls disagree about the lane, the rival followed one of them,
 * and two guards in that lane would have stopped them. Null if the match has no such call.
 */
fun study(session: Session, name: String): Study? {
    val made = session.records.filter { it.outcome.call != null }
    val open = made.filter { record ->
        val lane = record.outcome.call!!.lane
        val lanes = Pull.entries.map { it.lane(record) }
        lanes.distinct().size > 1 && lane in lanes &&
                !resolve(record.state.copy(posted = lane), record.scene, record.outcome.call).taken
    }
    if (open.isEmpty()) return null
    val most = open.maxOf { record -> Pull.entries.map { it.lane(record) }.distinct().size }
    val best = open.filter { record -> Pull.entries.map { it.lane(record) }.distinct().size == most }
    val dice = Dice(session.match.seed)
    val asked = best[dice.next(0, best.lastIndex)]
    val others = made.filter { it !== asked }
    val shown = shuffled(asked, dice.shuffle(List(LANES) { it }))
    val pays = lanePayoffs(shown)
    val clues = Pull.entries.map { pull ->
        pull.lane(shown).let { Clue(pull, it, pull.times(others), others.size, readBonus(pays[it])) }
    }
    return Study(name, shown, clues)
}

private fun shuffled(record: RoundRecord, order: List<Int>): RoundRecord {
    val scene = Scene(order.map { record.scene.lanes[it] })
    val state = record.state.copy(alert = record.state.alert?.let(order::indexOf))
    val call = record.outcome.call!!.let { it.copy(lane = order.indexOf(it.lane)) }
    return RoundRecord(state, scene, resolve(state, scene, call), record.usedMs)
}

/** How strongly each pull works on a scripted player, in percent. */
data class Lean(val biggest: Int, val emptiest: Int, val richest: Int) {
    fun pull(roll: Int) = when {
        roll <= biggest -> Pull.BIGGEST
        roll <= biggest + emptiest -> Pull.EMPTIEST
        else -> Pull.RICHEST
    }
}

val LEANS = listOf(Lean(70, 15, 15), Lean(15, 70, 15), Lean(15, 15, 70))

/** A scripted player with a leaning who does not always follow it. The hidden call is made like all the others. */
fun scripted(seed: Int, lean: Lean): Session {
    val dice = Dice(seed xor 0x5CA1AB1E)
    val session = Session(generateMatch(seed))
    while (!session.state.finished) {
        val spare = session.state.plays.toList()
        val play = if (spare.isNotEmpty() && dice.next(1, 2) == 1) spare[dice.next(0, spare.lastIndex)] else null
        val here = RoundRecord(session.state, session.scene, resolve(session.state, session.scene, Call(0, play)), 0)
        session.submit(Call(lean.pull(dice.next(1, 100)).lane(here), play), 3_000)
    }
    return session
}

fun house(seed: Int): Session =
    generateSequence(seed) { it + 1 }.map { scripted(it, LEANS[it.mod(LEANS.size)]) }.first { study(it, HOUSE) != null }

/** What the crowd can note down about whoever is playing. */
fun habitsSoFar(records: List<RoundRecord>): String {
    val made = records.filter { it.outcome.call != null }
    if (made.size < 2) return ""
    return "Watch their habits: " + Pull.entries.joinToString(", ") { "${it.short} ${it.times(made)} of ${made.size}" }
}
