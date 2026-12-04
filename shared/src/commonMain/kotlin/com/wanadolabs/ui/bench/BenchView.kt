package com.wanadolabs.ui.bench

import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.ui.unit.sp
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.screens.lab.LabViewModel
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Fonts
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.cos
import kotlin.math.sin

/** One part as it appears right now: where each connector is on screen, at what scale, and its outline. */
class PartView(val part: Part, val pins: Map<String, Offset>, val s: Float, val inTray: Boolean, val bounds: Rect)

private sealed interface Grab {
    class Whole(val part: Part, val anchorPin: String, val anchorOffset: Offset, val fromTray: Boolean) : Grab
    class Pin(val part: Part, val pin: String, val fromTray: Boolean) : Grab
    class Turn(val part: Part, val start: Double) : Grab
    class Press(val part: Part) : Grab
    class Fixed(val part: Part) : Grab
    object Pan : Grab
    object TrayPan : Grab
    /** The rack itself, carried by its handle to another edge of the bench. */
    object TrayMove : Grab
}

private class DragState {
    var grab: Grab? = null
    var pos = Offset.Zero
    var moved = false
    var touch = false
    var candidate: String? = null
    var candidatePins: Collection<String> = emptyList()
    var trayScroll = 0f
    var trayScrollAtDown = 0f
    var trayScrolling = false
    var trayPrimed = false
    /** While the rack is carried: the edge it would dock to if let go now, and when that last changed. */
    var dockPreview: TrayDock? = null
    var dockChangedAt = -100f
    var placement: Grab? = null
    var placementStep: Int = -1
    var snap: PlacementSnap? = null
    /** Where each loose lead end is drawn, keyed "partId.pin". They chase their target so wires swing and settle. */
    val trail = HashMap<String, Offset>()
    var trailTime = -1f
}

private data class PlacementSnap(val part: Part, val sockets: List<String>, val at: Float)

/** Width of the parts rack when it runs down the right side of the bench. */
internal val TRAY_SIDE_WIDTH = 124.dp

/**
 * A phone held sideways is short and wide: there the parts rack runs down the right side so the bench
 * keeps its full height. Tablets in landscape have the height to keep it along the bottom.
 */
internal fun trayOnSide(width: Dp, height: Dp): Boolean = width > height && height < 480.dp

/** The edge of the bench the parts rack is docked to. Never the top, which belongs to the lab's top bar. */
enum class TrayDock { Bottom, Start, End }

/** The rack's edge: the one the learner chose, or else the bottom (the right on a phone held sideways). */
internal fun trayDockFor(chosen: TrayDock?, width: Dp, height: Dp): TrayDock =
    chosen ?: if (trayOnSide(width, height)) TrayDock.End else TrayDock.Bottom

/** How far the rack and its handle reach in from its edge, for overlays that must keep clear of it. */
internal fun trayReach(dock: TrayDock): Dp = if (dock == TrayDock.Bottom) Dim.tray else TRAY_SIDE_WIDTH

/**
 * Where the parts rack is and how it scrolls: along the bottom (scrolls sideways) or down the right
 * (scrolls up and down). Everything that asks "is this point in the tray?" or "where does part i sit?"
 * goes through here, so both layouts behave the same.
 */
private class Tray(val size: Size, val dock: TrayDock, val thickness: Float, val dp: Float, val lead: Float = 0f, val inset: Float = 0f) {
    // [lead]: down a side, the rack starts below the lab's top bar so none of it hides behind it.
    // [inset]: docked on the left, the rack keeps clear of the notch or rounded corner there.
    val side get() = dock != TrayDock.Bottom
    /** Space each part gets along the rack. */
    val slot = if (side) 92 * dp else 102 * dp
    val length get() = if (side) size.height - lead else size.width
    /** The part of the canvas the bench itself can use. */
    val work get() = if (side) Size(size.width - thickness, size.height) else Size(size.width, size.height - thickness)
    /** How far a point is in from the rack's edge of the bench. */
    fun depth(p: Offset) = when (dock) { TrayDock.Bottom -> size.height - p.y; TrayDock.End -> size.width - p.x; TrayDock.Start -> p.x - inset }
    fun contains(p: Offset) = depth(p) <= thickness
    /** Bench space the rack takes at the left, which the camera's framing must skip. */
    val workStart get() = if (dock == TrayDock.Start) thickness else 0f
    fun along(p: Offset) = if (side) p.y - lead else p.x
    fun cross(p: Offset) = if (side) p.x else p.y
    /** True when a drag that started in the rack is moving along it, so it scrolls the rack. */
    fun isScroll(pos: Offset, down: Offset) = contains(pos) && abs(along(pos) - along(down)) > abs(cross(pos) - cross(down))
    fun maxScroll(count: Int) = max(0f, count * slot - (length - 32 * dp))
    fun scrolled(atDown: Float, pos: Offset, down: Offset, count: Int) = (atDown - (along(pos) - along(down))).coerceIn(0f, maxScroll(count))
    fun rackLength(count: Int) = min(length - 24 * dp, max(112 * dp, count * slot + 24 * dp + if (side) 22 * dp else 0f))
    fun rackDepth(count: Int) = if (count == 0) (if (side) 84 else 38) * dp else thickness - 9 * dp
    fun canDrop(p: Offset, count: Int): Boolean =
        depth(p) <= rackDepth(count) + 6 * dp && abs(along(p) - length / 2) <= rackLength(count) / 2
    /** The rack's top-left corner and size as drawn. */
    fun rackOrigin(count: Int): Offset {
        val d = rackDepth(count); val l = rackLength(count)
        return when (dock) {
            TrayDock.Bottom -> Offset((size.width - l) / 2, size.height - d - 6 * dp)
            TrayDock.End -> Offset(size.width - d - 6 * dp, lead + (length - l) / 2)
            TrayDock.Start -> Offset(inset + 6 * dp, lead + (length - l) / 2)
        }
    }
    /** The handle on the rack's inner edge, by which it is carried to another edge. */
    fun grip(count: Int): Offset {
        val o = rackOrigin(count); val d = rackDepth(count); val l = rackLength(count)
        return when (dock) {
            TrayDock.Bottom -> Offset(o.x + l / 2, o.y - 4 * dp)
            TrayDock.End -> Offset(o.x - 4 * dp, o.y + l / 2)
            TrayDock.Start -> Offset(o.x + d + 4 * dp, o.y + l / 2)
        }
    }
    fun onGrip(p: Offset, count: Int): Boolean {
        val g = grip(count); val dx = abs(p.x - g.x); val dy = abs(p.y - g.y)
        return if (side) dx <= 18 * dp && dy <= 32 * dp else dx <= 32 * dp && dy <= 18 * dp
    }
    /** Which compartment a point over the rack is in (the nearest one when it is between two). */
    fun slotAt(p: Offset, count: Int, scroll: Float): Int {
        val content = slot * count
        val start = if (content <= length - 32 * dp) (length - content) / 2 else 16 * dp - scroll
        return kotlin.math.floor((along(p) - start) / slot).toInt().coerceIn(0, max(0, count - 1))
    }
    fun slotCenter(i: Int, count: Int, scroll: Float): Offset {
        val content = slot * count
        val start = if (content <= length - 32 * dp) (length - content) / 2 else 16 * dp - scroll
        val a = start + slot * (i + 0.5f)
        return when (dock) {
            TrayDock.Bottom -> Offset(a, size.height - thickness / 2 - 4 * dp)
            TrayDock.End -> Offset(size.width - thickness / 2, lead + a - 4 * dp)
            TrayDock.Start -> Offset(inset + thickness / 2, lead + a - 4 * dp)
        }
    }
}

