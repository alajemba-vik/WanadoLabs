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
    /** The rack's outer corner, dragged to make the rack (and the parts in it) bigger or smaller. */
    object TrayResize : Grab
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
    /** Where the organiser's corner was when it was picked up by its handle. */
    var trayAtDown = Offset.Zero
    /** The rack's scale when a resize began. */
    var scaleAtDown = 1f
    var placement: Grab? = null
    var placementStep: Int = -1
    var snap: PlacementSnap? = null
    /** Where each loose lead end is drawn, keyed "partId.pin". They chase their target so wires swing and settle. */
    val trail = HashMap<String, Offset>()
    var trailTime = -1f
}

private data class PlacementSnap(val part: Part, val sockets: List<String>, val at: Float)

/** Width of the parts rack when it runs down the right side of the bench. */
internal val TRAY_SIDE_WIDTH = 116.dp

/**
 * A phone held sideways is short and wide: there the parts rack runs down the right side so the bench
 * keeps its full height. Tablets in landscape have the height to keep it along the bottom.
 */
internal fun trayOnSide(width: Dp, height: Dp): Boolean = width > height && height < 480.dp

/**
 * Which way the parts organiser runs: along (Bottom, scrolling sideways) or upright (End, scrolling up and down),
 * and where it sits until the learner moves it. It is not a dock: the organiser can be put anywhere.
 */
enum class TrayDock { Bottom, End }

/** The organiser's shape on this screen: upright down the right on a phone held sideways, otherwise along the bottom. */
internal fun trayDockFor(width: Dp, height: Dp): TrayDock = if (trayOnSide(width, height)) TrayDock.End else TrayDock.Bottom

/**
 * The parts organiser's geometry, and the one source of truth for it: where it is drawn, which drawer a point is
 * over, where each part rests, how far it scrolls and where a part goes back to are all worked out here from
 * [rackBounds], so moving the organiser moves its contents and their touch targets with it.
 *
 * [size] is the bench inside the safe area, [lead] the height kept clear for the top bar and [inset] the safe
 * area on the left. [at] is where the learner put the organiser's top-left corner; null keeps it home.
 */
