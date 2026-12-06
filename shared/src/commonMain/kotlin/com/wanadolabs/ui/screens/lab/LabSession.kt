package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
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
    private val progress: ProgressRepository,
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
    private var resultDismissed by mutableStateOf(false)

    /** Goes up on every short circuit or burned part, so the screen can buzz. */
    val warningFeedback: Int
        get() = events.warnings + runner.safetyWarnings

    /** The current step's hints. */
    val hints = StepHints(runner)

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
        private set

    /** What the bench reports as it draws and as the pointer moves. */
    val bench = BenchSignals()

    private val reactions = GuideReactions(runner)
    private val tidy = TidyCheck(runner)
    private val safety = SafetyNotice(runner)
    private val history = BenchHistory(runner)

    /** True when there is a move on the bench that Undo can take back. */
    val canUndo: Boolean
        get() = history.canUndo

    /** The step whose start was last handled (its names and hints); null before the first. */
    private var lastStep: Int? = null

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
        reactions.reset()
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
        director.step(seconds)
        effects.step(seconds, time)
        refresh()
    }

    private fun refresh() {
        if (events.handle(ui.facts)) showNets = lab.showNetsOnDone
        reactions.catchUp(time)
        if (runner.stepIndex != lastStep) {
            lastStep = runner.stepIndex
            if (runner.currentStep?.namesOn == true) namesOn = true
            hints.reset()
        }
        if (!bench.gestureHeld) director.refocus()
        if (tidy.update()) reactions.say(TIDY_DONE, time)
        ui =
            runner.toUi(
                lab,
                reactions.fresh(time),
                reactions.note,
                hints.open,
                tidy.left,
                safety.current(time),
            )
        frame++
    }

    // ---- Events from the bench ---------------------------------------------------------------

    fun place(partId: String, anchor: String): Boolean =
        moved(partId) { runner.place(partId, anchor) }

    fun setPin(
        partId: String,
        pin: String,
        socket: String?,
    ): Boolean = moved(partId) { runner.setPin(partId, pin, socket) }

    fun rest(partId: String, at: Map<String, PointMm>): Boolean =
        moved(partId) { runner.rest(partId, at) }

    /** Says [text] like one of Puff-Puff's reactions, until the lab says something new. */
    fun notice(text: UiText, kind: FeedbackKind) {
        reactions.say(SessionNote(text, kind), time)
        refresh()
    }

    fun toTray(partId: String): Boolean =
        moved(partId) {
            val stored = runner.toTray(partId)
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
        moved(partId) { runner.act(partId, action, value) }
    }

    fun pick(target: String) {
        changed { runner.pick(target) }
    }

    fun tapSocket(socket: String) {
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
    private inline fun moved(partId: String, change: () -> Boolean): Boolean = changed {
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
        if (!history.canUndo) return
        if (history.undo()) {
            touched = true
            refresh()
        } else notice(UiText.Resource(Res.string.lab_undo_power_off), FeedbackKind.BAD)
    }

    /** Runs a change the learner made, marks the run as touched, and publishes the result. */
    private inline fun <T> changed(change: () -> T): T {
        touched = true
        return change().also { refresh() }
    }

    // ---- Events from the guide ---------------------------------------------------------------

    fun answer(step: Int, option: Int) {
        changed { if (runner.stepIndex == step) runner.answer(option) }
    }

    fun continueStep(expected: Int) {
        if (runner.stepIndex == expected) runner.next()
        refresh()
    }

    fun recover(index: Int) {
        runner.recoverOptions().getOrNull(index)?.let { runner.recover(it) }
        refresh()
    }

    fun toggleHint() {
        hints.toggle()
        refresh()
    }

    fun anotherHint() {
        hints.another()
        refresh()
    }

    /** Tucks the guide card into Puff-Puff, where it stays until [untuckGuide]. */
    fun tuckGuide() {
        guideTucked = true
    }

    fun untuckGuide() {
        guideTucked = false
    }

    // ---- The result --------------------------------------------------------------------------

    /** True while the result is up: the lab is done and the learner has not closed it. */
    val resultOpen: Boolean
        get() = ui.completed && !resultDismissed

    /** True once the learner closed the result to look at, or tidy, the finished bench. */
    val resultClosed: Boolean
        get() = ui.completed && resultDismissed

    /** Closes the result to look at, or tidy, the finished bench. */
    fun dismissResult() {
        resultDismissed = true
    }

    fun showResult() {
        resultDismissed = false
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

    val selectedText: PartText?
        get() = selected?.let { id -> runner.scene.part(id)?.type ?: id }?.let { partTexts[it] }

    val pickHighlight: String
        get() =
            runner.currentStep
                ?.takeIf { it.kind == StepKind.PICK }
                ?.rounds
                ?.getOrNull(runner.roundIndex)
                ?.highlight ?: ""

    // ---- The camera --------------------------------------------------------------------------

    /** See [CameraDirector.setViewport]. */
    fun setViewport(
        width: Float,
        height: Float,
        padding: Float,
        left: Float,
        top: Float = 0f,
    ) = director.setViewport(width, height, padding, left, top)

    fun showOverview() {
        detailOpen = false
        director.showOverview()
    }

    // ---- Puff-Puff and the learner's preferences ---------------------------------------------

    val puffPuffOn: Boolean
        get() = progress.puffPuffOn

    val hapticsOn: Boolean
        get() = progress.hapticsOn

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

    /** True while the learner is arranging the workspace; see [Workspace.arranging]. */
    val arranging: Boolean
        get() = workspace.arranging

    fun scaleTray(scale: Float, save: Boolean = true) = workspace.scaleTray(scale, save)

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