/**
 * The workbench: draws the scene and turns touches into lab actions. It works for any field; the field's
 * renderer supplies the drawing and layout, and the LabViewModel carries out the actions.
 */
@Composable
fun BenchView(
    vm: LabViewModel, modifier: Modifier = Modifier, reserveGuideSpace: Boolean = false, sideGuideWidth: Dp = 0.dp,
    safe: androidx.compose.foundation.layout.PaddingValues = androidx.compose.foundation.layout.PaddingValues(0.dp),
    topReserved: Dp = 0.dp
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val drag = remember(vm) { DragState() }
    val dp = density.density
    val trayPx = with(density) { Dim.tray.toPx() }
    val sidePx = with(density) { TRAY_SIDE_WIDTH.toPx() }

    // The bench fills the whole screen so parts can be dragged right to its edges, under the notch and
    // home indicator. Only the rack and the camera's framing stay inside the safe area.
    val startPx = with(density) { safe.calculateStartPadding(androidx.compose.ui.unit.LayoutDirection.Ltr).toPx() }
    val endPx = with(density) { safe.calculateEndPadding(androidx.compose.ui.unit.LayoutDirection.Ltr).toPx() }
    val bottomPx = with(density) { safe.calculateBottomPadding().toPx() }
    val topPx = with(density) { maxOf(topReserved, safe.calculateTopPadding()).toPx() }
    // The touch handler below lives as long as the lab, so it reads the insets through this, not the
    // values from the first frame: a stale top inset put the rack's touch targets far from where it is drawn.
    val insets = androidx.compose.runtime.rememberUpdatedState(floatArrayOf(endPx, bottomPx, topPx, startPx))
    fun tray(size: Size): Tray {
        val (end, bottom, top, start) = insets.value
        val inner = Size(size.width - end, size.height - bottom)
        // While the rack is being carried it is drawn, and answers touches, at the edge it would dock to.
        val dock = drag.dockPreview.takeIf { drag.grab === Grab.TrayMove } ?: trayDockFor(vm.trayDock, (inner.width / dp).dp, (inner.height / dp).dp)
        val side = dock != TrayDock.Bottom
        return Tray(inner, dock, if (side) sidePx else trayPx, dp, lead = if (side) top else 0f, inset = if (dock == TrayDock.Start) start else 0f)
    }
    fun trayCount() = homes(vm).size
    fun views(size: Size): List<PartView> = buildViews(vm, tray(size), dp, drag)

    fun commit(grab: Grab, socket: String) {
        val snap = commitPlacement(vm, grab, socket) ?: return
        drag.snap = snap
        drag.placement = null
        if (vm.selected != null) vm.select(null)
        if (vm.hapticsOn && !vm.ui.completed) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    // Re-frame when the reserved top area or insets change, not only when the canvas is resized.
    var canvasSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    androidx.compose.runtime.LaunchedEffect(canvasSize, topPx, startPx, endPx, bottomPx, reserveGuideSpace, sideGuideWidth, vm.trayDock) {
        if (canvasSize.width == 0) return@LaunchedEffect
        val t = tray(Size(canvasSize.width.toFloat(), canvasSize.height.toFloat()))
        val work = t.work
        val guideSpace = if (reserveGuideSpace && !t.side) min(work.height * .26f, 124 * dp) else 0f
        // The guide's column (sideways on a phone, or the panel on a desktop) is kept clear of the framed work.
        val sideInset = sideGuideWidth.value * dp + t.workStart
        val startInset = if (t.dock == TrayDock.Start) 0f else startPx   // a rack on the left already keeps clear of the notch
        vm.setViewport(
            (work.width - sideInset - startInset).coerceAtLeast(0f), (work.height - guideSpace - topPx).coerceAtLeast(0f),
            16 * dp, sideInset + startInset, topPx
        )
    }
    Canvas(
        modifier.fillMaxSize().clipToBounds().onSizeChanged { canvasSize = it }
            // Mouse wheel and trackpad pinch (which browsers report as a wheel) zoom around the pointer.
            .pointerInput(vm) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        val change = event.changes.firstOrNull() ?: continue
                        val dy = change.scrollDelta.y
                        if (dy != 0f && dy.isFinite()) {
                            vm.camera.zoomBy(kotlin.math.exp(-dy.coerceIn(-10f, 10f) * 0.12f), change.position)
                            change.consume()
                        }
                    }
                }
            }
            .pointerInput(vm) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val size = Size(this.size.width.toFloat(), this.size.height.toFloat())
                    val t = tray(size)
                    drag.touch = down.type == PointerType.Touch
                    drag.pos = down.position; drag.moved = false; drag.candidate = null; drag.candidatePins = emptyList(); drag.trayScrolling = false
                    val carrying = trayCount() > 0 && t.onGrip(down.position, trayCount())
                    drag.grab = if (carrying) Grab.TrayMove else hit(vm, views(size), down.position, dp)
                    if (carrying) { drag.dockPreview = t.dock; drag.dockChangedAt = -100f }
                    if (drag.grab is Grab.Pan && t.contains(down.position)) drag.grab = Grab.TrayPan
                    drag.trayScrollAtDown = drag.trayScroll
                    (drag.grab as? Grab.Press)?.let { vm.act(it.part.id, ActionKind.PRESS, 1.0) }
                    var multi = false
                    var last = down.position
                    var lifted: Pair<Grab.Pin, String>? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            multi = true
                            vm.camera.zoomBy(event.calculateZoom(), event.calculateCentroid())
                            vm.camera.panBy(event.calculatePan())
                        } else if (!multi) {
                            val pos = pressed.first().position
                            if (!drag.moved && (pos - down.position).getDistance() > 8 * dp) {
                                drag.moved = true
                                val lead = drag.grab as? Grab.Pin
                                val socket = lead?.part?.pins?.get(lead.pin)
                                if (lead != null && !lead.fromTray && socket != null && vm.setPin(lead.part.id, lead.pin, null)) {
                                    lifted = lead to socket
                                }
                            }
                            if (drag.moved) {
                                drag.pos = pos
                                when (val g = drag.grab) {
                                    is Grab.Whole -> {
                                        if (g.fromTray && t.isScroll(pos, down.position)) {
                                            drag.trayScrolling = true
                                            drag.trayScroll = t.scrolled(drag.trayScrollAtDown, pos, down.position, trayCount())
                                            last = pos
                                            continue
                                        }
                                        val near = nearestSocket(vm, pos + g.anchorOffset, 22 * dp) { vm.runner.fit(g.part.id, it) != null }
                                        drag.candidate = near
                                        drag.candidatePins = near?.let { vm.runner.fit(g.part.id, it)?.values } ?: emptyList()
                                    }
                                    is Grab.Pin -> {
                                        if (g.fromTray && t.isScroll(pos, down.position)) {
                                            drag.trayScrolling = true
                                            drag.trayScroll = t.scrolled(drag.trayScrollAtDown, pos, down.position, trayCount())
                                            last = pos
                                            continue
                                        }
                                        val near = nearestSocket(vm, pos, 24 * dp, extra = if (g.pin == "cap") listOf("BAT") else emptyList()) { vm.runner.canSetPin(g.part.id, g.pin, it) }
                                        drag.candidate = near
                                        drag.candidatePins = listOfNotNull(near)
                                    }
                                    is Grab.Turn -> vm.act(g.part.id, ActionKind.TURN, (g.start + (pos.x - down.position.x) / (150 * dp)).coerceIn(0.0, 1.0))
                                    is Grab.Pan, null -> vm.camera.panBy(pos - last)
                                    Grab.TrayPan -> drag.trayScroll = t.scrolled(drag.trayScrollAtDown, pos, down.position, trayCount())
                                    // The rack follows the finger to whichever edge it is nearest (never the top).
                                    Grab.TrayMove -> {
                                        val toLeft = pos.x; val toRight = size.width - pos.x; val toBottom = size.height - pos.y
                                        val nearest = when (minOf(toLeft, toRight, toBottom)) {
                                            toBottom -> TrayDock.Bottom; toLeft -> TrayDock.Start; else -> TrayDock.End
                                        }
                                        if (nearest != drag.dockPreview) {
                                            drag.dockPreview = nearest; drag.dockChangedAt = vm.time
                                            if (vm.hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        }
                                    }
                                    else -> {}
                                }
                            }
                            last = pos
                        }
                        event.changes.forEach { it.consume() }
                    }
                    val g = drag.grab
                    if (g === Grab.TrayMove) {
                        drag.dockPreview?.let { vm.dockTray(it) }
                        drag.grab = null; drag.dockPreview = null; drag.moved = false
                        return@awaitEachGesture
                    }
                    (g as? Grab.Press)?.let { vm.act(it.part.id, ActionKind.PRESS, 0.0) }
                    if (multi) {
                        lifted?.let { (lead, socket) -> vm.setPin(lead.part.id, lead.pin, socket) }
                    } else {
                        if (!drag.moved) {
                            val armed = drag.currentPlacement(vm)
                            val sameLead = armed is Grab.Pin && g is Grab.Pin && armed.part === g.part && armed.pin == g.pin
                            // A probe can land beside an existing lead, even when that lead's hit target is wider than the hole.
                            val probeTarget = armed is Grab.Pin && armed.part.type == "meter" && g is Grab.Pin && g.part !== armed.part
                            val socket = if (armed != null && !t.contains(down.position) &&
                                (g is Grab.Pan || g is Grab.Fixed || sameLead || probeTarget)
                            ) placementSocket(vm, armed, down.position, 25 * dp) else null
                            if (armed != null && socket != null) {
                                commit(armed, socket)
                            } else {
                                val dialClicked = tap(vm, g, down.position, t, dp)
                                if (dialClicked && vm.hapticsOn) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }
                                drag.placement = when {
                                    vm.runner.completed || vm.runner.currentStep?.kind in listOf("pick", "probe") -> null
                                    g is Grab.Whole && g.fromTray && vm.selected == g.part.id -> g
                                    g is Grab.Pin && vm.selected == g.part.id -> g
                                    else -> null
                                }
                                drag.placementStep = vm.runner.stepIndex
                            }
                        }
                        else if (!drag.trayScrolling) when (g) {
                            is Grab.Whole -> {
                                val c = drag.candidate
                                val overRack = t.canDrop(drag.pos, trayCount())
                                when {
                                    overRack && !g.fromTray -> putAway(vm, g.part, t, drag)
                                    overRack -> {}
                                    c != null -> commit(g, c)
                                    // Nowhere to plug in: it is put down on the bench where it was let go.
                                    else -> restWhole(vm, g, drag.pos)
                                }
                            }
                            is Grab.Pin -> {
                                val c = drag.candidate
                                val overRack = t.canDrop(drag.pos, trayCount())
                                when {
                                    overRack && !g.fromTray && g.part.type != "meter" -> {
                                        if (!putAway(vm, g.part, t, drag)) lifted?.let { (lead, socket) -> vm.setPin(lead.part.id, lead.pin, socket) }
                                    }
                                    overRack || t.contains(drag.pos) -> lifted?.let { (lead, socket) -> vm.setPin(lead.part.id, lead.pin, socket) }
                                    c != null -> commit(g, c)
                                    else -> restLead(vm, g, drag.pos)
                                }
                            }
                            else -> {}
                        }
                    }
                    drag.grab = null; drag.candidate = null; drag.candidatePins = emptyList(); drag.moved = false; drag.trayScrolling = false
                }
            }
    ) {
        vm.frame // redraw every frame
        val cam = vm.camera
        val scene = vm.runner.scene
        val ctx = RenderCtx(vm.runner.facts, vm.images, vm.time, measurer, vm.lab.hideValues, dp)
        val all = views(size)
        // Tell the lab where the selected part is on screen, for its spotlight.
        vm.selectedScreenRect = when (val id = vm.selected) {
            null -> null
            "breadboard" -> vm.renderer.workspaceBounds.let { w -> Rect(cam.toPx(w.x, w.y), Size(w.w.toFloat() * cam.scale, w.h.toFloat() * cam.scale)) }
            else -> all.firstOrNull { it.part.id == id && !it.inTray }?.bounds
        }
        val still = Motion.reduced
        val pulse = if (still) .55f else .55f + .4f * sin(vm.time * 4f)
        val target = vm.runner.currentStep?.pointAt?.takeIf { it.isNotEmpty() && !vm.runner.completed }
            ?.takeIf { vm.field.socketPos(scene.workspace, it) != null }

        fun drawBase(camera: Camera) {
            drawMatGrid(camera)
            with(vm.renderer) {
                drawWorkspace(camera, scene, ctx)
                if (vm.showNets) drawConnections(camera, scene, ctx)
            }
        }
        drawBase(cam)

        vm.lab.card?.let { card -> with(vm.renderer) { drawCard(card, cardRect(vm, cam), vm.pickHighlight, ctx) } }
        vm.runner.currentStep?.chip?.takeIf { it.isNotEmpty() }?.let { with(vm.renderer) { drawChip(it, cam.toPx(vm.renderer.chipPos), 4f * cam.scale, ctx) } }

        val held = drag.grab.partForPlacement().takeIf { drag.moved && !drag.trayScrolling }
        val placed = all.filter { !it.inTray && it.part !== held }
        // Scene order records when a part was added; it is not a physical z-index. Rendering by a
        // field-defined layer keeps leads behind the things plugged into the same board holes.
        val renderLayers = placed.map { vm.renderer.partRenderLayer(it.part) }.distinct().sorted()
        with(vm.renderer) {
            for (layer in renderLayers) {
                for (v in placed) if (partRenderLayer(v.part) == layer) drawPart(v.part, v.pins, v.s, cam, ctx)
            }
            for (v in placed) drawEffects(v.part, v.pins, v.s, ctx)
        }

        for (f in vm.flashes) vm.field.socketPos(scene.workspace, f.socket)?.let {
            val age = (vm.time - f.at) / 0.9f
            drawCircle((if (f.live) Ink.pop else Ink.line).copy(alpha = 1f - age), (1.2f + 2.5f * age) * cam.scale, cam.toPx(it))
        }
        val highlight = vm.pickHighlight
        for (v in all) if (v.part.id == vm.selected || v.part.id == highlight) outline(v.bounds, Ink.pop, 3 * dp, 8 * dp)
        if (vm.selected == "breadboard") vm.renderer.workspaceBounds.let { b -> outline(Rect(cam.toPx(b.x, b.y), Size(b.w.toFloat() * cam.scale, b.h.toFloat() * cam.scale)), Ink.pop, 3 * dp, 8 * dp) }

        // Smoke
        if (!still) for (p in vm.smoke) {
            val at = cam.toPx(p.x.toDouble(), p.y.toDouble()); val r = (1.5f + p.life * 5f) * cam.scale; val a = 0.5f * (1f - p.life / p.max)
            if (a > 0) drawCircle(Brush.radialGradient(listOf(Color(0xFFBEC3C8).copy(alpha = a), Color(0x00BEC3C8)), at, r), r, at)
        }

        if (vm.namesOn) {
            val occupied = mutableListOf<Rect>()
            // Names never sit on top of a part: covering the LED with "Resistor 470 Ω" hides the very
            // thing the lab is about. The smallest parts are named first, so they get the closest spot.
            val bodies = placed.map { it.bounds }
            for (v in placed.sortedBy { it.bounds.width * it.bounds.height }) {
                tag(vm.renderer.tagName(v.part, vm.lab.hideValues), v.bounds, ctx, dp, occupied, topPx + 4 * dp, bodies)
            }
        }

        // The parts rack has its own surface without creating a full-width screen bar.
        val trayParts = all.filter { it.inTray && it.part !== held }
        // A rack that has just changed edge slides in from that edge rather than appearing there.
        val rackT = tray(size)
        val arrive = ((vm.time - drag.dockChangedAt) / .22f).coerceIn(0f, 1f).let { if (still) 1f else 1f - (1f - it) * (1f - it) }
        val away = (1f - arrive) * rackT.thickness
        translate(
            left = when (rackT.dock) { TrayDock.End -> away; TrayDock.Start -> -away; else -> 0f },
            top = if (rackT.dock == TrayDock.Bottom) away else 0f
        ) { drawPartsRack(vm, trayParts, rackT, drag, ctx) }

        // The part in the hand is drawn last, lifted, with a magnifier above the finger on touch screens.
        if (held != null) all.firstOrNull { it.part === held }?.let { v ->
            with(vm.renderer) { drawPart(v.part, v.pins, v.s, cam, ctx) }
            if (drag.touch && drag.moved) {
                val focus = (drag.grab as? Grab.Pin)?.let { v.pins[it.pin] } ?: (drag.grab as? Grab.Whole)?.let { v.pins[it.anchorPin] } ?: drag.pos
                val center = Offset(drag.pos.x.coerceIn(56 * dp, size.width - 56 * dp), max(56 * dp, drag.pos.y - 84 * dp))
                val radius = 48 * dp
                val lens = Camera().also { it.copyFrom(cam); it.scale = cam.scale * 2f; val mm = cam.toMm(focus); it.cx = mm.x.toFloat(); it.cy = mm.y.toFloat(); it.ox = center.x; it.oy = center.y }
                clipPath(Path().apply { addOval(Rect(center, radius)) }) {
                    drawRect(BenchMat)
                    drawBase(lens)
                    with(vm.renderer) {
                        for (layer in renderLayers) for (o in placed) if (partRenderLayer(o.part) == layer) {
                            drawPart(o.part, o.pins.mapValues { lens.toPx(cam.toMm(it.value)) }, lens.scale, lens, ctx)
                        }
                        drawPart(v.part, v.pins.mapValues { lens.toPx(cam.toMm(it.value)) }, lens.scale, lens, ctx)
                    }
                    drawSocketGuidance(vm, lens, target, drag.candidatePins, pulse, dp)
                }
                drawCircle(Ink.surface, radius, center, style = Stroke(3 * dp))
            }
        }

        drawSocketGuidance(vm, cam, target, drag.candidatePins, pulse, dp)
        drawPlacementSnap(vm, drag.snap, dp, still)
    }
}

