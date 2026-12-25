package sixcalls

/** What a call looked like from the outside. Each one is staged and announced differently. */
enum class Moment { NO_CALL, AMBUSHED, DEAD_EVEN, OUTNUMBERED, STEAL, JUST_IN_TIME, BY_ONE, SWEEP, TAKEN }

/** Beating them by this many players or more is a sweep. */
const val SWEEP_MARGIN = 4

fun momentOf(record: RoundRecord): Moment {
    val outcome = record.outcome
    val view = outcome.view ?: return Moment.NO_CALL
    if (!outcome.taken) return when {
        view.backupInTime && view.guards < SQUAD -> Moment.AMBUSHED
        outcome.margin == 0 -> Moment.DEAD_EVEN
        else -> Moment.OUTNUMBERED
    }
    val withoutPlay = resolve(record.state, record.scene, Call(outcome.call!!.lane))
    return when {
        !withoutPlay.taken -> Moment.STEAL
        backupJustMissed(view) -> Moment.JUST_IN_TIME
        outcome.margin == 1 -> Moment.BY_ONE
        outcome.margin >= SWEEP_MARGIN -> Moment.SWEEP
        else -> Moment.TAKEN
    }
}

/** Their backup would have changed the result and was one second away. */
fun backupJustMissed(view: LaneView) =
    view.backup > 0 && view.backupTime - view.travel == 1 && view.guards + view.backup >= SQUAD

fun headline(record: RoundRecord): String = when (momentOf(record)) {
    Moment.NO_CALL -> "No call!"
    Moment.AMBUSHED -> "Ambushed!"
    Moment.DEAD_EVEN -> "Dead even. Red holds."
    Moment.OUTNUMBERED -> "Outnumbered!"
    Moment.STEAL -> "${record.outcome.call!!.play!!.title} steal!"
    Moment.JUST_IN_TIME -> "Just in time!"
    Moment.BY_ONE -> "By one player!"
    Moment.SWEEP -> "Clean sweep!"
    Moment.TAKEN -> "Lane taken!"
}

/** The reason, built only from numbers that were on the board. */
fun explain(outcome: Outcome): String {
    val view = outcome.view ?: return "The clock ran out."
    val them = view.defenders
    val lead = view.travel - view.backupTime
    return when {
        outcome.taken && view.backup == 0 -> "$SQUAD beats $them."
        outcome.taken && view.backupInTime -> "$SQUAD beats $them, even with their backup there."
        outcome.taken -> "$SQUAD beats $them. Their backup was ${-lead}s too late."
        view.backupInTime && view.guards < SQUAD && lead == 0 -> "Backup arrived when you did: $SQUAD against $them."
        view.backupInTime && view.guards < SQUAD -> "Backup got there ${lead}s before you: $SQUAD against $them."
        outcome.margin == 0 -> "$SQUAD against $them. You need more, not equal."
        else -> "$SQUAD against $them. Too many guards."
    }
}

/** What every lane would have paid on this call, with the same play. */
fun lanePayoffs(record: RoundRecord): List<Int> =
    (0 until LANES).map { resolve(record.state, record.scene, Call(it, record.outcome.call?.play)).points }

/** Winning the fight is not the same as choosing the best lane. Judged on this call alone, since later calls are unknown. */
fun isBestLane(record: RoundRecord): Boolean = record.outcome.points == lanePayoffs(record).max()

fun judgement(record: RoundRecord): String {
    val payoffs = lanePayoffs(record)
    val best = payoffs.indices.maxBy { payoffs[it] }
    return when {
        isBestLane(record) && wasUnneeded(record) -> "Best lane. It did not need ${record.outcome.call!!.play!!.title}."
        isBestLane(record) -> "Best lane: nothing else paid more."
        record.outcome.taken -> "Wrong lane: lane ${best + 1} paid ${payoffs[best]}."
        else -> "Lane ${best + 1} was open for ${payoffs[best]}."
    }
}

/** A play was spent on a lane that paid the same without it. */
fun wasUnneeded(record: RoundRecord): Boolean {
    val call = record.outcome.call ?: return false
    return call.play != null && record.outcome.taken &&
            resolve(record.state, record.scene, call.copy(play = null)).points == record.outcome.points
}