internal class Tray(
    val size: Size, val dock: TrayDock, val thickness: Float, val dp: Float,
    val lead: Float = 0f, val inset: Float = 0f, val hardware: Boolean = false, val at: Offset? = null
) {
    val side get() = dock != TrayDock.Bottom
    val slot = (if (hardware) { if (side) 88 else 132 } else { if (side) 74 else 94 }) * dp
    /** The most room the organiser can have along its length. */
    val length get() = (if (side) size.height - lead else size.width - inset).coerceAtLeast(0f)
    /** The bench left for the experiment when the organiser is at home, for the camera's first framing. */
    val work get() = if (side) Size((size.width - thickness).coerceAtLeast(0f), size.height)
        else Size(size.width, (size.height - thickness).coerceAtLeast(0f))
    /** Position along the organiser's length; only differences and [slotAt] use it. */
    fun along(p: Offset) = if (side) p.y else p.x
    fun cross(p: Offset) = if (side) p.x else p.y
    fun rackLength(count: Int) = min((length - 12 * dp).coerceAtLeast(0f), max(1, count) * slot + 12 * dp)
    fun rackDepth(count: Int) = if (count == 0) min(thickness - 8 * dp, 54 * dp) else thickness - 8 * dp
    private fun rackSize(count: Int) = if (side) Size(rackDepth(count), rackLength(count)) else Size(rackLength(count), rackDepth(count))
    /** Home: centred along the bottom, or down the right below the top bar. */
    fun home(count: Int): Offset {
        val d = rackDepth(count); val l = rackLength(count)
        return if (side) Offset(size.width - d - 4 * dp, lead + (length - l) / 2)
        else Offset(inset + (length - l) / 2, size.height - d - 4 * dp)
    }
    /** Keeps a top-left corner so the whole organiser stays on the bench and below the top bar. */
    fun clamp(o: Offset, count: Int): Offset {
        val r = rackSize(count)
        return Offset(
            o.x.coerceIn(inset + 4 * dp, max(inset + 4 * dp, size.width - r.width - 4 * dp)),
            o.y.coerceIn(lead + 16 * dp, max(lead + 16 * dp, size.height - r.height - 4 * dp))
        )
    }
    fun rackOrigin(count: Int): Offset = at?.let { clamp(it, count) } ?: home(count)
    fun rackBounds(count: Int): Rect = Rect(rackOrigin(count), rackSize(count))
    fun contains(p: Offset, count: Int) = count > 0 && rackBounds(count).contains(p)
    fun canDrop(p: Offset, count: Int) = rackBounds(count).inflate(4 * dp).contains(p)
    fun isScroll(pos: Offset, down: Offset, count: Int) =
        maxScroll(count) > 0f && contains(pos, count) && abs(along(pos) - along(down)) > abs(cross(pos) - cross(down))
    fun maxScroll(count: Int) = max(0f, count * slot - (rackLength(count) - 12 * dp).coerceAtLeast(0f))
    fun scrolled(atDown: Float, pos: Offset, down: Offset, count: Int) =
        (atDown - (along(pos) - along(down))).coerceIn(0f, maxScroll(count))
    /** The carrying handle, on the edge that faces the bench. */
    fun grip(count: Int): Offset {
        val r = rackBounds(count)
        return if (side) Offset(r.left - 4 * dp, r.center.y) else Offset(r.center.x, r.top - 4 * dp)
    }
    fun onGrip(p: Offset, count: Int): Boolean {
        val g = grip(count); val dx = abs(p.x - g.x); val dy = abs(p.y - g.y)
        return if (side) dx <= 22 * dp && dy <= 32 * dp else dx <= 32 * dp && dy <= 22 * dp
    }
    /** The resize corner: bottom right, as on the guide card and the reading. */
    fun corner(count: Int): Offset = rackBounds(count).bottomRight
    fun cornerInward(): Offset = Offset(-1f, -1f)
    fun onCorner(p: Offset, count: Int): Boolean = count > 0 && (p - (corner(count) + cornerInward() * (6 * dp))).getDistance() <= 18 * dp
    /** How much a drag on the corner from [down] to [pos] grows the organiser: out and down grows it. */
    fun grow(down: Offset, pos: Offset): Float = ((pos.x - down.x) + (pos.y - down.y)) / 2f
    private fun start(count: Int, scroll: Float): Float = 6 * dp - scroll.coerceIn(0f, maxScroll(count))
    fun slotAt(p: Offset, count: Int, scroll: Float): Int {
        val r = rackBounds(count)
        val a = if (side) p.y - r.top else p.x - r.left
        return kotlin.math.floor((a - start(count, scroll)) / slot).toInt().coerceIn(0, max(0, count - 1))
    }
    fun slotCenter(i: Int, count: Int, scroll: Float): Offset {
        val a = start(count, scroll) + slot * (i + .5f)
        val r = rackBounds(count)
        return if (side) Offset(r.center.x, r.top + a - 10 * dp) else Offset(r.left + a, r.center.y - 10 * dp)
    }
    fun pocket(i: Int, count: Int, scroll: Float): Rect {
        val c = slotCenter(i, count, scroll)
        val r = rackBounds(count)
        return if (side) Rect(Offset(r.left + 5 * dp, c.y + 10 * dp - slot / 2 + 3 * dp), Size((r.width - 10 * dp).coerceAtLeast(0f), slot - 6 * dp))
        else Rect(Offset(c.x - slot / 2 + 3 * dp, r.top + 5 * dp), Size(slot - 6 * dp, (r.height - 10 * dp).coerceAtLeast(0f)))
    }
}

/**
 * The workbench: draws the scene and turns touches into lab actions. It works for any field; the field's
 * renderer supplies the drawing and layout, and the LabViewModel carries out the actions.
 */
