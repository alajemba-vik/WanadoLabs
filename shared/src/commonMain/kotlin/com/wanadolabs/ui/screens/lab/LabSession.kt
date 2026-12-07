package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PowerCommand
import com.wanadolabs.core.lab.FeedbackKind
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.StepKind
import com.wanadolabs.core.lab.Variant
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.PartText
import com.wanadolabs.data.model.isUserLabId
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.ui.bench.BOARD_SELECTION
import com.wanadolabs.ui.bench.BenchStack
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.bench.clockSeconds
import com.wanadolabs.ui.components.UiText
import kotlin.time.Duration
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.lab_undo_power_off
import wanadolabs.shared.generated.resources.labsession_tidy_done

/**
 * One run of a lab on the bench. The bench and its panels send it events; it passes them to the lab
 * runner and publishes what the screen shows as [ui]. It hands the camera to a [CameraDirector],
 * Puff-Puff's tips to a [CoachController], his reactions to [GuideReactions] and the smoke and
 * flashes to [BenchEffects]. [LabViewModel] loads a lab and owns its session.
 */
class LabSession(
    val info: LabInfo,
    val lab: LabSpec,
    val field: Field,
    val renderer: FieldRenderer,
    reactions: Map<String, String>,
    val partTexts: Map<String, PartText>,
    val images: Map<String, ImageBitmap?>,
    internal val progress: ProgressRepository,
    prefs: PreferencesManager,
    private val startingVariant: Variant? = null,
    val socialCompletion: SocialCompletion? = null,
    val finishOverride: LabFinish? = null,
) {
    /**
     * Whether finishing earns XP: only a workshop lab does. A learner's own lab and one played for
     * others (Community, a challenge, a round) don't.
     */
    val earnsXp: Boolean
        get() = !info.induction && socialCompletion == null && !isUserLabId(info.id)

    val runner = LabRunner(lab, field, reactions, deferPredictionAdvance = true)
    val camera = Camera()
    /** What the camera frames; the lab's top bar and options zoom and refocus it directly. */
    internal val director = CameraDirector(camera, lab, renderer, runner)
    private val coaching = CoachController(progress)
    private val effects = BenchEffects()
    private val events =
        RunEvents(runner, renderer, effects) { stars ->
            when {
                info.induction -> progress.completeSafety(lab.field)
                socialCompletion != null -> socialCompletion.complete(stars)
                else -> progress.record(info.id, stars)
            }
        }

    /** The order parts lie on the bench; the bench draws and hit-tests by it. */
    val stack = BenchStack()

    /** Smoke over burned parts and flashes of tested holes, for the bench to draw. */
    val smoke: List<Puff>
        get() = effects.smoke

    val flashes: List<Flash>
        get() = effects.flashes

    /**
     * Read inside the bench's draw block so it redraws every frame without recomposing anything
     * else.
     */
    var frame by mutableStateOf(0)
        private set

    var ui by mutableStateOf(LabUi())
        private set

    /**
     * Changes when a part comes or goes, moves between the bench and the rack, or changes what it
     * is (a resistor's value), and not on every frame; the bench's screen-reader description
     * follows it.
     */
    var partsKey by mutableIntStateOf(0)
        private set

    /** The session's clock, in seconds since it opened; the bench times its animations by it. */
    var time = 0f
        private set

    var selected by mutableStateOf<String?>(null)
        private set

    var detailOpen by mutableStateOf(false)
        private set

    var namesOn by mutableStateOf(false)
        private set

    var showNets by mutableStateOf(false)
        private set

    /** True after the learner closed the result to look at, or tidy, the finished bench. */
    internal var resultDismissed by mutableStateOf(false)

    /** Goes up on every short circuit or burned part, so the screen can buzz. */
    val warningFeedback: Int
        get() = events.warnings + runner.safetyWarnings

    /** The current step's hints. */
    val hints = StepHints(runner, progress.takeUnless { info.induction })

    /** True once the learner has done anything on this run, so leaving would lose something. */
    var touched = false
        private set

    /**
     * The learner's arrangement of the guide card, the reading and the parts organiser. It outlives
     * steps and restarts; "Reset workspace layout" in Lab options puts everything back without
     * touching the experiment.
     */
    internal val workspace = Workspace(prefs)

    /** The organiser's place and size, for the bench, which draws it. */
    var trayAt by workspace::trayAt
    val trayScale by workspace::trayScale

    /**
     * True while the guide card is tucked into Puff-Puff. Hiding it changes nothing about the step.
     */
    var guideTucked by mutableStateOf(false)
        internal set

    /** What the bench reports as it draws and as the pointer moves. */
    val bench = BenchSignals()

    private val reactions = GuideReactions()
    private val tidy = TidyCheck(runner)
    private val safety = SafetyNotice(runner)
    internal val history = BenchHistory(runner)
    private val cables = CarriedCables(runner, renderer)
    /**
     * The step, and pick round, whose start was last handled (its names, hints and reactions); null
     * before the first.
     */
    private var lastStep: Pair<Int, Int>? = null

    init {
        restart()
        coaching.introduce(lab.instrument)
    }

    // ---- The run ---------------------------------------------------------------------------

    fun restart() {
        if (socialCompletion?.state?.let { it != ResultSubmission.NotStarted } == true) return
        startingVariant?.let(runner::start) ?: runner.start()
        bench.puffGazeTarget = null
        selected = null
        detailOpen = false
        showNets = false
        resultDismissed = false
        events.reset()
        tidy.reset()
        safety.reset()
        history.clear()
        reactions.reset(runner.messageSeq)
        hints.reset()
        touched = false
        effects.clear()
        stack.clear()
        director.reset()
        lastStep = null
        namesOn = progress.namesOn || (runner.currentStep?.namesOn ?: false)
        refresh()
    }

    /** Moves the lab on by [elapsed], the time since the last frame. */
    fun tick(elapsed: Duration) {
        val seconds = elapsed.clockSeconds
        time += seconds
        if (!detailOpen) runner.tick(elapsed)
        // The bench holds still under a finger or a mouse: a part is let go over the hole the
        // learner aimed at, not one the camera slid under it as it eased to a new frame.
        if (!bench.gestureHeld) director.step(seconds)
        effects.step(seconds, time)
        refresh()
    }

    private fun refresh() {
        if (events.handle(ui.facts)) showNets = lab.showNetsOnDone
        val news = reactions.catchUp(runner.messageSeq, runner.coachMessage, runner.messageKind)
        val step = runner.stepIndex to runner.roundIndex
        if (step != lastStep) {
            // An answer's note belongs to its own step: on a new step or round, old news goes,
            // and so does the old hint. News made by the move that finished the step stays,
            // headed with that step's number, except under a question, where it would read as a
            // clue to the answer.
            lastStep?.let { (from, _) ->
                val asking = runner.currentStep?.kind == StepKind.PREDICT
                reactions.stepChanged(
                    from,
                    from == step.first,
                    news,
                    asking,
                    runner.faultStanding,
                )
            }
            lastStep = step
            if (runner.currentStep?.namesOn == true) namesOn = true
            hints.reset()
        }
        if (!bench.gestureHeld) director.refocus()
        if (tidy.update()) reactions.say(TIDY_DONE)
        ui =
            runner.toUi(
                lab,
                reactions.shown(runner.faultStanding),
                hints.open,
                tidy.left,
                safety.current(time),
            )
        partsKey = partsKeyOf(runner.scene.parts)
        frame++
    }

    // ---- Events from the bench ---------------------------------------------------------------

    fun place(partId: String, anchor: String): Boolean =
        moved(partId) { cables.follow(partId) { runner.place(partId, anchor) } }

    fun setPin(
        partId: String,
        pin: String,
        socket: String?,
    ): Boolean = moved(partId) { runner.setPin(partId, pin, socket) }

    fun rest(partId: String, at: Map<String, PointMm>): Boolean =
        moved(partId) { cables.follow(partId) { runner.rest(partId, at) } }

    /**
     * Says [text] like one of Puff-Puff's reactions, until the learner's next action or the lab
     * says something new.
     */
    fun notice(text: UiText, kind: FeedbackKind) {
        reactions.say(SessionNote(text, kind))
        refresh()
    }

    /** What the move that finished step [step] (0-based) said, for reading it again. */
    fun outcome(step: Int): StepOutcome? = reactions.outcome(step)

    /**
     * The learner turned to another step with Previous or Next (or back to the current one): an
     * action, so the reaction showing has been read.
     */
    fun browse() {
        reactions.acted()
        refresh()
    }

    fun toTray(partId: String): Boolean =
        moved(partId) {
            val stored = cables.follow(partId) { runner.toTray(partId) }
            if (stored && selected == partId) {
                selected = null
                closeSpotlight()
            }
            stored
        }

    /** Controls the simulated mains connection, without changing the camera or layout. */
    fun power(command: PowerCommand): Boolean = changed { runner.power(command) }

    fun act(
        partId: String,
        action: ActionKind,
        value: Double = 1.0,
    ) {
        // Letting go of a push button ends the press that was the action; what the press made
        // Puff-Puff say stays.
        val release = action == ActionKind.PRESS && value == 0.0
        moved(partId, acting = !release) { runner.act(partId, action, value) }
    }

    fun pick(target: String) {
        changed { runner.pick(target) }
    }

    fun tapSocket(socket: String) {
        reactions.acted()
        runner.tapSocket(socket)?.let { live -> effects.flash(socket, live, time) }
        refresh()
    }

    /**
     * Selects a part (or the board, [BOARD_SELECTION]) to explain it, or clears the selection with
     * null.
     */
    fun select(id: String?) {
        selected = if (id == selected) null else id
        if (selected == null) closeSpotlight()
        refresh()
    }

    /**
     * A change the learner made to [partId]: Undo can take it back, and when the lab takes it the
     * part goes on top.
     */
    private inline fun moved(
        partId: String,
        acting: Boolean = true,
        change: () -> Boolean,
    ): Boolean =
        changed(acting) {
            history.beforeMove(if (bench.gestureHeld) bench.gesture else -1)
            change().also { taken ->
                if (taken) stack.raise(partId) else history.refused()
            }
        }

    /**
     * Takes the last move on the bench back. With the power on it is refused with a word, as moving
     * those parts by hand would be.
     */
    fun undo() {
        if (!canUndo) return
        reactions.acted()
        if (history.undo()) {
            touched = true
            refresh()
        } else notice(UiText.Resource(Res.string.lab_undo_power_off), FeedbackKind.BAD)
    }

    /**
     * Runs a change the learner made, marks the run as touched, and publishes the result. Unless it
     * only ends an earlier [acting] one, it is an action: the reaction showing goes, and what the
     * change makes Puff-Puff say takes its place.
     */
    private inline fun <T> changed(acting: Boolean = true, change: () -> T): T {
        touched = true
        // One bench gesture is one action, however many changes it makes.
        if (acting) reactions.acted(bench.gesture.takeIf { bench.gestureHeld })
        return change().also { refresh() }
    }

    // ---- Events from the guide ---------------------------------------------------------------

    fun answer(step: Int, option: Int) {
        changed { if (runner.stepIndex == step) runner.answer(option) }
    }

    fun continueStep(expected: Int) {
        reactions.acted()
        if (runner.stepIndex == expected) runner.next()
        refresh()
    }

    fun recover(index: Int) {
        reactions.acted()
        runner.recoverOptions().getOrNull(index)?.let { runner.recover(it) }
        refresh()
    }

    fun toggleHint() {
        reactions.acted()
        hints.toggle()
        refresh()
    }

    fun anotherHint() {
        reactions.acted()
        hints.another()
        refresh()
    }

    // ---- A part's spotlight ------------------------------------------------------------------

    /**
     * Opens a part's spotlight: the bench zooms in on the part and leaves room beside it (or below
     * it on a tall screen) for the description, which LabScreen draws over a dimmed bench.
     */
    fun openPartDetails() {
        if (selectedText?.long?.isNotEmpty() != true) return
        detailOpen = true
        bench.selectedScreenRect?.let(director::spotlight)
    }

    /**
     * Closes the description but stays zoomed in; the top bar's zoom-out button returns to the
     * whole bench.
     */
    fun closeDetail() {
        closeSpotlight()
        refresh()
    }

    private fun closeSpotlight() {
        detailOpen = false
        director.endSpotlight()
    }

    // ---- The camera --------------------------------------------------------------------------

    fun showOverview() {
        detailOpen = false
        director.showOverview()
    }

    // ---- Puff-Puff and the learner's preferences ---------------------------------------------

    /** The coaching tip showing, if any. */
    val coach: CoachPrompt?
        get() = coaching.current

    /** Closes the coaching tip, which never shows again, and frames the step's work. */
    fun dismissCoach() {
        coaching.dismiss()
        director.focusTask()
    }

    fun toggleNames() {
        namesOn = !namesOn
        progress.namesOn = namesOn
        refresh()
    }

    // ---- The workspace -----------------------------------------------------------------------

    /**
     * Called when the learner lets go of a panel they moved. The first time ever, Puff-Puff
     * mentions that the workspace can also be resized; resize handles are hidden in normal use, so
     * this is how people find out.
     */
    fun panelMoved() {
        workspace.save()
        coaching.offerArrangeTip(busy = coach != null || arranging)
    }

    private companion object {
        val TIDY_DONE =
            SessionNote(UiText.Resource(Res.string.labsession_tidy_done), FeedbackKind.GOOD)
    }
}

/** A number that changes with what [parts] are, and which of them are in the rack. */
private fun partsKeyOf(parts: List<Part>): Int {
    var key = parts.size
    for (part in parts) {
        key = 31 * key + part.id.hashCode()
        key = 31 * key + (if (part.inTray) 1 else 0)
        key = 31 * key + part.numbers.hashCode()
        key = 31 * key + part.texts.hashCode()
    }
    return key
}
