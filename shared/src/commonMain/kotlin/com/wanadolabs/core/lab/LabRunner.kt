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

    var stepIndex = 0
        private set

    var roundIndex = 0
        private set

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
    var predictionAnswered = false
        private set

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

    private val startingParts = StartingParts(lab, field, scene)
    private val eventsAll = LinkedHashSet<String>()
    private val stepState = LinkedHashMap<Int, Double>()
    private val goalState = LinkedHashMap<Int, Double>()
    private val probes = ProbeTaps()
    /**
     * The option chosen for each answered prediction, by step index, so the question can be
     * reviewed later.
     */
    private val predictChoices = LinkedHashMap<Int, Int>()
    private var started = false

    val currentStep: StepSpec?
        get() = lab.steps.getOrNull(stepIndex)

    val stepsDone: Boolean
        get() = stepIndex >= lab.steps.size

    /** What the learner is asked to do now. */
    val guidance: CoachMessage
        get() {
            val step =
                currentStep
                    ?: return when {
                        completed -> CoachMessage.Text("")
                        // Every step done but the goal not met yet (a part one hole off, so the LED
                        // stays dark): never go quiet, or the learner has no idea what is missing.
                        lab.goalSay.isBlank() -> CoachMessage.GoalNotMet(lab.goalLabel)
                        else -> CoachMessage.Text(lab.goalSay)
                    }
            return CoachMessage.Text(
                if (step.kind == StepKind.PICK) step.rounds.getOrNull(roundIndex)?.say ?: step.say
                else step.say
            )
        }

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
        stepState.clear()
        goalState.clear()
        probes.clear()
        predictChoices.clear()
        pendingEvents.clear()
        stepIndex = 0
        roundIndex = 0
        completed = false
        score.reset()
        predictionAnswered = false
        coach.reset()
        started = false
    }

    // ---- Learner actions -------------------------------------------------------------------

    /**
     * Where a one-piece part's connectors would land at [anchor], or null if it does not fit there.
     */
    fun fit(partId: String, anchor: String): Map<String, String>? = field.fit(scene, partId, anchor)

    /** Places a part that moves as one piece. Returns false if it does not fit there. */
    fun place(partId: String, anchor: String): Boolean =
        checked(partId, BenchChange.Place) { field.place(scene, partId, anchor) }

    /**
     * Puts a part down on the bench, out of any socket, with each connector at the given spot
     * (millimetres). Connectors not listed stay where they are. Returns false for a part that
     * cannot be moved.
     */
    fun rest(partId: String, at: Map<String, PointMm>): Boolean =
        checked(partId, BenchChange.Rest(at.keys)) { scene.rest(partId, at) }

    /** Whether one free connector (a wire end, a probe) may go into [socket]. */
    fun canSetPin(partId: String, pin: String, socket: String): Boolean =
        field.canSetPin(scene, partId, pin, socket)

    /** Moves one free connector. Pass null to lift it. */
    fun setPin(partId: String, pin: String, socket: String?): Boolean =
        checked(partId, BenchChange.Pin(pin, socket)) {
            field.setPin(scene, partId, pin, socket)
        }

    /** Puts a part back in the parts tray, out of every socket. */
    fun toTray(partId: String): Boolean =
        checked(partId, BenchChange.Store) { scene.toTray(partId) }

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
        val step = currentStep ?: return false
        if (step.kind != StepKind.PREDICT || predictionAnswered || option !in step.options.indices)
            return false
        val right = option == step.answer
        predictChoices[stepIndex] = option
        if (right) coach.say(CoachMessage.Right(step.why), FeedbackKind.GOOD)
        else {
            score.wrongPrediction()
            coach.say(CoachMessage.NotQuite(step.why), FeedbackKind.BAD)
        }
        predictionAnswered = deferPredictionAdvance
        if (!deferPredictionAdvance) advance()
        update(Duration.ZERO)
        return right
    }

    /** Continues past a say step, or past an answered prediction when the UI waits for that. */
    fun next(): Boolean {
        val kind = currentStep?.kind
        if (kind != StepKind.SAY && kind != StepKind.PREDICT) return false
        if (kind == StepKind.PREDICT && (!deferPredictionAdvance || !predictionAnswered))
            return false
        advance()
        update(Duration.ZERO)
        return true
    }

    /**
     * Taps a candidate in a pick step. [target] is a part id or a card item such as "symbol:led".
     */
    fun pick(target: String): Boolean {
        val step = currentStep ?: return false
        if (step.kind != StepKind.PICK) return false
        val round = step.rounds.getOrNull(roundIndex) ?: return false
        if (target in round.correct) {
            roundIndex++
            coach.say(
                CoachMessage.RightPick(scene.part(target)?.let(field::label)),
                FeedbackKind.GOOD,
            )
            if (roundIndex >= step.rounds.size) advance()
            update(Duration.ZERO)
            return true
        }
        score.mistake()
        val picked = scene.part(target)?.let { field.label(it) } ?: target.substringAfter(':')
        coach.say(
            if (round.wrong.isEmpty()) CoachMessage.WrongPick(picked)
            else CoachMessage.Text(round.wrong.replace(PICKED, picked)),
            FeedbackKind.BAD,
        )
        return false
    }

    /**
     * Taps a socket in a probe step. Returns whether it is live, or null if the tap did not count.
     */
    fun tapSocket(socket: String): Boolean? {
        val step = currentStep ?: return null
        if (step.kind != StepKind.PROBE || !field.socketExists(scene.workspace, socket)) return null
        if (step.filter.isNotEmpty() && !socket.endsWith(":" + step.filter)) {
            coach.say(CoachMessage.StayInColumn(step.filter), FeedbackKind.INFO)
            return null
        }
        val live = field.isLive(scene, socket)
        probes.record(socket, live)
        update(Duration.ZERO)
        return live
    }

    /**
     * Returns a hint for this exact task, never a spoiler for a later task; with none written, the
     * task itself.
     */
    fun takeHint(): CoachMessage {
        val hints = hintsForCurrentStep()
        val usedHere = score.takeHint(stepIndex)
        return (hints.getOrNull(usedHere) ?: hints.lastOrNull())?.let(CoachMessage::Text)
            ?: guidance
    }

    fun hintsForCurrentStep(): List<String> =
        currentStep?.hints?.takeIf { it.isNotEmpty() } ?: lab.hints

    fun hintsUsedForCurrentStep(): Int =
        score.hintsAt(stepIndex).coerceAtMost(hintsForCurrentStep().size)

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
    fun predictionChoice(step: Int): Int? = predictChoices[step]

    /** The repairs on offer: each for a part still damaged by the event it follows. */
    fun recoverOptions(): List<Recover> =
        lab.recover.filter { it.after in eventsAll && isDamaged(it.replace) }

    /** Restores the damaged part as it began the lab, and forgets the event that broke it. */
    fun recover(option: Recover): Boolean {
        return checked(option.replace, BenchChange.Repair) {
            if (!startingParts.restore(option.replace)) false
            else {
                eventsAll.remove(option.after)
                true
            }
        }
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
        if (!safetyGate.allows(partId, change)) return false
        return changed(apply())
    }

    /** After an accepted move, clear any previous safety warning and solve the scene. */
    private fun changed(done: Boolean): Boolean {
        if (done) {
            safetyGate.accepted()
            update(Duration.ZERO)
        }
        return done
    }

    /** Whether part [id] is on the bench and broken, as the field judges it. */
    private fun isDamaged(id: String): Boolean = scene.part(id)?.let(field::isDamaged) == true

    private fun advance() {
        stepIndex++
        roundIndex = 0
        predictionAnswered = false
        stepState.clear()
    }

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
            coach.reactTo(
                EVENT_PREFIX + event,
                event.substringBeforeLast('.'),
                FeedbackKind.BAD,
                facts,
            )
        }
    }

    /** Refreshes, then moves past every step that is now done, and checks the goal. */
    private fun update(elapsed: Duration) {
        refresh(elapsed)
        if (started) score.mistake(coach.reactToChanges(facts))
        fun context(state: MutableMap<Int, Double>) =
            ConditionContext(facts, scene, field, eventsAll, state, elapsed)
        var guard = 0
        while (guard++ < MAX_STEPS_PER_UPDATE) {
            val step = currentStep ?: break
            val done =
                when (step.kind) {
                    StepKind.DO -> step.done?.eval(context(stepState)) ?: false
                    StepKind.PROBE -> probes.satisfy(step)
                    else -> false
                }
            if (!done) break
            advance()
        }
        if (!completed && stepsDone && (lab.goal?.eval(context(goalState)) ?: true)) {
            completed = true
            pendingEvents.add(LAB_COMPLETED)
        } else if (!completed && !stepsDone) {
            // Keep sequence and hold goals tracking while steps are still running.
            lab.goal?.let { goal ->
                if (goal is Condition.Seq || goal is Condition.Hold) goal.eval(context(goalState))
            }
        }
    }

    companion object {
        /** The event raised once, when the goal is met after the last step. */
        const val LAB_COMPLETED = "lab.completed"
        /** The most stars a run can earn; see [stars]. */
        const val MAX_STARS = 3
        /** Where a lab's words for a wrong pick name the part that was picked. */
        private const val PICKED = "{picked}"
        /** A safety cap on how many steps one update may finish. */
        private const val MAX_STEPS_PER_UPDATE = 8
    }
}
