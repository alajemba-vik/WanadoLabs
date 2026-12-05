package com.wanadolabs.core.lab

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.json.boolean
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.str
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.serialization.json.JsonElement

/**
 * Runs one lab: owns the scene, applies the learner's actions, asks the field's simulator what
 * happened, and decides when steps and the goal are done. What Puff-Puff says is chosen by
 * [LabCoach]. No UI and no field-specific code.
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
    var result: SimResult = SimResult(emptyMap())
        private set

    var facts: Map<String, Any> = emptyMap()
        private set

    var stepIndex = 0
        private set

    var roundIndex = 0
        private set

    var completed = false
        private set

    var mistakes = 0
        private set

    var destroyed = 0
        private set

    var hintsUsed = 0
        private set

    var predictWrong = 0
        private set

    /** A prediction stays visible with its feedback until the learner deliberately continues. */
    var predictionAnswered = false
        private set

    var variantName = ""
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

    /** The words of [coachMessage] when they come from the lab or the workshop, otherwise empty. */
    @Deprecated("Use coachMessage, which also carries the runner's own lines")
    val message: String
        get() = (coach.message as? CoachMessage.Text)?.text.orEmpty()

    /** What kind of news [coachMessage] is; null before the first message. */
    val messageKind: FeedbackKind?
        get() = coach.kind

    val messageSeq: Int
        get() = coach.seq

    private val initial = LinkedHashMap<String, Part>()
    private val eventsAll = LinkedHashSet<String>()
    private val stepState = LinkedHashMap<Int, Double>()
    private val hintsUsedByStep = LinkedHashMap<Int, Int>()
    private val goalState = LinkedHashMap<Int, Double>()
    private val probeLive = LinkedHashSet<String>()
    private val probeDead = LinkedHashSet<String>()
    /**
     * The option chosen for each answered prediction, by step index, so the question can be
     * reviewed later.
     */
    private val predictChoices = LinkedHashMap<Int, Int>()
    private var started = false
    private var unnamedParts = 0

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
     * One star for finishing, one for breaking nothing, one for needing no hint or second guess:
     * [MAX_STARS] in all.
     */
    val stars: Int
        get() =
            if (!completed) 0
            else
                1 +
                    (if (destroyed == 0) 1 else 0) +
                    (if (hintsUsed == 0 && predictWrong == 0) 1 else 0)

    /** Sets the lab up from the start, as [variant] (-1 for none; random by default). */
    fun start(
        variant: Int = if (lab.variants.isEmpty()) -1 else Random.nextInt(lab.variants.size)
    ) {
        reset()
        lab.preplaced.forEach { addPart(it, inTray = false) }
        lab.tray.forEach { addPart(it, inTray = true) }
        val chosen = lab.variants.getOrNull(variant)
        variantName = chosen?.name ?: ""
        if (chosen != null) {
            scene.parts.removeAll { it.id in chosen.remove }
            chosen.parts.forEach { addPart(it, it["tray"]?.boolean == true) }
        }
        for (part in scene.parts) initial[part.id] = part.copy()
        update(Duration.ZERO)
        coach.watch(facts)
        started = true
    }

    private fun reset() {
        scene.parts.clear()
        initial.clear()
        eventsAll.clear()
        stepState.clear()
        goalState.clear()
        hintsUsedByStep.clear()
        probeLive.clear()
        probeDead.clear()
        predictChoices.clear()
        pendingEvents.clear()
        stepIndex = 0
        roundIndex = 0
        completed = false
        mistakes = 0
        destroyed = 0
        hintsUsed = 0
        predictWrong = 0
        predictionAnswered = false
        coach.reset()
        unnamedParts = 0
        started = false
    }

    /**
     * Adds the part [spec] describes, replacing one with the same id. A part with no id is named
     * after its type and a running number ("resistor3").
     */
    private fun addPart(spec: JsonElement, inTray: Boolean) {
        val type = spec["type"].str()
        if (field.partTypes[type] == null)
            throw LabFormatException("Unknown part type '$type' in ${lab.id}")
        val id = spec["id"].str("").ifEmpty { type + (++unnamedParts) }
        val part = field.newPart(id, type, spec)
        part.inTray = inTray
        if (inTray) for (pin in part.pins.keys.toList()) part.pins[pin] = null
        scene.parts.removeAll { it.id == id }
        scene.parts.add(part)
    }

    // ---- Learner actions -------------------------------------------------------------------

    /**
     * Where a one-piece part's connectors would land at [anchor], or null if it does not fit there.
     */
    fun fit(partId: String, anchor: String): Map<String, String>? = field.fit(scene, partId, anchor)

    /** Places a part that moves as one piece. Returns false if it does not fit there. */
    fun place(partId: String, anchor: String): Boolean {
        val pins = fit(partId, anchor) ?: return false
        val part = scene.part(partId) ?: return false
        for ((pin, socket) in pins) part.pins[pin] = socket
        part.inTray = false
        part.restingAt.clear()
        update(Duration.ZERO)
        return true
    }

    /**
     * Puts a part down on the bench, out of any socket, with each connector at the given spot
     * (millimetres). Connectors not listed stay where they are. Returns false for a part that
     * cannot be moved.
     */
    fun rest(partId: String, at: Map<String, PointMm>): Boolean {
        val part = scene.part(partId) ?: return false
        if (part.fixed) return false
        for ((pin, spot) in at) if (pin in part.pins) {
            part.pins[pin] = null
            part.restingAt[pin] = spot
        }
        part.inTray = false
        update(Duration.ZERO)
        return true
    }

    /** Whether one free connector (a wire end, a probe) may go into [socket]. */
    fun canSetPin(partId: String, pin: String, socket: String): Boolean =
        field.canSetPin(scene, partId, pin, socket)

    /** Moves one free connector. Pass null to lift it. */
    fun setPin(partId: String, pin: String, socket: String?): Boolean {
        val part = scene.part(partId) ?: return false
        if (socket != null && !canSetPin(partId, pin, socket)) return false
        if (socket == null && (part.fixed || pin !in part.pins)) return false
        part.pins[pin] = socket
        if (socket != null) part.restingAt.remove(pin)
        part.inTray = false
        update(Duration.ZERO)
        return true
    }

    /** Puts a part back in the parts tray, out of every socket. */
    fun toTray(partId: String): Boolean {
        val part = scene.part(partId) ?: return false
        if (part.fixed) return false
        for (pin in part.pins.keys.toList()) part.pins[pin] = null
        part.restingAt.clear()
        part.inTray = true
        update(Duration.ZERO)
        return true
    }

    fun act(partId: String, action: ActionKind, value: Double = 1.0): Boolean {
        val part = scene.part(partId) ?: return false
        if (!field.act(part, action, value)) return false
        update(Duration.ZERO)
        return true
    }

    /**
     * Submitting a listed prediction shows its explanation; the learner chooses when to continue.
     */
    fun answer(option: Int): Boolean {
        val step = currentStep ?: return false
        if (step.kind != StepKind.PREDICT || predictionAnswered || option !in step.options.indices)
            return false
        val right = option == step.answer
        predictChoices[stepIndex] = option
        if (!right) {
            predictWrong++
            mistakes++
        }
        if (right) coach.say(CoachMessage.Right(step.why), FeedbackKind.GOOD)
        else coach.say(CoachMessage.NotQuite(step.why), FeedbackKind.BAD)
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
        mistakes++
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
        if (live) probeLive.add(socket) else probeDead.add(socket)
        update(Duration.ZERO)
        return live
    }

    /**
     * Returns a hint for this exact task, never a spoiler for a later task; with none written, the
     * task itself.
     */
    fun takeHint(): CoachMessage {
        val hints = hintsForCurrentStep()
        val usedHere = hintsUsedByStep[stepIndex] ?: 0
        hintsUsed++
        hintsUsedByStep[stepIndex] = usedHere + 1
        return (hints.getOrNull(usedHere) ?: hints.lastOrNull())?.let(CoachMessage::Text)
            ?: guidance
    }

    /** [takeHint]'s words when the lab wrote them, otherwise empty. */
    @Deprecated(
        "Use takeHint, which also carries the runner's own lines",
        ReplaceWith("takeHint()"),
    )
    fun hint(): String = (takeHint() as? CoachMessage.Text)?.text.orEmpty()

    fun hintsForCurrentStep(): List<String> =
        currentStep?.hints?.takeIf { it.isNotEmpty() } ?: lab.hints

    fun hintsUsedForCurrentStep(): Int =
        (hintsUsedByStep[stepIndex] ?: 0).coerceAtMost(hintsForCurrentStep().size)

    val testedSockets: Set<String>
        get() = probeLive + probeDead

    /** Tested sockets that turned out to be live, so a dead result is never shown as a pass. */
    val liveSockets: Set<String>
        get() = probeLive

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
        val fresh = initial[option.replace] ?: return false
        val part = scene.part(option.replace) ?: return false
        part.numbers.clear()
        part.numbers.putAll(fresh.numbers)
        part.texts.clear()
        part.texts.putAll(fresh.texts)
        eventsAll.remove(option.after)
        update(Duration.ZERO)
        return true
    }

    /** Advances time by [elapsed]: things heat up and burn, and timed conditions count. */
    fun tick(elapsed: Duration) {
        if (started && !completed) update(elapsed) else if (started) refresh(elapsed)
    }

    /** For callers that still count in milliseconds. */
    @Deprecated("Pass a Duration", ReplaceWith("tick(elapsedMs.milliseconds)"))
    fun tick(elapsedMs: Double) = tick(elapsedMs.milliseconds)

    /** Whether a part began this lab in the parts tray (so it has a drawer to go back to). */
    fun startedInTray(partId: String): Boolean = initial[partId]?.inTray == true

    // ---- Internals -------------------------------------------------------------------------

    /** A field marks a broken part with a "dead…" value (an LED's "dead" after it burns). */
    private fun isDamaged(id: String): Boolean =
        scene.part(id)?.numbers?.keys?.any { it.startsWith("dead") } == true

    private fun advance() {
        stepIndex++
        roundIndex = 0
        predictionAnswered = false
        stepState.clear()
    }

    /** Solves the circuit, lets time act on it, and reacts to anything that broke. */
    private fun refresh(elapsed: Duration) {
        result = field.simulator.solve(scene)
        val events = field.tick(scene, result, elapsed)
        if (events.isNotEmpty()) result = field.simulator.solve(scene)
        facts = field.factsOf(scene, result, probeLive.size, probeDead.size)
        for (event in events) {
            eventsAll.add(event)
            pendingEvents.add(event)
            destroyed++
            mistakes++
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
        if (started) mistakes += coach.reactToChanges(facts)
        fun context(state: MutableMap<Int, Double>) =
            ConditionContext(facts, scene, field, eventsAll, state, elapsed)
        var guard = 0
        while (guard++ < MAX_STEPS_PER_UPDATE) {
            val step = currentStep ?: break
            val done =
                when (step.kind) {
                    StepKind.DO -> step.done?.eval(context(stepState)) ?: false
                    StepKind.PROBE ->
                        probeLive.size >= step.needLive && probeDead.size >= step.needDead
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