private fun Grab?.partForPlacement(): Part? = when (this) {
    is Grab.Whole -> part
    is Grab.Pin -> part
    else -> null
}

/**
 * The parts cabinet: a drawer for every part that began the lab in it, and for anything put away since,
 * grouped by kind (all resistors together, then LEDs, then wires...) the way a workshop sorts its stock.
 */
private fun homes(vm: LabViewModel): List<Part> {
    val parts = vm.runner.scene.parts.filter { !it.fixed && it.type != "meter" && (it.inTray || vm.runner.startedInTray(it.id)) }
    // Kinds the lab started with keep their place; a kind put away later gets new drawers at the end,
    // so nothing already in the cabinet moves.
    val rank = LinkedHashMap<String, Int>()
    parts.filter { vm.runner.startedInTray(it.id) }.forEach { rank.getOrPut(it.type) { rank.size } }
    parts.forEach { rank.getOrPut(it.type) { rank.size } }
    return parts.sortedBy { rank.getValue(it.type) }
}

/** What a drawer of [type] holds, as it would be written on its label. */
internal fun drawerName(type: String): String = when (type) {
    "resistor" -> "resistors"; "led" -> "LEDs"; "rgb" -> "RGB LEDs"; "jumper" -> "jumper wires"
    "connector" -> "battery snaps"; "switch" -> "switches"; "button" -> "push buttons"; "pot" -> "potentiometers"
    "cpu" -> "processors"; "ram" -> "memory sticks"; "gpu" -> "graphics cards"; "cable" -> "cables"; "fan" -> "fans"
    "paste" -> "thermal paste"; "cooler" -> "coolers"; "ssd" -> "drives"; "psu" -> "power supplies"
    else -> type + "s"
}

