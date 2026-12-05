package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.json.bool
import com.wanadolabs.core.json.get
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.scene.RectMm
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.PartText
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.theme.Motion
import kotlin.random.Random

class Puff(
    var x: Float,
    var y: Float,
    val vx: Float,
    val vy: Float,
    var life: Float,
    val max: Float,
)

class Flash(val socket: String, val live: Boolean, val at: Float)

/**
 * Everything the lab screen shows that is not drawn on the bench itself. Compared by value, so
 * unchanged frames cost nothing.
 */
data class LabUi(
    val step: Int = 0,
    val totalSteps: Int = 1,
    val completed: Boolean = false,
    val stars: Int = 0,
    val mistakes: Int = 0,
    val destroyed: Int = 0,
    val text: String = "",
    val options: List<String> = emptyList(),
    val canContinue: Boolean = false,
    val feedback: String = "",
    /**
     * What kind of news [feedback] is: "good", "bad" or "info". Comes from the reaction, not its
     * wording.
     */
    val feedbackKind: String = "",
    val pose: String = "point",
    val recover: List<String> = emptyList(),
    val facts: Map<String, Any> = emptyMap(),
    val goalMet: Boolean = false,
    val checks: List<String> = emptyList(),
    val testedChecks: Set<String> = emptySet(),
    val liveChecks: Set<String> = emptySet(),
    /** For a prediction: the option chosen (null until answered) and the right one. */
    val chosen: Int? = null,
    val answer: Int = -1,
    /**
     * After the lab: how many parts still need putting away (used parts back in their drawers,
     * nothing left lying on the bench), or -1 when there was nothing to tidy.
     */
    val tidyLeft: Int = -1,
)

data class CoachPrompt(val title: String, val text: String, val pose: String, val action: String)