@Composable
fun BenchView(
    vm: LabViewModel, modifier: Modifier = Modifier, guideBottomReserved: Dp = 0.dp, sideGuideWidth: Dp = 0.dp,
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
    val safeTopPx = with(density) { safe.calculateTopPadding().toPx() }
    val topPx = with(density) { maxOf(topReserved, safe.calculateTopPadding()).toPx() }
    // The touch handler below lives as long as the lab, so it reads the insets through this, not the
    // values from the first frame: a stale top inset put the rack's touch targets far from where it is drawn.
    val insets = androidx.compose.runtime.rememberUpdatedState(floatArrayOf(endPx, bottomPx, topPx, startPx, safeTopPx))
    // [home] gives the organiser where it starts, at its standard size: the camera frames the experiment around
    // that, once, so moving or resizing the organiser later never moves or rescales the equipment.
    fun tray(size: Size, home: Boolean = false): Tray {
        val (end, bottom, top, start, safeTop) = insets.value
        val inner = Size(size.width - end, size.height - bottom)
        val dock = trayDockFor(((inner.width - start).coerceAtLeast(0f) / dp).dp, ((inner.height - safeTop).coerceAtLeast(0f) / dp).dp)
        val side = dock != TrayDock.Bottom
        // A bigger organiser is the same organiser drawn at a larger scale: deeper, with wider drawers and bigger parts.
        val k = if (home) 1f else vm.trayScale
        return Tray(inner, dock, (if (side) sidePx else trayPx) * k, dp * k, lead = top, inset = start,
            hardware = vm.field.id == "hardware", at = if (home) null else vm.trayAt)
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
    androidx.compose.runtime.LaunchedEffect(canvasSize, topPx, startPx, endPx, bottomPx, guideBottomReserved, sideGuideWidth, homes(vm).isNotEmpty()) {
        if (canvasSize.width == 0) return@LaunchedEffect
        val t = tray(Size(canvasSize.width.toFloat(), canvasSize.height.toFloat()), home = true)
        val hasRack = homes(vm).isNotEmpty()
        val work = if (hasRack) t.work else t.size
        val guideSpace = (guideBottomReserved.value * dp).coerceIn(0f, (work.height - topPx - 64 * dp).coerceAtLeast(0f))
        // The guide's column (sideways on a phone, or the panel on a desktop) is kept clear of the framed work.
        val sideInset = sideGuideWidth.value * dp
        val startInset = startPx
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
                        // Arranging the workspace leaves the camera exactly where it is.
                        if (vm.arranging) continue
                        val change = event.changes.firstOrNull() ?: continue
                        val dy = change.scrollDelta.y
                        val dx = change.scrollDelta.x
                        val storage = tray(Size(size.width.toFloat(), size.height.toFloat()))
                        val count = trayCount()
                        if (storage.contains(change.position, count)) {
                            val delta = if (storage.side || dx == 0f) dy else dx
                            if (delta.isFinite()) {
                                drag.trayScroll = (drag.trayScroll + delta.coerceIn(-10f, 10f) * 18 * dp)
                                    .coerceIn(0f, storage.maxScroll(count))
                                change.consume()
                            }
                        } else if (dy != 0f && dy.isFinite()) {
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
                    val downHomes = homes(vm)
                    val inStorage = t.contains(down.position, downHomes.size)
                    val home = if (inStorage) downHomes.getOrNull(t.slotAt(down.position, downHomes.size, drag.trayScroll)) else null
                    // Resizing belongs to Arrange workspace. Moving works in both modes: by the handle while learning,
                    // and anywhere on the organiser while arranging, when its parts cannot be picked up.
                    val arranging = vm.arranging
                    val resizing = arranging && t.onCorner(down.position, downHomes.size)
                    val carrying = !resizing && downHomes.isNotEmpty() &&
                        (t.onGrip(down.position, downHomes.size) || arranging && t.contains(down.position, downHomes.size))
                    drag.grab = if (resizing) Grab.TrayResize else if (carrying) Grab.TrayMove else if (arranging) null else hit(vm, views(size).filter { v ->
                        if (inStorage) v.inTray && v.part === home && t.rackBounds(downHomes.size).overlaps(v.bounds) else !v.inTray
                    }, down.position, dp)
                    if (carrying) { drag.trayAtDown = t.rackOrigin(downHomes.size); vm.workspace.front = com.wanadolabs.ui.screens.lab.Panel.Tray }
                    if (resizing) { drag.scaleAtDown = vm.trayScale; vm.workspace.front = com.wanadolabs.ui.screens.lab.Panel.Tray }
                    if (drag.grab is Grab.Pan && t.contains(down.position, trayCount())) drag.grab = Grab.TrayPan
                    if (arranging && drag.grab == null) {
                        // The experiment is set aside while arranging: a touch on the bench does nothing at all.
                        do { val e = awaitPointerEvent(); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed })
                        return@awaitEachGesture
                    }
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
                                        if (g.fromTray && (drag.trayScrolling || t.isScroll(pos, down.position, trayCount()))) {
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
                                        if (g.fromTray && (drag.trayScrolling || t.isScroll(pos, down.position, trayCount()))) {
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
                                    Grab.TrayResize -> {
                                        val base = t.thickness / vm.trayScale * drag.scaleAtDown
                                        vm.scaleTray(drag.scaleAtDown * (base + t.grow(down.position, pos)) / base, save = false)
                                    }
                                    // The organiser follows the finger anywhere on the bench, kept whole and below the top bar.
                                    Grab.TrayMove -> vm.trayAt = t.clamp(drag.trayAtDown + (pos - down.position), trayCount())
                                    else -> {}
                                }
                            }
                            last = pos
                        }
                        event.changes.forEach { it.consume() }
                    }
                    val g = drag.grab
                    if (g === Grab.TrayResize) {
                        vm.scaleTray(vm.trayScale)
                        drag.grab = null; drag.moved = false
                        return@awaitEachGesture
                    }
                    if (g === Grab.TrayMove) {
                        if (drag.moved) vm.panelMoved()
                        drag.grab = null; drag.moved = false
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
                            val socket = if (armed != null && !t.contains(down.position, trayCount()) &&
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
                                    overRack || t.contains(drag.pos, trayCount()) -> lifted?.let { (lead, socket) -> vm.setPin(lead.part.id, lead.pin, socket) }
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
        for (v in all) if (!v.inTray && (v.part.id == vm.selected || v.part.id == highlight)) outline(v.bounds, Ink.pop, 3 * dp, 8 * dp)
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

        val trayParts = all.filter { it.inTray && it.part !== held }
        drawPartsRack(vm, trayParts, tray(size), drag, ctx)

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
internal fun hasPartsStorage(vm: LabViewModel): Boolean = homes(vm).isNotEmpty()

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
    vm: LabViewModel, parts: List<PartView>, t: Tray, drag: DragState, ctx: RenderCtx
) {
    val dp = ctx.density
    val hs = homes(vm)
    val count = hs.size
    val carried = drag.grab.partForPlacement()?.takeIf { drag.moved && !drag.trayScrolling && !it.inTray && it.type != "meter" }
    if (count == 0 && carried == null) return
    val r = t.rackBounds(count)
    if (r.width <= 2 * dp || r.height <= 2 * dp) return
    val returning = carried != null && t.canDrop(drag.pos, count)
    val target = if (returning && count > 0) hs[t.slotAt(drag.pos, count, drag.trayScroll)] else null
    val fits = carried != null && (target == null || target.type == carried.type || hs.none { it.type == carried.type })
    val body = if (t.hardware) Color(0xFF686272) else Color(0xFF393342)
    val well = Color(0xFF6D627A)
    val rim = Color(0xFFACA0B6)
    val textColor = Color(0xFFF5EDF9)
    val corner = CornerRadius(8 * dp)
    if (!t.hardware) softShadow(r.topLeft, r.size, 8 * dp, 3f, dp)
    drawRoundRect(body, r.topLeft, r.size, corner)
    if (!t.hardware) drawRoundRect(
        Brush.verticalGradient(listOf(Color.White.copy(alpha = .09f), Color.Transparent, Color.Black.copy(alpha = .16f)), r.top, r.bottom),
        r.topLeft, r.size, corner
    )
    drawRoundRect(if (returning) { if (fits) Ink.mint else Ink.bad } else rim.copy(alpha = .7f),
        r.topLeft, r.size, corner,
        style = Stroke(dp, pathEffect = if (t.hardware && !returning) PathEffect.dashPathEffect(floatArrayOf(5 * dp, 4 * dp)) else null))
    clipRect(r.left + dp, r.top + dp, r.right - dp, r.bottom - dp) {
        hs.forEachIndexed { i, home ->
            val pocket = t.pocket(i, count, drag.trayScroll)
            if (!pocket.overlaps(r)) return@forEachIndexed
            val empty = !home.inTray || home === carried
            val lit = home === target || home.id == vm.selected || home.id == vm.pickHighlight
            val edge = if (home === target && !fits) Ink.bad else if (lit) Ink.mint else rim.copy(alpha = .45f)
            if (t.hardware) {
                // A flat, antistatic staging surface with printed placement guides, not individual buttons.
                if (i > 0) {
                    if (t.side) drawLine(rim.copy(alpha = .4f), Offset(pocket.left, pocket.top), Offset(pocket.right, pocket.top), dp)
                    else drawLine(rim.copy(alpha = .4f), pocket.topLeft, Offset(pocket.left, pocket.bottom), dp)
                }
                if (lit || empty) drawRoundRect(edge, pocket.topLeft, pocket.size, CornerRadius(3 * dp),
                    style = Stroke(dp, pathEffect = if (empty) PathEffect.dashPathEffect(floatArrayOf(4 * dp, 4 * dp)) else null))
            } else {
                // Recessed moulded wells, with a shaded upper wall and a light lower lip.
                val radius = CornerRadius(5 * dp)
                drawRoundRect(well, pocket.topLeft, pocket.size, radius)
                drawRoundRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .35f), Color.Transparent), pocket.top, pocket.top + 9 * dp),
                    pocket.topLeft, pocket.size, radius)
                drawRoundRect(edge, pocket.topLeft, pocket.size, radius, style = Stroke(dp))
                drawLine(rim.copy(alpha = .35f), Offset(pocket.left + 5 * dp, pocket.bottom - dp), Offset(pocket.right - 5 * dp, pocket.bottom - dp), dp)
            }
            if (!vm.lab.hideValues || vm.namesOn) {
                val name = vm.renderer.tagName(home, vm.lab.hideValues).removePrefix("Resistor ").ifEmpty { "Resistor" }
                val label = ctx.measurer.measure(
                    name,
                    TextStyle(color = textColor.copy(alpha = if (empty) .48f else 1f), fontSize = 10.sp, lineHeight = 11.sp,
                        fontFamily = Fonts.body, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    constraints = androidx.compose.ui.unit.Constraints(maxWidth = (pocket.width - 8 * dp).toInt().coerceAtLeast(1))
                )
                drawText(label, topLeft = Offset(pocket.center.x - label.size.width / 2f, pocket.bottom - label.size.height - 3 * dp))
            }
        }
        with(vm.renderer) { for (v in parts) drawPart(v.part, v.pins, v.s, null, ctx) }
    }
    if (carried == null && count > 0) {
        val g = t.grip(count)
        // Visible enough to be found; the touch area around it (onGrip) is a full fingertip.
        val tab = if (t.side) Size(14 * dp, 40 * dp) else Size(40 * dp, 14 * dp)
        val bar = if (t.side) Size(3 * dp, 20 * dp) else Size(20 * dp, 3 * dp)
        drawRoundRect(body, g - Offset(tab.width / 2, tab.height / 2), tab, CornerRadius(4 * dp))
        drawRoundRect(rim, g - Offset(bar.width / 2, bar.height / 2), bar, CornerRadius(dp))
    }
    // While arranging: a subtle outline says the organiser can be adjusted, and its corner shows the resize grip.
    if (vm.arranging && count > 0) {
        drawRoundRect(Ink.handle, r.topLeft, r.size, CornerRadius(8 * dp), style = Stroke(1.5f * dp))
        val c = t.corner(count); val inward = t.cornerInward()
        val across = Offset(inward.y, -inward.x)
        val lit = drag.grab === Grab.TrayResize
        for (d in listOf(5f, 10f)) {
            val mid = c + inward * (d * dp)
            val len = (12f - d * .6f) * dp
            drawLine(if (lit) Ink.mint else rim, mid - across * (len / 2), mid + across * (len / 2), 1.6f * dp, StrokeCap.Round)
        }
    }
    val scrollLimit = t.maxScroll(count)
    if (scrollLimit > 0f) {
        val track = ((if (t.side) r.height else r.width) - 12 * dp).coerceAtLeast(1f)
        val thumb = (track * track / (count * t.slot)).coerceIn(min(16 * dp, track), track)
        val at = 6 * dp + (track - thumb) * (drag.trayScroll / scrollLimit).coerceIn(0f, 1f)
        if (t.side) drawRoundRect(rim, Offset(r.right - 3 * dp, r.top + at), Size(2 * dp, thumb), CornerRadius(dp))
        else drawRoundRect(rim, Offset(r.left + at, r.bottom - 3 * dp), Size(thumb, 2 * dp), CornerRadius(dp))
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
    drag.trayScroll = drag.trayScroll.coerceIn(0f, t.maxScroll(inTray.size))
    val fitW = if (t.side) t.thickness - 24 * dp else t.slot - 16 * dp
    // Leaves a strip at the bottom of each compartment for the part's printed name.
    val fitH = if (t.side) t.slot - 36 * dp else t.thickness - 38 * dp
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
            // Remember where the ends are in the hand, so on release they settle from here, not from where they lay before.
            for ((name, at) in pins) drag.trail[p.id + "." + name] = at
        } else if (p.inTray && heldPin == null) {
            tray = true
            drag.trail.keys.removeAll { it.startsWith(p.id + ".") }
            val i = inTray.indexOf(p)
            val natural = vm.renderer.naturalPins(p)
            val unitPins = natural.mapValues { (_, mm) -> Offset(mm.x.toFloat(), mm.y.toFloat()) }
            val footprint = vm.renderer.bounds(p, unitPins, 1f, null)
            s = minOf(4.4f * t.dp, fitW / footprint.width.coerceAtLeast(1f), fitH / footprint.height.coerceAtLeast(1f))
            val slotCenter = t.slotCenter(i, inTray.size, drag.trayScroll)
            for ((name, point) in unitPins) pins[name] = slotCenter + (point - footprint.center) * s
        } else {
            for (name in type?.pins ?: emptyList()) {
                val socket = p.pins[name]
                pins[name] = when {
                    // The end in the hand. Its place is remembered so it does not jump back to where it lay before when let go.
                    heldPin != null && heldPin.pin == name -> drag.pos.also { drag.trail[p.id + "." + name] = it }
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
        step?.kind == "probe" && !t.contains(at, homes(vm).size) ->
            nearestSocket(vm, at, 18 * dp) { true }?.let { vm.tapSocket(it) }
        else -> {
            val b = vm.renderer.workspaceBounds
            val board = Rect(vm.camera.toPx(b.x, b.y), Size(b.w.toFloat() * vm.camera.scale, b.h.toFloat() * vm.camera.scale))
            if (board.contains(at)) vm.select("breadboard") else vm.select(null)
        }
    }
    return false
}