/**
 * Puts a carried part back in the cabinet, but only in a drawer for its own kind, as in a shared workshop
 * where the next person looks for resistors in the resistor drawer. A wrong drawer is refused with a word
 * from Puff-Puff, and the part stays where it was. Returns true when the part went in.
 */
private fun putAway(vm: LabViewModel, part: Part, t: Tray, drag: DragState): Boolean {
    val hs = homes(vm)
    val target = hs.getOrNull(t.slotAt(drag.pos, hs.size, drag.trayScroll))
    if (target == null || target.type == part.type || hs.none { it.type == part.type }) { vm.toTray(part.id); return true }
    vm.notice("That drawer is for ${drawerName(target.type)}. Put ${drawerName(part.type)} back with the ${drawerName(part.type)}.", "bad")
    return false
}

/** Lays a one-piece part down on the bench where it was dropped, keeping its shape. */
private fun restWhole(vm: LabViewModel, g: Grab.Whole, at: Offset) {
    val cam = vm.camera
    val natural = vm.renderer.naturalPins(g.part)
    val anchor = natural[g.anchorPin] ?: return
    val origin = at + g.anchorOffset
    val spots = natural.mapValues { (_, mm) ->
        cam.toMm(origin + Offset(((mm.x - anchor.x) * cam.scale).toFloat(), ((mm.y - anchor.y) * cam.scale).toFloat()))
    }
    vm.rest(g.part.id, spots)
}

