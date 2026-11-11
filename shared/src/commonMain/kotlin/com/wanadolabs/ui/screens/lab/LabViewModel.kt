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
    var time = 0f; private set

    private var lastSeq = 0
    private var reactionAt = -100f
    private var lastFocusKey = ""
    private var viewW = 0f; private var viewH = 0f; private var pad = 0f
    private var recorded = false

    init { restart() }

    fun restart() {
        runner.start()
        selected = null; detailOpen = false; showNets = false; resultDismissed = false; recorded = false
        smoke.clear(); flashes.clear()
        lastSeq = runner.messageSeq; reactionAt = -100f; lastFocusKey = ""
        namesOn = progress.namesOn || (runner.currentStep?.namesOn ?: false)
        refresh()
    }

    fun setViewport(width: Float, height: Float, padding: Float) {
        if (width == viewW && height == viewH) return
        viewW = width; viewH = height; pad = padding
        camera.ox = width / 2; camera.oy = height / 2
        lastFocusKey = ""
        refocus(snap = true)
    }

    private fun focusRect(): RectMm = when {
        runner.completed -> lab.overview
        else -> runner.currentStep?.focus ?: lab.overview
    } ?: renderer.workspaceBounds

    private fun refocus(snap: Boolean = false) {
        val key = "${runner.stepIndex}/${runner.completed}"
        if (key == lastFocusKey || viewW <= 0f) return
        lastFocusKey = key
        camera.fit(focusRect(), viewW, viewH, pad, snap)
    }

    fun resetView() { lastFocusKey = ""; refocus() }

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
                text = runner.message
                pose = when (runner.messageKind) { "bad" -> if (runner.facts.values.any { it == "BURNED" }) "burned" else "alarm"; "good" -> "cheer"; else -> "calm" }
            }
            else -> {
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
