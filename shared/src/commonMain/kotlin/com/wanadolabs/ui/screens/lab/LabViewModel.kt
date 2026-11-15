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
import kotlin.random.Random

class Puff(var x: Float, var y: Float, val vx: Float, val vy: Float, var life: Float, val max: Float)
class Flash(val socket: String, val live: Boolean, val at: Float)

/** Everything the lab screen shows that is not drawn on the bench itself. Compared by value, so unchanged frames cost nothing. */
data class LabUi(
    val step: Int = 0,
    val pips: List<String> = emptyList(),
    val completed: Boolean = false,
    val stars: Int = 0,
    val mistakes: Int = 0,
    val destroyed: Int = 0,
    val title: String = "",
    val text: String = "",
    val options: List<String> = emptyList(),
    val action: String = "",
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
    private var puffPuffDismissed by mutableStateOf(false)
    var time = 0f; private set

    private var lastSeq = 0
    private var reactionAt = -100f
    private var lastFocusKey = ""
    private var viewW = 0f; private var viewH = 0f; private var pad = 0f
    private var recorded = false
    private var entryOverview = true
    private var coachKey = ""
    private var coachScript: List<CoachPrompt> = emptyList()

    init {
        restart()
        if (progress.puffPuffOn && progress.walkthroughsOn) {
            when {
                !progress.hasSeenCoach("bench-basics") -> startCoach("bench-basics", listOf(
                    CoachPrompt("Puff-Puff says hello", "Hi! Puff-Puff is Puff-Puff, your workshop guide. Puff-Puff will help you build, test, and fix things.", "wave", "Show Puff-Puff the bench"),
                    CoachPrompt("Your workbench", "Parts live in the dark tray. Puff-Puff sees you can drag one onto the board, then drag it back when you want to remove it.", "point", "How does the view move?"),
                    CoachPrompt("Look closer when you need to", "Pinch to zoom and use two fingers to move around. Puff-Puff will highlight the next place to work, but you are always free to explore.", "focus", "Start this lab")
                ))
                lab.instrument != null && !progress.hasSeenCoach("instrument-${lab.instrument.type}") -> startCoach("instrument-${lab.instrument.type}", listOf(
                    CoachPrompt("A new workshop tool", "Puff-Puff brought a ${lab.instrument.label.ifBlank { lab.instrument.type }}. Its live reading stays in the tool rail so your hands can stay on the bench.", "focus", "Use the tool")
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
        smoke.clear(); flashes.clear()
        lastSeq = runner.messageSeq; reactionAt = -100f; lastFocusKey = ""
        entryOverview = true
        namesOn = progress.namesOn || (runner.currentStep?.namesOn ?: false)
        refresh()
    }

    fun setViewport(width: Float, height: Float, padding: Float) {
        if (width == viewW && height == viewH) return
        viewW = width; viewH = height; pad = padding
        camera.ox = width / 2; camera.oy = height / 2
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
        camera.fit(focusRect(), viewW, viewH, pad, snap)
    }

    fun focusTask() { entryOverview = false; lastFocusKey = ""; refocus() }
    fun showOverview() {
        entryOverview = true
        if (viewW > 0f) camera.fit(lab.overview ?: renderer.workspaceBounds, viewW, viewH, pad)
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
        val it = smoke.iterator()
        while (it.hasNext()) { val p = it.next(); p.life += dtSec; p.x += p.vx * dtSec; p.y += p.vy * dtSec; if (p.life >= p.max) it.remove() }
        flashes.removeAll { time - it.at > 0.9f }
        refresh()
    }

    private fun refresh() {
        for (e in runner.pendingEvents) {
            if (e == "lab.completed") {
                if (!recorded) { progress.record(info.id, runner.stars); recorded = true }
                showNets = lab.raw["showNetsOnDone"].bool(false)
            } else renderer.eventPos(e, runner.scene)?.let { at ->
                repeat(14) { smoke.add(Puff(at.x.toFloat() + Random.nextFloat() * 2 - 1, at.y.toFloat(), Random.nextFloat() * 3 - 1.5f, -3f - Random.nextFloat() * 4, 0f, 1.3f + Random.nextFloat())) }
            }
        }
        runner.pendingEvents.clear()
        if (runner.messageSeq != lastSeq) { lastSeq = runner.messageSeq; reactionAt = time }
        if (runner.currentStep?.namesOn == true) namesOn = true
        refocus()
        ui = snapshot()
        frame++
    }

    private fun snapshot(): LabUi {
        val step = runner.currentStep
        val reacting = time - reactionAt < 5f && runner.message.isNotEmpty()
        val sel = selected?.let { id -> runner.scene.part(id)?.type ?: id }?.let { partTexts[it] }
        var title = ""; var text: String; var options = emptyList<String>(); var action = ""; var pose: String
        when {
            sel != null -> { title = sel.name; text = sel.short; action = if (sel.long.isNotEmpty()) "Tell me more" else ""; pose = "calm" }
            runner.completed -> { text = if (reacting) runner.message else lab.whatIf.ifEmpty { lab.learned }; pose = "cheer" }
            reacting -> {
                title = "PUFF-PUFF NOTICES"
                text = runner.message
                pose = when (runner.messageKind) { "bad" -> if (runner.facts.values.any { it == "BURNED" }) "burned" else "alarm"; "good" -> "cheer"; else -> "calm" }
            }
            else -> {
                title = "YOUR NEXT MOVE"
                text = runner.instruction
                pose = if (runner.stepIndex == 0 && step?.kind == "say") "focus" else if (step?.kind == "predict") "calm" else "point"
            }
        }
        if (sel == null && !reacting && !runner.completed) when (step?.kind) {
            "predict" -> options = step!!.options
            "say" -> action = "Continue"
        }
        return LabUi(
            step = runner.stepIndex, pips = lab.steps.map { it.label } + lab.goalLabel, completed = runner.completed,
            stars = runner.stars, mistakes = runner.mistakes, destroyed = runner.destroyed,
            title = title, text = text, options = options, action = action, pose = pose,
            recover = runner.recoverOptions().map { it.button }, facts = runner.facts, goalMet = runner.completed
        )
    }

    // ---- Events from the screen --------------------------------------------------------------

    fun place(partId: String, anchor: String): Boolean = runner.place(partId, anchor).also { refresh() }
    fun setPin(partId: String, pin: String, socket: String?): Boolean = runner.setPin(partId, pin, socket).also { refresh() }
    fun toTray(partId: String) { runner.toTray(partId); if (selected == partId) selected = null; refresh() }
    fun act(partId: String, action: ActionKind, value: Double = 1.0) { runner.act(partId, action, value); refresh() }
    fun answer(option: Int) { runner.answer(option); refresh() }
    fun pick(target: String) { runner.pick(target); refresh() }
    fun recover(index: Int) { runner.recoverOptions().getOrNull(index)?.let { runner.recover(it) }; refresh() }
    fun hint() { select(null); runner.hint(); refresh() }

    fun tapSocket(socket: String) {
        val live = runner.tapSocket(socket)
        if (live != null) flashes.add(Flash(socket, live, time))
        refresh()
    }

    fun bubbleAction() {
        when {
            selected != null -> detailOpen = true
            runner.currentStep?.kind == "say" -> runner.next()
        }
        refresh()
    }

    /** Selects a part (or "breadboard") to have it explained, or clears the selection with null. */
    fun select(id: String?) {
        selected = if (id == selected) null else id
        if (selected == null) detailOpen = false
        refresh()
    }

    fun closeDetail() { detailOpen = false; refresh() }

    fun toggleNames() { namesOn = !namesOn; progress.namesOn = namesOn; refresh() }

    val pickHighlight: String get() = runner.currentStep?.takeIf { it.kind == "pick" }?.rounds?.getOrNull(runner.roundIndex)?.highlight ?: ""
    val selectedText: PartText? get() = selected?.let { id -> runner.scene.part(id)?.type ?: id }?.let { partTexts[it] }
}