/**
 * Lays a lead end down where it was dropped. A wire carried whole (from the cabinet, or picked up off the bench)
 * is laid down whole; a wire with another end still plugged in keeps that end where it is.
 */
private fun restLead(vm: LabViewModel, g: Grab.Pin, at: Offset) {
    val cam = vm.camera
    val here = cam.toMm(at)
    val spots = LinkedHashMap<String, com.wanadolabs.core.scene.PointMm>()
    spots[g.pin] = here
    if (g.part.inTray || g.part.pins.values.all { it == null }) {
        val natural = vm.renderer.naturalPins(g.part)
        val a = natural[g.pin]
        if (a != null) for ((name, mm) in natural) if (name != g.pin) {
            spots[name] = com.wanadolabs.core.scene.PointMm(here.x + (mm.x - a.x), here.y + (mm.y - a.y) + 6.0)
        }
    }
    vm.rest(g.part.id, spots)
}

private fun DragState.currentPlacement(vm: LabViewModel): Grab? {
    val part = placement.partForPlacement() ?: return null
    return placement.takeIf {
        vm.selected == part.id && vm.runner.scene.part(part.id) === part && vm.runner.stepIndex == placementStep
    }
}

private fun placementSocket(vm: LabViewModel, grab: Grab, at: Offset, reach: Float): String? = when (grab) {
    is Grab.Whole -> nearestSocket(vm, at, reach) { vm.runner.fit(grab.part.id, it) != null }
    is Grab.Pin -> nearestSocket(vm, at, reach, extra = if (grab.pin == "cap") listOf("BAT") else emptyList()) {
        vm.runner.canSetPin(grab.part.id, grab.pin, it)
    }
    else -> null
}

private fun commitPlacement(vm: LabViewModel, grab: Grab, socket: String): PlacementSnap? {
    val part = grab.partForPlacement() ?: return null
    val sockets = when (grab) {
        is Grab.Whole -> {
            val fit = vm.runner.fit(part.id, socket) ?: return null
            if (!vm.place(part.id, socket)) return null
            fit.values.distinct()
        }
        is Grab.Pin -> {
            if (!vm.setPin(part.id, grab.pin, socket)) return null
            listOf(socket)
        }
        else -> return null
    }
    return PlacementSnap(part, sockets, vm.time)
}

