package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.json.bool
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.scene.RectMm
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.PartText
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.theme.Motion
import kotlin.random.Random

class Puff(var x: Float, var y: Float, val vx: Float, val vy: Float, var life: Float, val max: Float)
class Flash(val socket: String, val live: Boolean, val at: Float)

/** Everything the lab screen shows that is not drawn on the bench itself. Compared by value, so unchanged frames cost nothing. */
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
    val pose: String = "point",
    val recover: List<String> = emptyList(),
    val facts: Map<String, Any> = emptyMap(),
    val goalMet: Boolean = false
)

data class CoachPrompt(val title: String, val text: String, val pose: String, val action: String)

/** State holder for one lab. Screens send it events; it drives the LabRunner and exposes what to show. */
class LabViewModel(
    val info: LabInfo,
    val lab: LabSpec,
    val field: Field,
    val renderer: FieldRenderer,
    reactions: Map<String, String>,
    val partTexts: Map<String, PartText>,
    val images: Map<String, ImageBitmap?>,
    private val progress: ProgressRepository
) {
    val runner = LabRunner(lab, field, reactions)
    val camera = Camera()
    val smoke = ArrayList<Puff>()
    val flashes = ArrayList<Flash>()

    /** Read inside the bench's draw block so it redraws every frame without recomposing anything else. */
    var frame by mutableStateOf(0); private set
    var ui by mutableStateOf(LabUi()); private set
    var selected by mutableStateOf<String?>(null); private set
    var detailOpen by mutableStateOf(false); private set
    var namesOn by mutableStateOf(false); private set
    var showNets by mutableStateOf(false); private set
    var resultDismissed by mutableStateOf(false)
    var coachStep by mutableStateOf(0); private set
    var warningFeedback by mutableStateOf(0); private set
    var hintText by mutableStateOf(""); private set
    var hintOpen by mutableStateOf(false); private set
    private var puffPuffDismissed by mutableStateOf(false)
    var time = 0f; private set

    private var lastSeq = 0
    private var reactionAt = -100f
    private var lastFocusKey = ""
    private var lastLabelStep = -1
    private var viewW = 0f; private var viewH = 0f; private var viewLeft = 0f; private var viewTop = 0f; private var pad = 0f
    private var recorded = false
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
                lab.instrument?.type == "multimeter" && !progress.hasSeenCoach("instrument-multimeter") -> startCoach("instrument-multimeter", listOf(
                    CoachPrompt("Use the multimeter", "Tap its dial to choose a mode, then connect the probes. The reading appears on the meter itself.", "focus", "Back to the bench")
                ))
                lab.instrument != null && !progress.hasSeenCoach("instrument-${lab.instrument.type}") -> startCoach("instrument-${lab.instrument.type}", listOf(
                    CoachPrompt("Check your readings", "Tap the readout above the bench to see the simulated measurements.", "focus", "Back to the bench")
                ))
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
        selected = null; detailOpen = false; showNets = false; resultDismissed = false; recorded = false
        hintText = ""; hintOpen = false
        smoke.clear(); flashes.clear()
        lastSeq = runner.messageSeq; reactionAt = -100f; lastFocusKey = ""
        lastLabelStep = -1
        entryOverview = true
        namesOn = progress.namesOn || (runner.currentStep?.namesOn ?: false)
        refresh()
    }

    /** Where the selected part sits on screen this frame, in bench pixels. BenchView sets it while drawing. */
    var selectedScreenRect: androidx.compose.ui.geometry.Rect? = null
    /** True while the camera is zoomed well in past the whole-bench view, so the top bar offers to zoom out. */
    var zoomedIn by mutableStateOf(false); private set
    /** For a part's spotlight: true puts the part on the left and its description on the right, false part above, text below. */
    var spotlightBeside by mutableStateOf(true); private set
    private var overviewScale = 0f

    private fun noteOverviewScale() {
        val r = lab.overview ?: renderer.workspaceBounds
        if (viewW > 0f && viewH > 0f) overviewScale = minOf((viewW - 2 * pad) / r.w.toFloat(), (viewH - 2 * pad) / r.h.toFloat())
    }

    /** The clear part of the full-screen bench, in pixels: [left]/[top] skip the safe area and the top bar. */
    fun setViewport(width: Float, height: Float, padding: Float, left: Float, top: Float = 0f) {
        if (width == viewW && height == viewH && left == viewLeft && top == viewTop) return
        viewW = width; viewH = height; viewLeft = left; viewTop = top; pad = padding
        camera.ox = left + width / 2; camera.oy = top + height / 2
        noteOverviewScale()
        lastFocusKey = ""
        if (entryOverview) {
            camera.fit(lab.overview ?: renderer.workspaceBounds, viewW, viewH, pad, snap = true)
            lastFocusKey = "overview"
        } else refocus(snap = true)
    }

    private fun focusRect(): RectMm = when {
        runner.completed -> lab.overview
        else -> runner.currentStep?.focus ?: lab.overview
    } ?: renderer.workspaceBounds

    private fun refocus(snap: Boolean = false) {
        if (entryOverview) return
        val key = "${runner.stepIndex}/${runner.completed}"
        if (key == lastFocusKey || viewW <= 0f) return
        lastFocusKey = key
        camera.fit(focusRect(), viewW, viewH, pad, snap || Motion.reduced)
    }

    fun focusTask() { entryOverview = false; lastFocusKey = ""; refocus() }
    fun showOverview() {
        detailOpen = false
        entryOverview = true
        if (viewW > 0f) camera.fit(lab.overview ?: renderer.workspaceBounds, viewW, viewH, pad, snap = Motion.reduced)
        lastFocusKey = "overview"
    }

    val puffPuffOn: Boolean get() = progress.puffPuffOn && !puffPuffDismissed
    val hapticsOn: Boolean get() = progress.hapticsOn
    val coach: CoachPrompt? get() = if (puffPuffOn && progress.walkthroughsOn) coachScript.getOrNull(coachStep - 1) else null

    fun advanceCoach() {
        if (coachStep < coachScript.size) { coachStep++; return }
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
    fun togglePuffPuffForLab() { puffPuffDismissed = !puffPuffDismissed; refresh() }

    fun tick(dtSec: Float) {
        time += dtSec
        if (!detailOpen) runner.tick(dtSec * 1000.0)
        camera.step(dtSec)
        val zoomed = overviewScale > 0f && camera.targetScale > overviewScale * 1.25f
        if (zoomed != zoomedIn) zoomedIn = zoomed
        val it = smoke.iterator()
        while (it.hasNext()) { val p = it.next(); p.life += dtSec; p.x += p.vx * dtSec; p.y += p.vy * dtSec; if (p.life >= p.max) it.remove() }
        flashes.removeAll { time - it.at > 0.9f }
        refresh()
    }

    private fun refresh() {
        if (runner.facts["circuit.status"] == "SHORT" && ui.facts["circuit.status"] != "SHORT") warningFeedback++
        for (e in runner.pendingEvents) {
            if (e == "fuse.blown" || e.endsWith(".burned")) warningFeedback++
            if (e == "lab.completed") {
                if (!recorded) { progress.record(info.id, runner.stars); recorded = true }
                showNets = lab.raw["showNetsOnDone"].bool(false)
            } else renderer.eventPos(e, runner.scene)?.let { at ->
                repeat(14) { smoke.add(Puff(at.x.toFloat() + Random.nextFloat() * 2 - 1, at.y.toFloat(), Random.nextFloat() * 3 - 1.5f, -3f - Random.nextFloat() * 4, 0f, 1.3f + Random.nextFloat())) }
            }
        }
        runner.pendingEvents.clear()
        if (runner.messageSeq != lastSeq) { lastSeq = runner.messageSeq; reactionAt = time }
        if (runner.stepIndex != lastLabelStep) {
            lastLabelStep = runner.stepIndex
            if (runner.currentStep?.namesOn == true) namesOn = true
            hintText = ""
            hintOpen = false
        }
        refocus()
        ui = snapshot()
        frame++
    }

    private fun snapshot(): LabUi {
        val step = runner.currentStep
        val reacting = time - reactionAt < 5f && runner.message.isNotEmpty()
        val pose = when {
            runner.completed -> "cheer"
            reacting && runner.messageKind == "bad" -> "alarm"
            reacting && runner.messageKind == "good" -> "cheer"
            hintOpen -> "thinking"
            step?.kind == "say" || step?.kind == "predict" -> "calm"
            else -> "point"
        }
        return LabUi(
            step = runner.stepIndex, totalSteps = lab.steps.size + 1, completed = runner.completed,
            stars = runner.stars, mistakes = runner.mistakes, destroyed = runner.destroyed,
            text = if (runner.completed) lab.whatIf.ifEmpty { lab.learned } else runner.instruction,
            options = step?.takeIf { it.kind == "predict" }?.options.orEmpty(),
            canContinue = !runner.completed && step?.kind == "say",
            feedback = if (reacting) runner.message else "", pose = pose,
            recover = runner.recoverOptions().map { it.button }, facts = runner.facts, goalMet = runner.completed
        )
    }

    // ---- Events from the screen --------------------------------------------------------------

    fun place(partId: String, anchor: String): Boolean = runner.place(partId, anchor).also { refresh() }
    fun setPin(partId: String, pin: String, socket: String?): Boolean = runner.setPin(partId, pin, socket).also { refresh() }
    fun toTray(partId: String) { runner.toTray(partId); if (selected == partId) selected = null; refresh() }
    fun act(partId: String, action: ActionKind, value: Double = 1.0) { runner.act(partId, action, value); refresh() }
    fun answer(step: Int, option: Int) { if (runner.stepIndex == step) runner.answer(option); refresh() }
    fun pick(target: String) { runner.pick(target); refresh() }
    fun recover(index: Int) { runner.recoverOptions().getOrNull(index)?.let { runner.recover(it) }; refresh() }
    fun toggleHint() {
        hintOpen = !hintOpen
        if (hintOpen && hintText.isEmpty()) hintText = runner.hint()
        refresh()
    }

    val hasAnotherHint get() = runner.hintsUsed < lab.hints.size
    fun anotherHint() { if (hintOpen && hasAnotherHint) hintText = runner.hint(); refresh() }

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
     * Opens a part's spotlight: the bench zooms in on the part and leaves room beside it (or below it on a
     * tall screen) for the description, which LabScreen draws over a dimmed bench.
     */
    fun openPartDetails() {
        if (selectedText?.long?.isNotEmpty() != true) return
        detailOpen = true
        val r = selectedScreenRect ?: return
        val a = camera.toMm(r.topLeft); val b = camera.toMm(r.bottomRight)
        val w = (b.x - a.x).coerceAtLeast(4.0); val h = (b.y - a.y).coerceAtLeast(4.0)
        val part = RectMm(a.x - w * .12, a.y - h * .12, w * 1.24, h * 1.24)
        spotlightBeside = viewW > viewH * 1.05f
        // Mark this step as already framed, so the per-frame step refocus doesn't pull the camera away.
        entryOverview = false; lastFocusKey = "${runner.stepIndex}/${runner.completed}"
        if (spotlightBeside) camera.fitInto(part, viewLeft, viewTop, viewW * .48f, viewH, pad, Motion.reduced)
        else camera.fitInto(part, viewLeft, viewTop, viewW, viewH * .48f, pad, Motion.reduced)
    }

    /** Selects a part (or "breadboard") to have it explained, or clears the selection with null. */
    fun select(id: String?) {
        selected = if (id == selected) null else id
        if (selected == null) detailOpen = false
        refresh()
    }

    /** Closes the description but stays zoomed in; the top bar's zoom-out button returns to the whole bench. */
    fun closeDetail() { detailOpen = false; refresh() }

    fun toggleNames() { namesOn = !namesOn; progress.namesOn = namesOn; refresh() }

    val pickHighlight: String get() = runner.currentStep?.takeIf { it.kind == "pick" }?.rounds?.getOrNull(runner.roundIndex)?.highlight ?: ""
    val selectedText: PartText? get() = selected?.let { id -> runner.scene.part(id)?.type ?: id }?.let { partTexts[it] }
}
