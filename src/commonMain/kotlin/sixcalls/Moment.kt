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

/** The lane was lost only because of the guards the previous player posted there. */
fun stoppedByTrap(record: RoundRecord): Boolean {
    val call = record.outcome.call ?: return false
    if (!record.state.isDuel || record.outcome.taken || call.lane != record.state.alert) return false
    return resolve(record.state.copy(alert = null), record.scene, call).taken
}

/** Points lost by going around the posted guards: the best lane left paid less than the lane they shut. */
fun detourCost(record: RoundRecord): Int {
    val call = record.outcome.call ?: return 0
    val guarded = record.state.alert ?: return 0
    if (!record.state.isDuel || call.lane == guarded || !record.outcome.taken || !isBestLane(record)) return 0
    val there = Call(guarded, call.play)
    if (resolve(record.state, record.scene, there).taken) return 0
    return maxOf(0, resolve(record.state.copy(alert = null), record.scene, there).points - record.outcome.points)
}

/** The previous player earns a stop when their guards cost points, whether you ran into them or had to go around. */
fun guardsPaidOff(record: RoundRecord) = stoppedByTrap(record) || detourCost(record) > 0

/** You ran straight into the guards the previous player posted, and won. */
fun beatTheTrap(record: RoundRecord) =
    record.state.isDuel && record.outcome.taken && record.outcome.call!!.lane == record.state.alert

fun headline(record: RoundRecord): String = when {
    stoppedByTrap(record) -> "${record.state.trap!!.ownerTitle}'s guards held!"
    beatTheTrap(record) -> "Beat ${record.state.trap!!.owner}'s guards!"
    else -> title(record)
}

private fun title(record: RoundRecord): String = when (momentOf(record)) {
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
fun explain(record: RoundRecord): String {
    val detour = detourCost(record)
    return when {
        stoppedByTrap(record) -> "$SQUAD against ${record.outcome.view!!.defenders}. Without those $TRAP_GUARDS guards it was yours."
        detour > 0 -> "But ${record.state.trap!!.owner}'s guards cost you $detour in lane ${record.state.alert!! + 1}."
        else -> explain(record.outcome)
    }
}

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
        detourCost(record) > 0 -> "Best lane left: ${record.state.trap!!.owner} had closed lane ${record.state.alert!! + 1}."
        isBestLane(record) -> "Best lane: nothing else paid more."
        record.outcome.taken -> "Wrong lane: lane ${best + 1} paid ${payoffs[best]}."
        else -> "Lane ${best + 1} was open for ${payoffs[best]}."
    }
}

/** What the seventh tap did to the next player. */
fun trapVerdict(scene: Scene, lane: Int?): String {
    if (lane == null) return "No guards posted. The next player is lucky."
    val cost = trapCost(scene, lane)
    val best = bestLane(MatchState(round = ROUNDS - 1), scene)
    return if (cost > 0) "Good read. That takes $cost points off the table." else "They will walk past it: lane ${best + 1} still pays ${scene.lanes[best].value}."
}

/** A play was spent on a lane that paid the same without it. */
fun wasUnneeded(record: RoundRecord): Boolean {
    val call = record.outcome.call ?: return false
    return call.play != null && record.outcome.taken && resolve(
        record.state,
        record.scene,
        call.copy(play = null)
    ).points == record.outcome.points
}