private fun DrawScope.drawPartsRack(
    vm: LabViewModel,
    parts: List<PartView>,
    t: Tray,
    drag: DragState,
    ctx: RenderCtx
) {
    val dp = ctx.density
    val hs = homes(vm)
    val count = hs.size
    val carried = drag.grab.partForPlacement()?.takeIf { drag.moved && !drag.trayScrolling && !it.inTray && it.type != "meter" }
    if (count == 0 && carried == null) return
    val returning = carried != null && t.canDrop(drag.pos, count)
    val corner = CornerRadius(18 * dp)
    val rackLength = t.rackLength(count)
    if (rackLength <= 0f) return
    val rackDepth = t.rackDepth(count)
    val origin = t.rackOrigin(count)
    val rack = if (t.side) Size(rackDepth, rackLength) else Size(rackLength, rackDepth)
    // Which drawer the carried part is over, and whether it belongs there.
    val target = if (returning && count > 0) hs[t.slotAt(drag.pos, count, drag.trayScroll)] else null
    val fits = carried != null && (target == null || target.type == carried.type || hs.none { it.type == carried.type })
    // A parts cabinet resting on the mat: a warm moulded body with a drawer per part, grouped by kind.
    softShadow(origin, rack, 18 * dp, 5f, dp)
    drawRoundRect(Ink.surface, origin, rack, corner)
    drawRoundRect(Color.White.copy(alpha = .6f), origin + Offset(dp, dp), Size(rack.width - 2 * dp, rack.height - 2 * dp), corner, style = Stroke(dp))
    drawRoundRect(if (returning) (if (fits) Ink.mintDark else Ink.brandDark) else Ink.line, origin, rack, corner, style = Stroke(dp))
    // The drawer handle on the cabinet's inner edge: carry the cabinet by it to the bottom, left or right of the bench.
    if (carried == null && count > 0) {
        val g = t.grip(count)
        val held = drag.grab === Grab.TrayMove
        val tab = if (t.side) Size(16 * dp, 46 * dp) else Size(46 * dp, 16 * dp)
        val bar = if (t.side) Size(4 * dp, 22 * dp) else Size(22 * dp, 4 * dp)
        drawRoundRect(Ink.surface, g - Offset(tab.width / 2, tab.height / 2), tab, CornerRadius(8 * dp))
        drawRoundRect(if (held) Ink.brand else Ink.line, g - Offset(tab.width / 2, tab.height / 2), tab, CornerRadius(8 * dp), style = Stroke(dp))
        drawRoundRect(if (held) Ink.brand else Ink.muted.copy(alpha = .7f), g - Offset(bar.width / 2, bar.height / 2), bar, CornerRadius(2 * dp))
    }
    if (carried != null) {
        val words = when {
            !returning -> "BACK IN ITS DRAWER"
            fits -> "LET GO TO PUT IT AWAY"
            else -> "WRONG DRAWER: ${drawerName(target!!.type).uppercase()}"
        }
        val tab = ctx.measurer.measure(words, TextStyle(color = if (returning) Ink.paper else Ink.forest, fontSize = 10.sp, fontFamily = Fonts.body, fontWeight = FontWeight.Bold, letterSpacing = 1.sp))
        val tabSize = Size(tab.size.width + 20 * dp, tab.size.height + 10 * dp)
        val tabX = (origin.x + (rack.width - tabSize.width) / 2).coerceIn(4 * dp, max(4 * dp, size.width - tabSize.width - 4 * dp))
        val tabAt = Offset(tabX, origin.y - tabSize.height - 6 * dp)
        drawRoundRect(if (returning) (if (fits) Ink.mintDark else Ink.brandDark) else Ink.surface, tabAt, tabSize, CornerRadius(tabSize.height / 2))
        drawText(tab, topLeft = tabAt + Offset((tabSize.width - tab.size.width) / 2, (tabSize.height - tab.size.height) / 2))
    }

    val kinds = hs.map { it.type }.distinct()
    val stripes = listOf(Ink.glowDark, Ink.electricDark, Ink.mintDark, Ink.brandDark, Ink.forest)
    val pocket = if (t.side) Size(rack.width - 14 * dp, t.slot - 14 * dp) else Size(t.slot - 14 * dp, t.thickness - 22 * dp)
    val pr = CornerRadius(12 * dp)
    clipRect(origin.x, origin.y, origin.x + rack.width, origin.y + rack.height) {
        hs.forEachIndexed { i, home ->
            val c = t.slotCenter(i, count, drag.trayScroll)
            val at = if (t.side) Offset(origin.x + 7 * dp, c.y - pocket.height / 2 + 8 * dp) else Offset(c.x - pocket.width / 2, origin.y + 7 * dp)
            val empty = !home.inTray || home === carried
            val lit = home === target
            val fill = when {
                lit && fits -> Ink.goodLight
                lit -> Ink.brandLight
                home.id == vm.selected -> Ink.goodLight
                else -> Ink.canvasWarm
            }
            // Each drawer is pressed into the cabinet: shaded along its top wall, lit along its lower lip.
            drawRoundRect(fill, at, pocket, pr)
            drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .09f), Color.Transparent), at.y, at.y + 10 * dp), at, pocket, pr)
            drawRoundRect(if (lit) (if (fits) Ink.mintDark else Ink.brandDark) else Ink.line.copy(alpha = .8f), at, pocket, pr, style = Stroke(dp))
            // A coloured label strip per kind, so the drawers read as groups at a glance.
            val stripe = stripes[kinds.indexOf(home.type) % stripes.size]
            drawRoundRect(stripe, at + Offset(10 * dp, 4 * dp), Size(pocket.width - 20 * dp, 3 * dp), CornerRadius(1.5f * dp))
            if (empty) {
                // An empty drawer keeps the outline of what lives there, like a tool's shape on a pegboard.
                val inner = Size(pocket.width - 24 * dp, pocket.height - 36 * dp)
                drawRoundRect(
                    Ink.line, at + Offset(12 * dp, 12 * dp), inner, CornerRadius(8 * dp),
                    style = Stroke(1.2f * dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * dp, 3 * dp)))
                )
            }
            if (!vm.lab.hideValues || vm.namesOn) {
                val name = vm.renderer.tagName(home, vm.lab.hideValues).removePrefix("Resistor ").ifEmpty { "Resistor" }
                val line = ctx.measurer.measure(name.uppercase(), TextStyle(color = Ink.muted.copy(alpha = if (empty) .6f else 1f), fontSize = 9.sp, fontFamily = Fonts.body, fontWeight = FontWeight.Bold, letterSpacing = .8.sp))
                drawText(line, topLeft = Offset(at.x + (pocket.width - line.size.width) / 2f, at.y + pocket.height - line.size.height - 6 * dp))
            }
        }
        with(vm.renderer) { for (v in parts) drawPart(v.part, v.pins, v.s, null, ctx) }
    }
    val scrollLimit = t.maxScroll(count)
    if (scrollLimit > 0f && t.length > 80 * dp) {
        val track = t.length - 56 * dp
        val thumb = (track * (t.length - 32 * dp) / (count * t.slot)).coerceIn(20 * dp, track)
        val at = 28 * dp + (track - thumb) * (drag.trayScroll / scrollLimit).coerceIn(0f, 1f)
        if (t.side) {
            val x = if (t.dock == TrayDock.Start) t.inset + 5 * dp else t.size.width - 7 * dp
            drawRoundRect(Ink.forest.copy(alpha = .22f), Offset(x, t.lead + 28 * dp), Size(2 * dp, track), CornerRadius(dp))
            drawRoundRect(Ink.forest, Offset(x, t.lead + at), Size(2 * dp, thumb), CornerRadius(dp))
        } else {
            drawRoundRect(Ink.forest.copy(alpha = .22f), Offset(28 * dp, t.size.height - 7 * dp), Size(track, 2 * dp), CornerRadius(dp))
            drawRoundRect(Ink.forest, Offset(at, t.size.height - 7 * dp), Size(thumb, 2 * dp), CornerRadius(dp))
        }
    }
}

private fun DrawScope.drawPlacementSnap(vm: LabViewModel, snap: PlacementSnap?, dp: Float, still: Boolean) {
    if (snap == null || vm.runner.scene.part(snap.part.id) !== snap.part) return
    val phase = (vm.time - snap.at) / if (still) .18f else .42f
    if (phase !in 0f..1f) return
    val expansion = 1f - (1f - phase) * (1f - phase)
    for (socket in snap.sockets) {
        val point = vm.field.socketPos(vm.runner.scene.workspace, socket) ?: continue
        val at = vm.camera.toPx(point)
        if (still) {
            ring(at, 8 * dp, Ink.forest, 2 * dp)
            continue
        }
        val alpha = (1f - phase) * .88f
        ring(at, (6f + 17f * expansion) * dp, Ink.forest.copy(alpha = alpha), 2 * dp)
        for (i in 0..3) {
            val angle = .785f + i * 1.571f
            val direction = Offset(cos(angle), sin(angle))
            val start = at + direction * ((8f + 19f * expansion) * dp)
            drawLine(Ink.glowDark.copy(alpha = alpha), start, start + direction * (4 * dp), 2 * dp, StrokeCap.Round)
        }
    }
}

private fun DrawScope.ring(at: Offset, radius: Float, color: Color, width: Float) = drawCircle(color, radius, at, style = Stroke(width))

/** Guided steps keep one marker fixed on the target. Only free placement previews other sockets. */
private fun DrawScope.drawSocketGuidance(vm: LabViewModel, camera: Camera, target: String?, candidates: Collection<String>, pulse: Float, dp: Float) {
    val workspace = vm.runner.scene.workspace
    if (target == null) {
        for (socket in candidates) vm.field.socketPos(workspace, socket)?.let {
            ring(camera.toPx(it), 1.6f * camera.scale + 3 * dp, Ink.forest, 2 * dp)
        }
        return
    }
    val at = camera.toPx(vm.field.socketPos(workspace, target) ?: return)
    val radius = 2.2f * camera.scale + 4 * dp
    val ready = target in candidates
    // Coral-pink is reserved for the live placement target. It reads cleanly on both pale boards and
    // the green mat, while red remains reserved for an actual electrical mistake or burnout.
    val color = Ink.pop
    val halo = Ink.pop.copy(alpha = if (ready) .28f else .15f + .16f * pulse)
    if (target == "BAT") {
        // The battery clip lands on both studs at once, so its target outlines the pair rather than
        // drawing a ring between them that reads as a third terminal.
        val half = 6.35f * camera.scale + radius
        val box = Rect(at.x - half, at.y - radius, at.x + half, at.y + radius)
        drawRoundRect(halo, box.topLeft - Offset(radius * .42f, radius * .42f), Size(box.width + radius * .84f, box.height + radius * .84f), CornerRadius(radius * 1.42f))
        drawRoundRect(Ink.paper.copy(alpha = .96f), box.topLeft - Offset(1.25f * dp, 1.25f * dp), Size(box.width + 2.5f * dp, box.height + 2.5f * dp), CornerRadius(radius + 1.25f * dp), style = Stroke(3.5f * dp))
        drawRoundRect(color, box.topLeft, box.size, CornerRadius(radius), style = Stroke((if (ready) 3f else 2.25f) * dp))
        return
    }
    drawCircle(halo, radius * 1.42f, at)
    ring(at, radius + 1.25f * dp, Ink.paper.copy(alpha = .96f), 3.5f * dp)
    ring(at, radius, color, (if (ready) 3f else 2.25f) * dp)
    if (ready) {
        val middle = at + Offset(-radius * .12f, radius * .29f)
        drawLine(color, at + Offset(-radius * .46f, 0f), middle, 2 * dp, StrokeCap.Round)
        drawLine(color, middle, at + Offset(radius * .48f, -radius * .38f), 2 * dp, StrokeCap.Round)
    }
}