/**
 * One run of a lab on the bench: the lab runner, the camera, the workspace and everything the bench
 * shows. The bench and its panels send it events. [LabViewModel] loads a lab and owns its session.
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
    val smoke = ArrayList<Puff>()
    val flashes = ArrayList<Flash>()

    /**
     * Read inside the bench's draw block so it redraws every frame without recomposing anything
     * else.
     */
    var frame by mutableStateOf(0)
        private set

    var ui by mutableStateOf(LabUi())
        private set

    var selected by mutableStateOf<String?>(null)
        private set

    var detailOpen by mutableStateOf(false)
        private set

    var namesOn by mutableStateOf(false)
        private set

    var showNets by mutableStateOf(false)
        private set

    var resultDismissed by mutableStateOf(false)
    var coachStep by mutableStateOf(0)
        private set

    var warningFeedback by mutableStateOf(0)
        private set

    var hintText by mutableStateOf("")
        private set

    var hintOpen by mutableStateOf(false)
        private set

    /** True once the learner has done anything on this run, so leaving would lose something. */
    var touched = false
        private set

    private var puffPuffDismissed by mutableStateOf(false)

    // The learner's arrangement of the guide card, the reading and the parts organiser. It outlives
    // steps and
    // restarts; "Reset workspace layout" in Lab options puts everything back without touching the
    // experiment.
    internal val workspace = Workspace(prefs)
    var guidePin by workspace::guidePin
    var guideSize by workspace::guideSize
    var readoutShift by workspace::readoutShift
    var readoutScale by workspace::readoutScale
    var trayAt by workspace::trayAt
    var trayScale by workspace::trayScale
    /**
     * True while the guide card is tucked into Puff-Puff. Hiding it changes nothing about the step.
     */
    var guideTucked by mutableStateOf(false)

    fun scaleTray(s: Float, save: Boolean = true) {
        trayScale = s.coerceIn(SCALE_MIN, SCALE_MAX)
        if (save) workspace.save()
    }

    fun scaleReadout(s: Float, save: Boolean = true) {
        readoutScale = s.coerceIn(SCALE_MIN, SCALE_MAX)
        if (save) workspace.save()
    }

    fun sizeGuide(size: androidx.compose.ui.unit.DpSize?, save: Boolean = true) {
        guideSize = size
        if (save) workspace.save()
    }

    val layoutMoved: Boolean
        get() = workspace.moved

    /**
     * Arrange workspace mode: resize grips and outlines show on the panels, and the experiment
     * ignores touches so nothing on the bench changes by accident. Moving panels works in both
     * modes; resizing only here.
     */
    var arranging by mutableStateOf(false)

    fun finishArranging() {
        workspace.save()
        arranging = false
    }

    /**
     * Called when the learner lets go of a panel they moved. The first time ever, Puff-Puff
     * mentions that the workspace can also be resized; resize handles are hidden in normal use, so
     * this is how people find out.
     */
    fun panelMoved() {
        workspace.save()
        if (
            coach == null &&
                !arranging &&
                progress.puffPuffOn &&
                !progress.hasSeenCoach("arrange-workspace")
        )
            startCoach(
                "arrange-workspace",
                listOf(
                    CoachPrompt(
                        "Make the bench yours",
                        "You can move the step card, the reading and the parts organiser anywhere. To make them bigger or smaller, choose Arrange workspace in Lab options.",
                        "happy",
                        "Got it",
                    )
                ),
            )
    }

    fun resetLayout() = workspace.reset()

    var time = 0f
        private set

    private var lastSeq = 0
    private var reactionAt = -100f
    private var lastFocusKey = ""
    private var lastLabelStep = -1
    private var viewW = 0f
    private var viewH = 0f
    private var viewLeft = 0f
    private var viewTop = 0f
    private var pad = 0f
    private var recorded = false
    /**
     * Whether the finished bench had parts out to put away, and whether they have all gone back
     * since.
     */
    private var tidyNeeded = false
    private var tidyDone = false
    private var entryOverview = true
    private var coachKey = ""
    private var coachScript: List<CoachPrompt> = emptyList()

    init {
        restart()
        if (progress.puffPuffOn && progress.walkthroughsOn) {
            when {
                // No welcome tour before the first lab: the step card already says what to do, so a
                // newcomer's first touch is a part, within seconds. Puff-Puff only steps in for
                // something genuinely new, like a measuring tool.
                lab.instrument?.type == "multimeter" &&
                    !progress.hasSeenCoach("instrument-multimeter") ->
                    startCoach(
                        "instrument-multimeter",
                        listOf(
                            CoachPrompt(
                                "Use the multimeter",
                                "Tap the dial to choose what to measure, then drag each probe by its tip onto the circuit. The reading shows on the meter's screen.",
                                "focus",
                                "Got it",
                            )
                        ),
                    )
                lab.instrument != null &&
                    !progress.hasSeenCoach("instrument-${lab.instrument.type}") ->
                    startCoach(
                        "instrument-${lab.instrument.type}",
                        listOf(
                            CoachPrompt(
                                "Watch the readout",
                                "The strip above the bench shows what the build is doing as you work. Tap its arrow to tuck it away.",
                                "focus",
                                "Got it",
                            )
                        ),
                    )
            }
        }
    }

    private fun startCoach(key: String, prompts: List<CoachPrompt>) {
        coachKey = key
        coachScript = prompts
        coachStep = 1
    }

    fun restart() {
        runner.start()
        selected = null
        detailOpen = false
        spotlightPart = null
        showNets = false
        resultDismissed = false
        recorded = false
        tidyNeeded = false
        tidyDone = false
        hintText = ""
        hintOpen = false
        touched = false
        smoke.clear()
        flashes.clear()
        lastSeq = runner.messageSeq
        reactionAt = -100f
        lastFocusKey = ""
        lastLabelStep = -1
        entryOverview = true
        namesOn = progress.namesOn || (runner.currentStep?.namesOn ?: false)
        refresh()
    }

    /**
     * Where the selected part sits on screen this frame, in bench pixels. BenchView sets it while
     * drawing.
     */
    var selectedScreenRect: androidx.compose.ui.geometry.Rect? = null
    /**
     * True while the camera is zoomed well in past the whole-bench view, so the top bar offers to
     * zoom out.
     */
    var zoomedIn by mutableStateOf(false)
        private set

    /**
     * For a part's spotlight: true puts the part on the left and its description on the right,
     * false part above, text below.
     */
    var spotlightBeside by mutableStateOf(true)
        private set

    /**
     * The component rectangle in bench space while its explanation is open. Screen rectangles are
     * only valid for the viewport that produced them, so keeping this lets us reframe correctly
     * after rotation.
     */
    private var spotlightPart: RectMm? = null
    private var overviewScale = 0f

    private fun noteOverviewScale() {
        val r = lab.overview ?: renderer.workspaceBounds
        if (viewW > 0f && viewH > 0f)
            overviewScale =
                minOf((viewW - 2 * pad) / r.w.toFloat(), (viewH - 2 * pad) / r.h.toFloat())
    }

    /**
     * The clear part of the full-screen bench, in pixels: [left]/[top] skip the safe area and the
     * top bar.
     */
    fun setViewport(width: Float, height: Float, padding: Float, left: Float, top: Float = 0f) {
        if (width == viewW && height == viewH && left == viewLeft && top == viewTop) return
        viewW = width
        viewH = height
        viewLeft = left
        viewTop = top
        pad = padding
        camera.ox = left + width / 2
        camera.oy = top + height / 2
        noteOverviewScale()
        lastFocusKey = ""
        if (detailOpen && spotlightPart != null) {
            // Rotation changes both the available bench area and whether the explanation sits
            // beside or
            // below the part. Never reuse the old screen-space framing.
            entryOverview = false
            refitDetail(snap = true)
            lastFocusKey = "${runner.stepIndex}/${runner.completed}"
        } else if (entryOverview) {
            camera.fit(overviewRect(), viewW, viewH, pad, snap = true)
            lastFocusKey = "overview"
        } else refocus(snap = true)
    }

    /** The whole lab at a glance, with its circuit diagram when it has one. */
    private fun overviewRect(): RectMm {
        val r = lab.overview ?: renderer.workspaceBounds
        return if (lab.card != null) r.union(renderer.cardRect) else r
    }

    private fun focusRect(): RectMm {
        val r =
            when {
                runner.completed -> lab.overview
                else -> runner.currentStep?.focus ?: lab.overview
            } ?: renderer.workspaceBounds
        // A question about the circuit diagram needs the diagram in view.
        val withCard =
            if (lab.card != null && runner.currentStep?.kind == "pick") r.union(renderer.cardRect)
            else r
        // Keep what must stay readable (the meter's display) inside the frame.
        val keep = renderer.keepInView(runner.scene) ?: return withCard
        return withCard.union(keep)
    }

    private fun RectMm.union(o: RectMm): RectMm {
        val x0 = minOf(x, o.x)
        val y0 = minOf(y, o.y)
        return RectMm(x0, y0, maxOf(x + w, o.x + o.w) - x0, maxOf(y + h, o.y + o.h) - y0)
    }

    /**
     * How far a step may zoom in on its own. Close enough to see the holes it is about, never so
     * close that the learner loses where they are on the bench: zooming further is theirs to
     * choose.
     */
    private fun stepZoomCap(): Float =
        if (overviewScale > 0f) overviewScale * 2.6f else Float.MAX_VALUE

    private fun refocus(snap: Boolean = false) {
        if (entryOverview) return
        val key = "${runner.stepIndex}/${runner.completed}"
        if (key == lastFocusKey || viewW <= 0f) return
        lastFocusKey = key
        camera.fit(focusRect(), viewW, viewH, pad, snap || Motion.reduced, cap = stepZoomCap())
    }

    fun focusTask() {
        entryOverview = false
        lastFocusKey = ""
        refocus()
    }

    /**
     * Button and wheel zoom: the same as a pinch, for people who cannot pinch and for mice and
     * trackpads.
     */
    fun zoomIn() {
        entryOverview = false
        camera.zoomStep(1.5f)
    }

    fun zoomOut() {
        entryOverview = false
        camera.zoomStep(1f / 1.5f)
    }

    fun showOverview() {
        detailOpen = false
        spotlightPart = null
        entryOverview = true
        if (viewW > 0f) camera.fit(overviewRect(), viewW, viewH, pad, snap = Motion.reduced)
        lastFocusKey = "overview"
    }

    val puffPuffOn: Boolean
        get() = progress.puffPuffOn && !puffPuffDismissed

    val hapticsOn: Boolean
        get() = progress.hapticsOn

    /** True while more coaching tips follow the one showing, so the dialog offers to skip them. */
    val coachHasMore: Boolean
        get() = coachStep in 1 until coachScript.size

    val coach: CoachPrompt?
        get() =
            if (puffPuffOn && progress.walkthroughsOn) coachScript.getOrNull(coachStep - 1)
            else null

    fun advanceCoach() {
        if (coachStep < coachScript.size) {
            coachStep++
            return
        }
        coachStep = 0
        progress.markCoachSeen(coachKey)
        focusTask()
    }

    fun skipCoach() {
        coachStep = 0
        progress.markCoachSeen(coachKey)
        focusTask()
    }

    /** A learner can clear the bench of coaching without changing their global preference. */
    fun togglePuffPuffForLab() {
        puffPuffDismissed = !puffPuffDismissed
        refresh()
    }

    fun tick(dtSec: Float) {
        time += dtSec
        if (!detailOpen) runner.tick(dtSec * 1000.0)
        camera.step(dtSec)
        val zoomed = overviewScale > 0f && camera.targetScale > overviewScale * 1.25f
        if (zoomed != zoomedIn) zoomedIn = zoomed
        val it = smoke.iterator()
        while (it.hasNext()) {
            val p = it.next()
            p.life += dtSec
            p.x += p.vx * dtSec
            p.y += p.vy * dtSec
            if (p.life >= p.max) it.remove()
        }
        flashes.removeAll { time - it.at > 0.9f }
        refresh()
    }

    private fun refresh() {
        if (runner.facts["circuit.status"] == "SHORT" && ui.facts["circuit.status"] != "SHORT")
            warningFeedback++
        for (e in runner.pendingEvents) {
            if (e == "fuse.blown" || e.endsWith(".burned")) warningFeedback++
            if (e == "lab.completed") {
                if (!recorded) {
                    progress.record(info.id, runner.stars)
                    recorded = true
                }
                showNets = lab.raw["showNetsOnDone"].bool(false)
            } else
                renderer.eventPos(e, runner.scene)?.let { at ->
                    repeat(14) {
                        smoke.add(
                            Puff(
                                at.x.toFloat() + Random.nextFloat() * 2 - 1,
                                at.y.toFloat(),
                                Random.nextFloat() * 3 - 1.5f,
                                -3f - Random.nextFloat() * 4,
                                0f,
                                1.3f + Random.nextFloat(),
                            )
                        )
                    }
                }
        }
        runner.pendingEvents.clear()
        if (runner.messageSeq != lastSeq) {
            lastSeq = runner.messageSeq
            reactionAt = time
        }
        if (runner.stepIndex != lastLabelStep) {
            lastLabelStep = runner.stepIndex
            if (runner.currentStep?.namesOn == true) namesOn = true
            hintText = ""
            hintOpen = false
        }
        refocus()
        if (runner.completed) {
            val left = partsOut()
            if (!tidyNeeded && left > 0 && !tidyDone) tidyNeeded = true
            if (tidyNeeded && left == 0 && !tidyDone) {
                tidyDone = true
                runner.tell(
                    "Bench tidy. Everything is back where the next person will look for it.",
                    "good",
                )
            }
        }
        ui = snapshot()
        frame++
    }

    /**
     * Parts that came out of the cabinet and are not back in it, plus anything left lying on the
     * bench.
     */
    private fun partsOut(): Int =
        runner.scene.parts.count { p ->
            !p.fixed &&
                p.type != "meter" &&
                ((runner.startedInTray(p.id) && !p.inTray) || p.loose())
        }

    private fun snapshot(): LabUi {
        val step = runner.currentStep
        val reacting = time - reactionAt < 5f && runner.message.isNotEmpty()
        val pose =
            when {
                runner.completed -> "cheer"
                reacting && runner.messageKind == "bad" -> "alarm"
                reacting && runner.messageKind == "good" -> "cheer"
                hintOpen -> "thinking"
                step?.kind == "say" || step?.kind == "predict" -> "calm"
                else -> "point"
            }
        return LabUi(
            step = runner.stepIndex,
            totalSteps = lab.steps.size.coerceAtLeast(1),
            completed = runner.completed,
            stars = runner.stars,
            mistakes = runner.mistakes,
            destroyed = runner.destroyed,
            text = if (runner.completed) lab.whatIf.ifEmpty { lab.learned } else runner.instruction,
            // A prediction keeps its question and options on screen after it is answered, locked,
            // so the
            // learner can see what they chose next to the explanation.
            options = step?.takeIf { it.kind == "predict" }?.options.orEmpty(),
            chosen =
                if (step?.kind == "predict") runner.predictionChoice(runner.stepIndex) else null,
            answer = step?.answer ?: -1,
            canContinue =
                !runner.completed &&
                    (step?.kind == "say" || (step?.kind == "predict" && runner.predictionAnswered)),
            feedback = if (reacting) runner.message else "",
            feedbackKind = runner.messageKind,
            pose = pose,
            recover = runner.recoverOptions().map { it.button },
            facts = runner.facts,
            goalMet = runner.completed,
            checks = step?.checks.orEmpty(),
            testedChecks = runner.testedSockets,
            liveChecks = runner.liveSockets,
            tidyLeft = if (runner.completed && tidyNeeded) partsOut() else -1,
        )
    }

    // ---- Events from the screen --------------------------------------------------------------

    fun place(partId: String, anchor: String): Boolean {
        touched = true
        return runner.place(partId, anchor).also { refresh() }
    }

    fun setPin(partId: String, pin: String, socket: String?): Boolean {
        touched = true
        return runner.setPin(partId, pin, socket).also { refresh() }
    }

    fun rest(partId: String, at: Map<String, com.wanadolabs.core.scene.PointMm>): Boolean {
        touched = true
        return runner.rest(partId, at).also { refresh() }
    }

    fun notice(text: String, kind: String) {
        runner.tell(text, kind)
        refresh()
    }

    fun toTray(partId: String) {
        touched = true
        runner.toTray(partId)
        if (selected == partId) {
            selected = null
            detailOpen = false
            spotlightPart = null
        }
        refresh()
    }

    fun act(partId: String, action: ActionKind, value: Double = 1.0) {
        touched = true
        runner.act(partId, action, value)
        refresh()
    }

    fun answer(step: Int, option: Int) {
        touched = true
        if (runner.stepIndex == step) runner.answer(option)
        refresh()
    }

    fun pick(target: String) {
        touched = true
        runner.pick(target)
        refresh()
    }

    fun recover(index: Int) {
        runner.recoverOptions().getOrNull(index)?.let { runner.recover(it) }
        refresh()
    }

    fun toggleHint() {
        hintOpen = !hintOpen
        if (hintOpen && hintText.isEmpty()) hintText = runner.hint()
        refresh()
    }

    val hasAnotherHint
        get() = runner.hintsUsedForCurrentStep() < runner.hintsForCurrentStep().size

    val hintsUsed
        get() = runner.hintsUsedForCurrentStep()

    val hintCount
        get() = runner.hintsForCurrentStep().size

    fun anotherHint() {
        if (hintOpen && hasAnotherHint) hintText = runner.hint()
        refresh()
    }

    fun tapSocket(socket: String) {
        val live = runner.tapSocket(socket)
        if (live != null) flashes.add(Flash(socket, live, time))
        refresh()
    }

    fun continueStep(expected: Int) {
        if (runner.stepIndex == expected) runner.next()
        refresh()
    }

    /**
     * Opens a part's spotlight: the bench zooms in on the part and leaves room beside it (or below
     * it on a tall screen) for the description, which LabScreen draws over a dimmed bench.
     */
    fun openPartDetails() {
        if (selectedText?.long?.isNotEmpty() != true) return
        detailOpen = true
        val r = selectedScreenRect ?: return
        val a = camera.toMm(r.topLeft)
        val b = camera.toMm(r.bottomRight)
        val w = (b.x - a.x).coerceAtLeast(4.0)
        val h = (b.y - a.y).coerceAtLeast(4.0)
        val part = RectMm(a.x - w * .12, a.y - h * .12, w * 1.24, h * 1.24)
        spotlightPart = part
        // Mark this step as already framed, so the per-frame step refocus doesn't pull the camera
        // away.
        entryOverview = false
        lastFocusKey = "${runner.stepIndex}/${runner.completed}"
        refitDetail(snap = Motion.reduced)
    }

    /** Rebuild the inspection framing from bench coordinates for the current viewport. */
    private fun refitDetail(snap: Boolean) {
        val part = spotlightPart ?: return
        spotlightBeside = viewW > viewH * 1.05f
        if (spotlightBeside)
            camera.fitInto(
                part,
                viewLeft,
                viewTop,
                viewW * .48f,
                viewH,
                pad,
                snap || Motion.reduced,
            )
        else
            camera.fitInto(
                part,
                viewLeft,
                viewTop,
                viewW,
                viewH * .48f,
                pad,
                snap || Motion.reduced,
            )
    }

    /** Selects a part (or "breadboard") to have it explained, or clears the selection with null. */
    fun select(id: String?) {
        selected = if (id == selected) null else id
        if (selected == null) {
            detailOpen = false
            spotlightPart = null
        }
        refresh()
    }

    /**
     * Closes the description but stays zoomed in; the top bar's zoom-out button returns to the
     * whole bench.
     */
    fun closeDetail() {
        detailOpen = false
        spotlightPart = null
        refresh()
    }

    fun toggleNames() {
        namesOn = !namesOn
        progress.namesOn = namesOn
        refresh()
    }

    val pickHighlight: String
        get() =
            runner.currentStep
                ?.takeIf { it.kind == "pick" }
                ?.rounds
                ?.getOrNull(runner.roundIndex)
                ?.highlight ?: ""

    val selectedText: PartText?
        get() = selected?.let { id -> runner.scene.part(id)?.type ?: id }?.let { partTexts[it] }
}
