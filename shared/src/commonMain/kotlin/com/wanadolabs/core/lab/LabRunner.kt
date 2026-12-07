package com.wanadolabs.core.lab

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.BenchChange
import com.wanadolabs.core.field.BenchPower
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PowerCommand
import com.wanadolabs.core.field.SafetyProblem
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.Scene
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Runs one lab: owns the scene, applies the learner's actions, asks the field's simulator what
 * happened, and decides when steps and the goal are done. What Puff-Puff says is chosen by
 * [LabCoach], the parts the lab begins with are laid out by [StartingParts], and what the run costs
 * is kept by [LabScore]. No UI and no field-specific code.
 */
class LabRunner(
    val lab: LabSpec,
    val field: Field,
    defaultReactions: Map<String, String> = emptyMap(),
    /**
     * The bench UI pauses after a quiz answer; the validator keeps its efficient immediate advance.
     */
    private val deferPredictionAdvance: Boolean = false,
) {

    val scene = Scene(lab.workspace)

    var facts: Map<String, Any> = emptyMap()
        private set

    private val safetyGate = SafetyGate(field, scene)

    /** The actual supply state, refreshed with the simulation. */
    val benchPower: BenchPower?
        get() = safetyGate.power

    /** The reason a prohibited action was refused. */
    val safetyProblem: SafetyProblem?
        get() = safetyGate.problem

    /** Counts refused actions without changing the learner's score. */
    val safetyWarnings: Int
        get() = safetyGate.warnings

    private val progress = StepProgress(lab)

    val stepIndex: Int
        get() = progress.index

    val roundIndex: Int
        get() = progress.round

    var completed = false
        private set

    private val score = LabScore()

    /** Every slip so far; see [LabScore.mistakes]. */
    val mistakes: Int
        get() = score.mistakes

    /** Parts broken so far. */
    val destroyed: Int
        get() = score.destroyed

    /** Hints taken so far, on every step. */
    val hintsUsed: Int
        get() = score.hintsUsed

    /** The stars the run has earned, out of [MAX_STARS]; none until the lab is [completed]. */
    val stars: Int
        get() = score.stars(completed)

    /** A prediction stays visible with its feedback until the learner deliberately continues. */
    val predictionAnswered: Boolean
        get() = progress.predictionAnswered

    /** Events since the screen last looked ("led1.burned", "lab.completed"); it clears them. */
    val pendingEvents = ArrayList<String>()

    private val coach =
        LabCoach(Reactions(listOf(lab.reactions, defaultReactions)), field.statusScale)

    /**
     * What Puff-Puff said last; null before anything. [messageSeq] goes up every time it changes.
     */
    val coachMessage: CoachMessage?
        get() = coach.message

    /** What kind of news [coachMessage] is; null before the first message. */
    val messageKind: FeedbackKind?
        get() = coach.kind

    val messageSeq: Int
        get() = coach.seq

    private val answers = GuideAnswers(progress, coach, score, field, scene)
    private val breaks = BreakNews(coach, field, scene)
    private val startingParts = StartingParts(lab, field, scene)
    private val previousPlacements = PreviousPlacements(scene, field)
    private val eventsAll = LinkedHashSet<String>()
    private val probes = ProbeTaps()
    private var started = false

    val currentStep: StepSpec?
        get() = progress.current

    val stepsDone: Boolean
        get() = progress.done

    /** What the learner is asked to do now. */
    val guidance: CoachMessage
        get() = if (completed) CoachMessage.Text("") else progress.guidance(idle >= STALLED)

    /**
     * Whether Puff-Puff's latest message reports a fault that is still on the bench (a short, a
     * reversed LED, a burned part), so the screen keeps it up until it is fixed.
     */
    val faultStanding: Boolean
        get() = coach.faultStanding(facts)

    /** How long the bench has gone unchanged since the last accepted move. */
    private var idle = Duration.ZERO

    /**
     * How long the learner has done nothing at all on the current step: no move, answer or hint.
     */
    private var quiet = Duration.ZERO

    /** The step Puff-Puff last nudged the learner on, so a step is nudged at most once. */
    private var nudgedStep = -1

    /** The words of [guidance] when the lab wrote them, otherwise empty. */
    val instruction: String
        get() = (guidance as? CoachMessage.Text)?.text.orEmpty()

    /**
     * Sets the lab up from the start, as [version], one of [LabSpec.versions] (random by default).
     */
    fun start(version: Variant = lab.versions.random()) {
        reset()
        startingParts.lay(version)
        safetyGate.reset()
        update(Duration.ZERO)
        coach.watch(facts)
        started = true
    }

    private fun reset() {
        eventsAll.clear()
        breaks.reset()
        progress.reset()
        previousPlacements.clear()
        probes.clear()
        idleWires.clear()
        pendingEvents.clear()
        completed = false
        score.reset()
        coach.reset()
        idle = Duration.ZERO
        quiet = Duration.ZERO
        nudgedStep = -1
        started = false
    }

    // ---- Learner actions -------------------------------------------------------------------

    /**
     * Where a one-piece part's connectors would land at [anchor], or null if it does not fit there.
     */
    fun fit(partId: String, anchor: String): Map<String, String>? = field.fit(scene, partId, anchor)

    /** Places a part that moves as one piece. Returns false if it does not fit there. */
    fun place(partId: String, anchor: String): Boolean =
        moving(partId) {
            val step = currentStep
            val slips = score.mistakes
            val done = checked(partId, BenchChange.Place) { field.place(scene, partId, anchor) }
            if (done && currentStep === step)
                scene
                    .part(partId)
                    ?.let { WrongMoves.placed(step, it, field) }
                    ?.let {
                        sayWrong(it, slips)
                    }
            done
        }

    /**
     * Puts a part down on the bench, out of any socket, with each connector at the given spot
     * (millimetres). Connectors not listed stay where they are. Returns false for a part that
     * cannot be moved.
     */
    fun rest(partId: String, at: Map<String, PointMm>): Boolean =
        moving(partId) {
            offBoard(partId) {
                checked(partId, BenchChange.Rest(at.keys)) { scene.rest(partId, at) }
            }
        }

    /** Whether one free connector (a wire end, a probe) may go into [socket]. */
    fun canSetPin(partId: String, pin: String, socket: String): Boolean =
        field.canSetPin(scene, partId, pin, socket)

    /** Moves one free connector. Pass null to lift it. */
    fun setPin(partId: String, pin: String, socket: String?): Boolean =
        moving(partId) {
            checked(partId, BenchChange.Pin(pin, socket)) {
                field.setPin(scene, partId, pin, socket)
            }
        }

    /**
     * Whether part [partId] may come out of its place now. A refusal shows its safety warning, so a
     * drop that fits nowhere still says why the part may not move while the power is on.
     */
    fun mayRemove(partId: String): Boolean =
        !answerFirst() && safetyGate.allows(partId, BenchChange.Store)

    /** Puts a part back in the parts tray, out of every socket. */
    fun toTray(partId: String): Boolean =
        moving(partId) {
            offBoard(partId) { checked(partId, BenchChange.Store) { scene.toTray(partId) } }
        }

    /**
     * Applies [action] to a part, if it supports it. [value] is a press's depth or a dial's turn.
     */
    fun act(partId: String, action: ActionKind, value: Double = 1.0): Boolean =
        checked(partId, BenchChange.Control(action, value)) {
            scene.part(partId)?.let { field.act(it, action, value) } == true
        }

    /** Operates a separately modelled supply control, using the same safety boundary. */
    fun power(command: PowerCommand): Boolean = changed(safetyGate.command(command))

    /**
     * Submitting a listed prediction shows its explanation; the learner chooses when to continue.
     */
    fun answer(option: Int): Boolean {
        quiet = Duration.ZERO
        val right = answers.answer(option, deferPredictionAdvance) ?: return false
        update(Duration.ZERO)
        return right
    }

    /** Continues past a say step, or past an answered prediction when the UI waits for that. */
    fun next(): Boolean {
        quiet = Duration.ZERO
        if (!answers.next(deferPredictionAdvance)) return false
        update(Duration.ZERO)
        return true
    }

    /**
     * Taps a candidate in a pick step. [target] is a part id or a card item such as "symbol:led".
     */
    fun pick(target: String): Boolean {
        quiet = Duration.ZERO
        val right = answers.pick(target)
        if (right) update(Duration.ZERO)
        return right
    }

    /**
     * Taps a socket in a probe step. Returns whether it is live, or null if the tap did not count.
     */
    fun tapSocket(socket: String): Boolean? {
        quiet = Duration.ZERO
        val live = answers.tapSocket(socket, probes) ?: return null
        update(Duration.ZERO)
        return live
    }

    /**
     * Returns a hint for this exact task, never a spoiler for a later task; with none written, the
     * task itself.
     */
    fun takeHint(): CoachMessage {
        quiet = Duration.ZERO
        score.takeHint(stepIndex)
        val index = progress.takeHint(::followed)
        return hintsForCurrentStep().getOrNull(index)?.let(CoachMessage::Text) ?: guidance
    }

    fun hintsForCurrentStep(): List<String> = progress.hints()

    /** The number of the hint showing (1 for the first); 0 before any. */
    fun hintsUsedForCurrentStep(): Int = progress.hintShown + 1

    /** Whether a later hint is worth showing: its advice is not followed on the bench yet. */
    fun hasAnotherHint(): Boolean = progress.nextHint(::followed) != null

    /** Whether the bench already shows what a hint's [done] condition describes. */
    private fun followed(done: Condition): Boolean =
        done.eval(ConditionContext(facts, scene, field, eventsAll, HashMap(), Duration.ZERO))

    /** Every hole tapped in the lab's probe steps. */
    val testedSockets: Set<String>
        get() = probes.tested

    /** Tested sockets that turned out to be live, so a dead result is never shown as a pass. */
    val liveSockets: Set<String>
        get() = probes.liveSockets

    /**
     * The option the learner chose for the prediction at [step], or null if it has not been
     * answered.
     */
    fun predictionChoice(step: Int): Int? = progress.choice(step)

    /** The repairs on offer: each for a part still damaged by the event it follows. */
    fun recoverOptions(): List<Recover> =
        lab.recover.filter { it.after in eventsAll && isDamaged(it.replace) }

    /** Restores the damaged part as it began the lab, and forgets the event that broke it. */
    fun recover(option: Recover): Boolean {
        val done =
            checked(option.replace, BenchChange.Repair) {
                if (!startingParts.restore(option.replace)) false
                else {
                    eventsAll.remove(option.after)
                    true
                }
            }
        if (done) breaks.repaired(option.after)
        return done
    }

    /**
     * A part, or the plug [pin] of one, let go on [socket] and refused there. On a socket made for
     * another kind ([Field.wrongKind]) that is a wrong move and costs one mistake, but only during
     * work on the bench (a step to do, or the goal once the steps are done): not under a question
     * or an introduction, nor on a safety step, nor while the power makes any move unsafe (that has
     * its own warning). Returns whether it counted.
     */
    fun refused(partId: String, pin: String?, socket: String): Boolean {
        val part = scene.part(partId) ?: return false
        if (!started || completed) return false
        val step = currentStep
        if (step != null && (step.kind != StepKind.DO || step.id.startsWith(SAFETY_STEP)))
            return false
        if (!field.wrongKind(part, pin, socket)) return false
        val change = if (pin == null) BenchChange.Place else BenchChange.Pin(pin, socket)
        if (field.safety?.check(scene, part, change) != null) return false
        score.mistake()
        return true
    }

    /** Advances time by [elapsed]: things heat up and burn, and timed conditions count. */
    fun tick(elapsed: Duration) {
        when {
            !started -> {}
            completed -> refresh(elapsed)
            else -> update(elapsed)
        }
    }

    /** Whether a part began this lab in the parts tray (so it has a drawer to go back to). */
    fun startedInTray(partId: String): Boolean = startingParts.startedInTray(partId)

    // ---- Internals -------------------------------------------------------------------------

    private inline fun checked(
        partId: String,
        change: BenchChange,
        apply: () -> Boolean,
    ): Boolean {
        if (answerFirst()) return false
        if (!safetyGate.allows(partId, change)) return false
        val said = coach.seq
        val slips = score.mistakes
        val done = changed(apply())
        // The bench's own news (a short, a lit LED) comes first; otherwise say what the move left.
        if (done && coach.seq == said) explainMove(partId, slips)
        return done
    }

    /**
     * After an accepted move on [partId] that the bench had nothing to say about: a wire that joins
     * nothing is pointed out, once per wire, and in a fault-finding lab whose steps are done a loop
     * still open is said to be open, and where, once nothing but reading is left. [slips] is the
     * mistake count before the move.
     */
    private fun explainMove(partId: String, slips: Int) {
        val part = scene.part(partId)
        if (part != null && part.id !in idleWires && field.connectsNothing(part)) {
            idleWires += part.id
            sayWrong(CoachMessage.ConnectsNothing, slips)
            return
        }
        // Only once the lab has stopped asking for anything else, so it never talks over a step.
        val waiting = currentStep?.kind.let { it == null || it == StepKind.SAY }
        if (lab.activity != LabActivity.FIX.tag || !waiting || completed) return
        field.openLoop(scene)?.let {
            coach.say(CoachMessage.LoopOpen(it.fromPlus, it.fromMinus), FeedbackKind.INFO)
        }
    }

    /** Wires already said to join nothing, so it is said once for each. */
    private val idleWires = HashSet<String>()

    /**
     * While a question waits for its answer the bench stays as it is, so the build can't give the
     * answer away or run ahead of it; a move then says to answer first. True when it refused.
     */
    private fun answerFirst(): Boolean {
        val asking =
            !completed && currentStep?.kind == StepKind.PREDICT && !progress.predictionAnswered
        if (asking) coach.say(CoachMessage.AnswerFirst, FeedbackKind.INFO)
        return asking
    }

    /** After an accepted move, clear any previous safety warning and solve the scene. */
    private fun changed(done: Boolean): Boolean {
        if (done) {
            idle = Duration.ZERO
            quiet = Duration.ZERO
            safetyGate.accepted()
            update(Duration.ZERO)
        }
        return done
    }

    /**
     * A harmless move can undo an earlier placement without being a mistake. The note is the
     * mildest news, so it never covers a warning the move brought (a short, a wire that joins
     * nothing, a wrong spot, the wrong part out, an open loop) nor a fault still standing.
     */
    private inline fun moving(partId: String, move: () -> Boolean): Boolean {
        val step = currentStep
        val part = scene.part(partId)
        val old = part?.let { previousPlacements.before(it, step) }
        val said = coach.seq
        val done = move()
        if (done && part != null) {
            previousPlacements.forgetIfAsked(part, step)
            val warned =
                coach.seq != said &&
                    (coach.kind == FeedbackKind.BAD || coach.message is CoachMessage.LoopOpen)
            if (
                !completed &&
                    currentStep === step &&
                    old != null &&
                    !warned &&
                    !coach.faultStanding(facts)
            ) {
                previousPlacements.message(part, old)?.let { coach.say(it, FeedbackKind.INFO) }
            }
        }
        return done
    }

    /**
     * Runs [move], which takes part [partId] off the board; when the step wanted another part out,
     * says which.
     */
    private inline fun offBoard(partId: String, move: () -> Boolean): Boolean {
        val step = currentStep
        val part = scene.part(partId)
        val wasIn = part?.pins?.values?.any { it != null } == true
        val slips = score.mistakes
        val done = move()
        // Only a part now wholly off the board was taken out: a battery snap lifted off its battery
        // keeps its leads in the rails, and that is the step before taking a part out, not a
        // mistake.
        val nowOut = scene.part(partId)?.pins?.values?.all { it == null } != false
        if (done && wasIn && nowOut && currentStep === step && part != null)
            WrongMoves.removed(step, part, scene, field)?.let { sayWrong(it, slips) }
        return done
    }

    /**
     * Says what was wrong with a move; like every slip Puff-Puff points out, it is a mistake, but
     * one move costs one mistake: none is added when the bench already counted one for it (a card
     * in the slow slot is both a wrong place and a slow card). [slips] is the count before it.
     */
    private fun sayWrong(message: CoachMessage, slips: Int) {
        coach.say(message, FeedbackKind.BAD)
        if (score.mistakes == slips) score.mistake()
    }

    /** Whether part [id] is on the bench and broken, as the field judges it. */
    private fun isDamaged(id: String): Boolean = scene.part(id)?.let(field::isDamaged) == true

    /** Solves the circuit, lets time act on it, and reacts to anything that broke. */
    private fun refresh(elapsed: Duration) {
        var result = field.simulator.solve(scene)
        val events = field.tick(scene, result, elapsed)
        if (events.isNotEmpty()) result = field.simulator.solve(scene)
        facts =
            field.factsOf(scene, result, probes.liveCount, probes.deadCount) + safetyGate.facts()
        for (event in events) {
            eventsAll.add(event)
            pendingEvents.add(event)
            score.broke()
            breaks.report(event, facts)
        }
    }

    /** Refreshes, then moves past every step that is now done, and checks the goal. */
    /**
     * True while the learner is still turning a dial: the bench is solved as it moves, but no step
     * finishes on a reading passed on the way. The next update after it clears judges the bench.
     */
    var holdSteps = false

    private fun update(elapsed: Duration) {
        refresh(elapsed)
        if (holdSteps) return
        if (stepsDone && !completed) idle += elapsed
        if (started) score.mistake(coach.reactToChanges(facts))
        fun context(state: MutableMap<Int, Double>) =
            ConditionContext(facts, scene, field, eventsAll, state, elapsed)
        val before = stepIndex
        var guard = 0
        while (guard++ < MAX_STEPS_PER_UPDATE) {
            val step = currentStep ?: break
            val done =
                when (step.kind) {
                    StepKind.DO -> step.done?.eval(context(progress.stepState)) ?: false
                    StepKind.PROBE -> probes.satisfy(step)
                    else -> false
                }
            if (!done) break
            previousPlacements.remember(step)
            progress.advance()
        }
        if (stepIndex != before) quiet = Duration.ZERO else nudgeIfQuiet(elapsed)
        if (!completed && stepsDone && (lab.goal?.eval(context(progress.goalState)) ?: true)) {
            completed = true
            pendingEvents.add(LAB_COMPLETED)
        } else if (!completed && !stepsDone) {
            // Keep sequence and hold goals tracking while steps are still running.
            lab.goal?.let { goal ->
                if (goal is Condition.Seq || goal is Condition.Hold)
                    goal.eval(context(progress.goalState))
            }
        }
    }

    /**
     * Once the learner has done nothing on a step for [NUDGE_AFTER], Puff-Puff says once, gently,
     * that help is there; never again on the same step, and never over news of a fault.
     */
    private fun nudgeIfQuiet(elapsed: Duration) {
        val step = currentStep ?: return
        if (!started || completed) return
        quiet += elapsed
        // A hint already showing is help enough.
        if (quiet < NUDGE_AFTER || nudgedStep == stepIndex || progress.hintShown >= 0) return
        if (coach.faultStanding(facts)) return
        nudgedStep = stepIndex
        val nudge =
            when {
                step.kind == StepKind.SAY -> CoachMessage.Nudge(NudgeKind.CONTINUE)
                step.kind == StepKind.PREDICT && predictionAnswered ->
                    CoachMessage.Nudge(NudgeKind.CONTINUE)
                progress.hints().isNotEmpty() -> CoachMessage.Nudge(NudgeKind.HINT)
                else -> CoachMessage.Nudge(NudgeKind.STEP)
            }
        coach.say(nudge, FeedbackKind.INFO)
        // It stays up until the learner does something.
        coach.standUntilFixed { quiet >= NUDGE_AFTER }
    }

    companion object {
        /** The event raised once, when the goal is met after the last step. */
        const val LAB_COMPLETED = "lab.completed"
        /** The most stars a run can earn; see [stars]. */
        const val MAX_STARS = 3
        /** A safety cap on how many steps one update may finish. */
        private const val MAX_STEPS_PER_UPDATE = 8
        /** How the safety curriculum names the steps it adds (isolate, reconnect). */
        private const val SAFETY_STEP = "safety-"
        /**
         * How long the bench may sit with every step done and the goal unmet before the guide asks
         * the learner to check their work.
         */
        private val STALLED = 30.seconds

        /** How long a step may go untouched before Puff-Puff offers help, once. */
        val NUDGE_AFTER = 30.seconds
    }
}