private fun DrawScope.outline(r: Rect, color: Color, width: Float, radius: Float) =
    drawRoundRect(color, r.topLeft - Offset(width, width), Size(r.width + 2 * width, r.height + 2 * width), CornerRadius(radius),
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * width, 2.5f * width))))

private fun DrawScope.tag(text: String, bounds: Rect, ctx: RenderCtx, dp: Float, occupied: MutableList<Rect>, top: Float, bodies: List<Rect> = emptyList()) {
    if (text.isEmpty() || bounds.isEmpty) return
    val l = ctx.measurer.measure(text, TextStyle(color = Ink.paper, fontSize = (12 * dp).toSp(), fontWeight = FontWeight.SemiBold, fontFamily = Fonts.body))
    val w = l.size.width + 14 * dp; val h = l.size.height + 6 * dp
    val x = (bounds.center.x - w / 2).coerceIn(4 * dp, max(4 * dp, size.width - w - 4 * dp))
    // A spot is free when it touches no other name and no part except, at its edge, its own.
    fun free(r: Rect) = occupied.none { it.inflate(2 * dp).overlaps(r) } && !bounds.inflate(3 * dp).overlaps(r) && bodies.none { it.overlaps(r) }
    // Tags stay below the lab's top bar and readout. Try above the part first, climbing past anything in
    // the way, then below it; a name with no free spot is left out rather than drawn over something.
    var y = max(top, bounds.top - h - 8 * dp)
    var label = Rect(x, y, x + w, y + h)
    while (y > top && !free(label)) {
        y = max(top, y - h - 3 * dp)
        label = Rect(x, y, x + w, y + h)
    }
    var below = false
    if (!free(label)) {
        y = bounds.bottom + 8 * dp
        label = Rect(x, y, x + w, y + h)
        var tries = 0
        while (!free(label) && tries++ < 6 && y + h < size.height) { y += h + 3 * dp; label = Rect(x, y, x + w, y + h) }
        if (!free(label) || y + h > size.height) return
        below = true
    }
    occupied.add(label)
    val labelX = bounds.center.x.coerceIn(x + 4 * dp, x + w - 4 * dp)
    val from = if (below) Offset(labelX, y) else Offset(labelX, y + h)
    val to = if (below) Offset(bounds.center.x, bounds.bottom) else Offset(bounds.center.x, bounds.top)
    drawLine(Ink.ink.copy(alpha = 0.85f), from, to, 1.5f * dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * dp, 3 * dp)))
    drawRoundRect(Ink.ink.copy(alpha = 0.85f), Offset(x, y), Size(w, h), CornerRadius(h / 2))
    drawText(l, topLeft = Offset(x + 7 * dp, y + 3 * dp))
}

private fun cardRect(vm: LabViewModel, cam: Camera): Rect {
    val c = vm.renderer.cardRect
    return Rect(cam.toPx(c.x, c.y), Size(c.w.toFloat() * cam.scale, c.h.toFloat() * cam.scale))
}

/** Works out where every part is on screen: in a socket, resting, in the tray, or following the pointer. */
private fun buildViews(vm: LabViewModel, t: Tray, dp: Float, drag: DragState): List<PartView> {
    val cam = vm.camera
    val scene = vm.runner.scene
    val out = ArrayList<PartView>()
    val inTray = homes(vm)
    // The first time the cabinet overflows, open it at the first drawer that holds something.
    if (!drag.trayPrimed && inTray.isNotEmpty()) {
        drag.trayPrimed = true
        val first = inTray.indexOfFirst { it.inTray }
        if (first > 0) drag.trayScroll = (first * t.slot).coerceIn(0f, t.maxScroll(inTray.size))
    }
    // How big a part may be drawn in its slot: wide and short along the bottom, narrower down the side.
    val fitW = if (t.side) t.thickness - 30 * dp else t.slot - 14 * dp
    // Leaves a strip at the bottom of each compartment for the part's printed name.
    val fitH = if (t.side) t.slot - 50 * dp else 36 * dp
    val grab = drag.grab
    // Loose lead ends move like real wire: they lag behind and settle rather than teleporting.
    val dt = if (drag.trailTime < 0f) 0f else (vm.time - drag.trailTime).coerceIn(0f, .1f)
    drag.trailTime = vm.time
    val follow = if (Motion.reduced) 1f else 1f - kotlin.math.exp(-dt * 9f)
    for (p in scene.parts) {
        val type = vm.field.partTypes[p.type]
        val pins = LinkedHashMap<String, Offset>()
        var s = cam.scale
        var tray = false
        val heldWhole = (grab as? Grab.Whole)?.takeIf { it.part === p && drag.moved && !drag.trayScrolling }
        val heldPin = (grab as? Grab.Pin)?.takeIf { it.part === p && drag.moved && !drag.trayScrolling }
        if (heldWhole != null) {
            val natural = vm.renderer.naturalPins(p)
            val anchor = natural[heldWhole.anchorPin] ?: continue
            val origin = drag.pos + heldWhole.anchorOffset
            s = cam.scale * 1.06f
            for ((name, mm) in natural) pins[name] = origin + Offset(((mm.x - anchor.x) * s).toFloat(), ((mm.y - anchor.y) * s).toFloat())
        } else if (p.inTray && heldPin == null) {
            tray = true
            drag.trail.keys.removeAll { it.startsWith(p.id + ".") }
            val i = inTray.indexOf(p)
            val natural = vm.renderer.naturalPins(p)
            val unitPins = natural.mapValues { (_, mm) -> Offset(mm.x.toFloat(), mm.y.toFloat()) }
            val footprint = vm.renderer.bounds(p, unitPins, 1f, null)
            s = minOf(4.4f * dp, fitW / footprint.width.coerceAtLeast(1f), fitH / footprint.height.coerceAtLeast(1f))
            val slotCenter = t.slotCenter(i, inTray.size, drag.trayScroll)
            for ((name, point) in unitPins) pins[name] = slotCenter + (point - footprint.center) * s
        } else {
            for (name in type?.pins ?: emptyList()) {
                val socket = p.pins[name]
                pins[name] = when {
                    heldPin != null && heldPin.pin == name -> drag.pos
                    // Remember plugged-in ends too, so a lead pulled out starts swinging from its hole.
                    socket != null -> vm.field.socketPos(scene.workspace, socket)?.let { cam.toPx(it) }?.also { drag.trail[p.id + "." + name] = it } ?: continue
                    else -> {
                        // A loose end. While another end of this part is in your hand it hangs below that end,
                        // the way a lead dangles from a clip you're holding; otherwise it rests on the table.
                        val natural = vm.renderer.naturalPins(p)
                        val held = (grab as? Grab.Pin)?.takeIf { it.part === p && drag.moved && !drag.trayScrolling }
                        // An end lying on the bench stays where it was put down.
                        val lying = p.loose[name]
                        // A wire picked up off the bench comes along whole; one with an end still plugged in stretches from it.
                        val target = if (held != null && (lying == null || p.pins.values.all { it == null }) && natural[name] != null && natural[held.pin] != null) {
                            val a = natural.getValue(held.pin); val b = natural.getValue(name)
                            drag.pos + Offset(((b.x - a.x) * cam.scale * .6).toFloat(), ((b.y - a.y) * cam.scale * .4).toFloat() + 10f * cam.scale)
                        } else cam.toPx(lying ?: vm.renderer.restPin(p, name, scene))
                        val key = p.id + "." + name
                        val was = drag.trail[key] ?: if (held != null) drag.pos else target
                        (was + (target - was) * follow).also { drag.trail[key] = it }
                    }
                }
            }
        }
        out.add(PartView(p, pins, s, tray, vm.renderer.bounds(p, pins, s, if (tray) null else cam)))
    }
    return out
}

