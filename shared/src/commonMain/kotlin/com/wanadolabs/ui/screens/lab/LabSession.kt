package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.lab.FeedbackKind
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.StepKind
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.PartText
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.fields.electronics.ElectronicsFacts
import com.wanadolabs.ui.bench.BOARD_SELECTION
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.components.UiText
import kotlin.time.Duration.Companion.seconds
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.labsession_tidy_done

/**
 * One run of a lab on the bench. The bench and its panels send it events; it passes them to the lab
 * runner and publishes what the screen shows as [ui]. It hands the camera to a [CameraDirector],
 * Puff-Puff's tips to a [CoachController] and the smoke and flashes to [BenchEffects].
 * [LabViewModel] loads a lab and owns its session.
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
) {
    val runner = LabRunner(lab, field, reactions, deferPredictionAdvance = true)
    val camera = Camera()
    private val director = CameraDirector(camera, lab, renderer, runner)
    private val coaching = CoachController(progress)
    private val effects = BenchEffects()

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
    var resultDismissed by mutableStateOf(false)
        private set

    /** Goes up on every short circuit or burned part, so the screen can buzz. */
    var warningFeedback by mutableStateOf(0)
        private set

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

    /**
     * Where the selected part sits on screen this frame, in bench pixels. BenchView sets it while
     * drawing.
     */
    var selectedScreenRect: Rect? = null

    private var lastSeq = 0
    private var reactionAt = NEVER
    private var lastLabelStep = -1
    private var recorded = false
    private val tidy = TidyCheck(runner)
    /** The session's own news, shown like a reaction until the lab says something new. */
    private var note: SessionNote? = null

    init {
        restart()
        coaching.introduce(lab.instrument)
    }

    // ---- The run ---------------------------------------------------------------------------

    fun restart() {
        runner.start()
        selected = null
        detailOpen = false
        showNets = false
        resultDismissed = false
        recorded = false
        tidy.reset()
        note = null
        hints.reset()
        touched = false
        effects.clear()
        director.reset()
        lastSeq = runner.messageSeq
        reactionAt = NEVER
        lastLabelStep = -1
        namesOn = progress.namesOn || (runner.currentStep?.namesOn ?: false)
        refresh()
    }

    fun tick(dtSec: Float) {
        time += dtSec
        if (!detailOpen) runner.tick(dtSec.toDouble().seconds)
        director.step(dtSec)
        effects.step(dtSec, time)
        refresh()
    }

    private fun refresh() {
        if (ElectronicsFacts.shorted(runner.facts) && !ElectronicsFacts.shorted(ui.facts))
            warningFeedback++
        // Every event but the lab's completion is something breaking (a burned LED, a blown fuse).
        for (event in runner.pendingEvents) {
            if (event == LabRunner.LAB_COMPLETED) {
                if (!recorded) {
                    progress.record(info.id, runner.stars)
                    recorded = true
                }
                showNets = lab.showNetsOnDone
            } else {
                warningFeedback++
                renderer.eventPos(event, runner.scene)?.let(effects::smokeAt)
            }
        }
        runner.pendingEvents.clear()
        if (runner.messageSeq != lastSeq) {
            lastSeq = runner.messageSeq
            reactionAt = time
            note = null
        }
        if (runner.stepIndex != lastLabelStep) {
            lastLabelStep = runner.stepIndex
            if (runner.currentStep?.namesOn == true) namesOn = true
            hints.reset()
        }
        director.refocus()
        if (tidy.update()) {
            note = SessionNote(UiText.Resource(Res.string.labsession_tidy_done), FeedbackKind.GOOD)
            reactionAt = time
        }
        val reacting =
            time - reactionAt < REACTION_SECONDS && (note != null || runner.coachMessage != null)
        ui = runner.toUi(lab, reacting, note, hints.open, tidy.left)
        frame++
    }

    // ---- Events from the bench ---------------------------------------------------------------

    fun place(partId: String, anchor: String): Boolean = changed { runner.place(partId, anchor) }

    fun setPin(
        partId: String,
        pin: String,
        socket: String?,
    ): Boolean = changed {
        runner.setPin(partId, pin, socket)
    }

    fun rest(partId: String, at: Map<String, PointMm>): Boolean = changed {
        runner.rest(partId, at)
    }

    /** Says [text] like one of Puff-Puff's reactions, until the lab says something new. */
    fun notice(text: UiText, kind: FeedbackKind) {
        note = SessionNote(text, kind)
        reactionAt = time
        refresh()
    }

    fun toTray(partId: String) {
        changed {
            runner.toTray(partId)
            if (selected == partId) {
                selected = null
                closeSpotlight()
            }
        }
    }

    fun act(
        partId: String,
        action: ActionKind,
        value: Double = 1.0,
    ) {
        changed { runner.act(partId, action, value) }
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
        selectedScreenRect?.let(director::spotlight)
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

    val spotlightBeside: Boolean
        get() = director.spotlightBeside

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

    val zoomedIn: Boolean
        get() = director.zoomedIn

    /** See [CameraDirector.setViewport]. */
    fun setViewport(
        width: Float,
        height: Float,
        padding: Float,
        left: Float,
        top: Float = 0f,
    ) = director.setViewport(width, height, padding, left, top)

    fun focusTask() = director.focusTask()

    fun zoomIn() = director.zoomIn()

    fun zoomOut() = director.zoomOut()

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

    /** True while more coaching tips follow the one showing, so the dialog offers to skip them. */
    val coachHasMore: Boolean
        get() = coaching.hasMore

    fun advanceCoach() {
        if (coaching.advance()) focusTask()
    }

    fun skipCoach() {
        coaching.finish()
        focusTask()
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
        const val NEVER = -100f
        /** How long a reaction stays on the guide card. */
        const val REACTION_SECONDS = 5f
    }
}