private fun nearestSocket(vm: LabViewModel, at: Offset, within: Float, extra: List<String> = emptyList(), ok: (String) -> Boolean): String? {
    val ws = vm.runner.scene.workspace
    var best: String? = null
    var bestD = within
    for (socket in vm.field.allSockets(ws) + extra) {
        val pos = vm.field.socketPos(ws, socket) ?: continue
        val d = (vm.camera.toPx(pos) - at).getDistance()
        if (d < bestD && ok(socket)) { bestD = d; best = socket }
    }
    return best
}

/** Decides what a touch has landed on. Connectors win over bodies; bodies win over the bench. */
private fun hit(vm: LabViewModel, views: List<PartView>, at: Offset, dp: Float): Grab {
    val reach = 26 * dp
    var best: Grab? = null
    var bestD = Float.MAX_VALUE
    for (v in views.asReversed()) {
        val type = vm.field.partTypes[v.part.type] ?: continue
        if (v.part.fixed || v.inTray || !type.freePins) continue
        for ((name, pos) in v.pins) {
            // A meter probe hanging at the meter is held by its handle, which runs about two centimetres back
            // from the tip. Once it touches the circuit it gets the usual reach, so it can't steal touches
            // meant for the parts around it.
            val pinReach = if (v.part.type == "meter" && v.part.pins[name] == null) max(reach, 24f * vm.camera.scale) else reach
            val d = (pos - at).getDistance()
            if (d < pinReach && d < bestD) { bestD = d; best = Grab.Pin(v.part, name, false) }
        }
    }
    if (best != null) return best
    for (v in views.asReversed()) {
        val type = vm.field.partTypes[v.part.type] ?: continue
        // Every part is at least a fingertip (44dp) wide to touch, however far the bench is zoomed out:
        // a placed LED is a few pixels on a phone, and a miss pans the whole bench instead.
        val base = if (v.inTray) 10 * dp else 6 * dp
        val box = Rect(
            v.bounds.left - maxOf(base, (44 * dp - v.bounds.width) / 2), v.bounds.top - maxOf(base, (44 * dp - v.bounds.height) / 2),
            v.bounds.right + maxOf(base, (44 * dp - v.bounds.width) / 2), v.bounds.bottom + maxOf(base, (44 * dp - v.bounds.height) / 2)
        )
        if (v.bounds.isEmpty || !box.contains(at)) continue
        if (v.part.fixed || v.part.type == "meter") return Grab.Fixed(v.part)
        if (v.inTray) {
            return if (type.freePins) Grab.Pin(v.part, type.pins.first(), true)
            else Grab.Whole(v.part, type.pins.first(), Offset.Zero, true)
        }
        // A lead or probe held by its body (a probe's handle, a wire's middle) picks up its nearest end,
        // the way a hand would, instead of letting the touch fall through to the bench.
        if (type.freePins) {
            val near = v.pins.minByOrNull { (_, pos) -> (pos - at).getDistance() } ?: continue
            if ((near.value - at).getDistance() > 90 * dp) continue
            return Grab.Pin(v.part, near.key, false)
        }
        if (ActionKind.TURN in type.actions) return Grab.Turn(v.part, v.part.num["p"] ?: 0.5)
        if (ActionKind.PRESS in type.actions) return Grab.Press(v.part)
        val first = type.pins.first()
        return Grab.Whole(v.part, first, (v.pins[first] ?: at) - at, false)
    }
    return Grab.Pan
}

private fun tap(vm: LabViewModel, grab: Grab?, at: Offset, t: Tray, dp: Float): Boolean {
    val step = vm.runner.currentStep
    val part = when (grab) { is Grab.Whole -> grab.part; is Grab.Pin -> grab.part; is Grab.Turn -> grab.part; is Grab.Fixed -> grab.part; else -> null }
    if (step?.kind == "pick" && !vm.runner.completed) {
        val symbol = vm.lab.card?.let { c -> vm.renderer.cardTargets(c, cardRect(vm, vm.camera)).firstOrNull { it.second.contains(at) }?.first }
        (symbol ?: part?.id)?.let { vm.pick(it) }
        return false
    }
    if (grab is Grab.Fixed && vm.renderer.hitsFixedDial(grab.part, at, vm.camera)) {
        vm.act(grab.part.id, ActionKind.TOGGLE)
        return true
    }
    when {
        grab is Grab.Whole && ActionKind.TOGGLE in (vm.field.partTypes[grab.part.type]?.actions ?: emptySet()) && !grab.fromTray -> vm.act(grab.part.id, ActionKind.TOGGLE)
        grab is Grab.Whole && grab.fromTray && ActionKind.FLIP in (vm.field.partTypes[grab.part.type]?.actions ?: emptySet()) -> vm.act(grab.part.id, ActionKind.FLIP)
        part != null -> vm.select(part.id)
        grab is Grab.Press -> {}
        step?.kind == "probe" && !t.contains(at) ->
            nearestSocket(vm, at, 18 * dp) { true }?.let { vm.tapSocket(it) }
        else -> {
            val b = vm.renderer.workspaceBounds
            val board = Rect(vm.camera.toPx(b.x, b.y), Size(b.w.toFloat() * vm.camera.scale, b.h.toFloat() * vm.camera.scale))
            if (board.contains(at)) vm.select("breadboard") else vm.select(null)
        }
    }
    return false
}
