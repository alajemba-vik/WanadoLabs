package com.wanadolabs.ui.bench

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.Panel
import kotlin.math.exp

// Pointer input on the bench: the wheel zooms, and a press, drag, pinch or release becomes a lab
// action through the helpers in BenchInteraction. Distances below are in dp.

/** How far a finger travels before a press becomes a drag. */
private const val DRAG_SLOP = 8f

/** How near a carried part, or a carried lead end, must come to a socket to show it will go in. */
private const val PART_REACH = 22f
private const val LEAD_REACH = 24f

/** How near a tap must land to a socket to put the part waiting to be placed into it. */
private const val TAP_REACH = 25f

/** A sideways drag this long turns a dial from one end to the other. */
private const val TURN_SPAN = 150f

/**
 * One wheel step scrolls the rack this far. Steps are capped so a free-spinning wheel can't fling.
 */
private const val WHEEL_SCROLL = 18f
private const val WHEEL_CAP = 10f
private const val WHEEL_ZOOM = 0.12f

/** Mouse wheel and trackpad pinch (which browsers report as a wheel) zoom around the pointer. */
internal fun Modifier.benchWheel(
    vm: LabSession,
    drag: DragState,
    tray: (Size) -> Tray,
    dp: Float,
): Modifier =
    pointerInput(vm) {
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
                val count = homes(vm).size
                if (storage.contains(change.position, count)) {
                    val delta = if (storage.side || dx == 0f) dy else dx
                    if (delta.isFinite()) {
                        drag.trayScroll =
                            (drag.trayScroll +
                                    delta.coerceIn(-WHEEL_CAP, WHEEL_CAP) * WHEEL_SCROLL * dp)
                                .coerceIn(0f, storage.maxScroll(count))
                        change.consume()
                    }
                } else if (dy != 0f && dy.isFinite()) {
                    vm.camera.zoomBy(
                        exp(-dy.coerceIn(-WHEEL_CAP, WHEEL_CAP) * WHEEL_ZOOM),
                        change.position,
                    )
                    change.consume()
                }
            }
        }
    }

/** Touches, mouse drags and pinches on the bench, from the first press to the last release. */
internal fun Modifier.benchGestures(
    vm: LabSession,
    drag: DragState,
    tray: (Size) -> Tray,
    dp: Float,
    haptics: HapticFeedback,
): Modifier =
    pointerInput(vm) {
        awaitEachGesture {
            val firstDown = awaitFirstDown(requireUnconsumed = false)
            val down = firstDown.position
            val t = tray(Size(size.width.toFloat(), size.height.toFloat()))
            drag.press(vm, t, down, firstDown.type == PointerType.Touch, dp)
            if (vm.arranging && drag.grab == null) {
                // The experiment is set aside while arranging: a touch on the bench does nothing.
                do {
                    val e = awaitPointerEvent()
                    e.changes.forEach { it.consume() }
                } while (e.changes.any { it.pressed })
                return@awaitEachGesture
            }
            drag.trayScrollAtDown = drag.trayScroll
            (drag.grab as? Grab.Press)?.let { vm.act(it.part.id, ActionKind.PRESS, 1.0) }
            var multi = false
            var last = down
            var lifted: LiftedLead? = null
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
                    if (!drag.moved && (pos - down).getDistance() > DRAG_SLOP * dp) {
                        drag.moved = true
                        lifted = liftLead(vm, drag.grab)
                    }
                    if (drag.moved) {
                        drag.pos = pos
                        // Scrolling the rack leaves the event unconsumed.
                        if (drag.scrollTray(t, pos, down, homes(vm).size)) {
                            last = pos
                            continue
                        }
                        drag.moveTo(vm, t, pos, down, last, dp)
                    }
                    last = pos
                }
                event.changes.forEach { it.consume() }
            }
            drag.release(vm, t, down, multi, lifted, dp, haptics)
        }
    }

/** A lead end pulled out of its hole by a drag, so it can go back if the drag comes to nothing. */
private class LiftedLead(val lead: Grab.Pin, val socket: String) {
    fun putBack(vm: LabSession) {
        vm.setPin(lead.part.id, lead.pin, socket)
    }
}

private fun liftLead(vm: LabSession, grab: Grab?): LiftedLead? {
    val lead = grab as? Grab.Pin ?: return null
    val socket = lead.part.pins[lead.pin] ?: return null
    if (lead.fromTray || !vm.setPin(lead.part.id, lead.pin, null)) return null
    return LiftedLead(lead, socket)
}

/** Starts a gesture: decides what the press at [at] took hold of. */
private fun DragState.press(vm: LabSession, t: Tray, at: Offset, touch: Boolean, dp: Float) {
    this.touch = touch
    pos = at
    moved = false
    candidate = null
    candidatePins = emptyList()
    trayScrolling = false
    val homes = homes(vm)
    val count = homes.size
    val inStorage = t.contains(at, count)
    val home = if (inStorage) homes.getOrNull(t.slotAt(at, count, trayScroll)) else null
    // Resizing belongs to Arrange workspace. Moving works in both modes: by the handle while
    // learning, and anywhere on the organiser while arranging, when its parts cannot be picked up.
    val arranging = vm.arranging
    val resizing = arranging && t.onCorner(at, count)
    val carrying =
        !resizing &&
            homes.isNotEmpty() &&
            (t.onGrip(at, count) || arranging && t.contains(at, count))
    grab =
        when {
            resizing -> Grab.TrayResize
            carrying -> Grab.TrayMove
            arranging -> null
            else -> {
                val touchable =
                    buildViews(vm, t, dp, this).filter { v ->
                        if (inStorage)
                            v.inTray && v.part === home && t.rackBounds(count).overlaps(v.bounds)
                        else !v.inTray
                    }
                hit(vm, touchable, at, dp)
            }
        }
    if (carrying) {
        trayAtDown = t.rackOrigin(count)
        vm.workspace.front = Panel.Tray
    }
    if (resizing) {
        scaleAtDown = vm.trayScale
        vm.workspace.front = Panel.Tray
    }
    if (grab is Grab.Pan && t.contains(at, count)) grab = Grab.TrayPan
}

/**
 * A drag along the rack that began on a part in it scrolls the rack instead of taking the part out.
 * Returns true while the rack is scrolling.
 */
private fun DragState.scrollTray(t: Tray, pos: Offset, down: Offset, count: Int): Boolean {
    val fromTray =
        when (val g = grab) {
            is Grab.Whole -> g.fromTray
            is Grab.Pin -> g.fromTray
            else -> false
        }
    if (!fromTray || !(trayScrolling || t.isScroll(pos, down, count))) return false
    trayScrolling = true
    trayScroll = t.scrolled(trayScrollAtDown, pos, down, count)
    return true
}

/** Follows a drag: carries a part or lead, turns a dial, pans the bench or moves the rack. */
private fun DragState.moveTo(
    vm: LabSession,
    t: Tray,
    pos: Offset,
    down: Offset,
    last: Offset,
    dp: Float,
) {
    when (val g = grab) {
        is Grab.Whole -> {
            val near = nearestFit(vm, g.part, pos + g.anchorOffset, PART_REACH * dp)
            candidate = near
            candidatePins = near?.let { vm.runner.fit(g.part.id, it)?.values } ?: emptyList()
        }
        is Grab.Pin -> {
            val near = nearestLeadSocket(vm, g, pos, LEAD_REACH * dp)
            candidate = near
            candidatePins = listOfNotNull(near)
        }
        is Grab.Turn ->
            vm.act(
                g.part.id,
                ActionKind.TURN,
                (g.start + (pos.x - down.x) / (TURN_SPAN * dp)).coerceIn(0.0, 1.0),
            )
        is Grab.Pan,
        null -> vm.camera.panBy(pos - last)
        Grab.TrayPan -> trayScroll = t.scrolled(trayScrollAtDown, pos, down, homes(vm).size)
        Grab.TrayResize -> {
            val base = t.thickness / vm.trayScale * scaleAtDown
            vm.scaleTray(scaleAtDown * (base + t.grow(down, pos)) / base, save = false)
        }
        // The organiser follows the finger anywhere on the bench, kept whole and below the top bar.
        Grab.TrayMove -> vm.trayAt = t.clamp(trayAtDown + (pos - down), homes(vm).size)
        else -> {}
    }
}

/** Ends a gesture: a tap acts on what it hit, a drag puts down what it carried. */
private fun DragState.release(
    vm: LabSession,
    t: Tray,
    down: Offset,
    multi: Boolean,
    lifted: LiftedLead?,
    dp: Float,
    haptics: HapticFeedback,
) {
    val g = grab
    if (g === Grab.TrayResize) {
        vm.scaleTray(vm.trayScale)
        grab = null
        moved = false
        return
    }
    if (g === Grab.TrayMove) {
        if (moved) vm.panelMoved()
        grab = null
        moved = false
        return
    }
    (g as? Grab.Press)?.let { vm.act(it.part.id, ActionKind.PRESS, 0.0) }
    when {
        multi -> lifted?.putBack(vm)
        !moved -> tapAt(vm, t, g, down, dp, haptics)
        !trayScrolling -> drop(vm, t, g, lifted, haptics)
    }
    grab = null
    candidate = null
    candidatePins = emptyList()
    moved = false
    trayScrolling = false
}

/**
 * A tap. With a part waiting to be placed, a tap near a socket puts it there; otherwise the tap
 * goes to [tap], and may leave the part it selected waiting to be placed.
 */
private fun DragState.tapAt(
    vm: LabSession,
    t: Tray,
    g: Grab?,
    at: Offset,
    dp: Float,
    haptics: HapticFeedback,
) {
    val armed = currentPlacement(vm)
    val sameLead = armed is Grab.Pin && g is Grab.Pin && armed.part === g.part && armed.pin == g.pin
    // A probe can land beside an existing lead, even when that lead's hit target is wider than the
    // hole.
    val probeTarget =
        armed is Grab.Pin && armed.part.type == "meter" && g is Grab.Pin && g.part !== armed.part
    val socket =
        if (
            armed != null &&
                !t.contains(at, homes(vm).size) &&
                (g is Grab.Pan || g is Grab.Fixed || sameLead || probeTarget)
        )
            placementSocket(vm, armed, at, TAP_REACH * dp)
        else null
    if (armed != null && socket != null) {
        commit(vm, armed, socket, haptics)
        return
    }
    val dialClicked = tap(vm, g, at, t, dp)
    if (dialClicked && vm.hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    placement =
        when {
            vm.runner.completed || vm.runner.currentStep?.kind in listOf("pick", "probe") -> null
            g is Grab.Whole && g.fromTray && vm.selected == g.part.id -> g
            g is Grab.Pin && vm.selected == g.part.id -> g
            else -> null
        }
    placementStep = vm.runner.stepIndex
}

/** Lets go of a carried part or lead: into a socket, back in its drawer, or down on the bench. */
private fun DragState.drop(
    vm: LabSession,
    t: Tray,
    g: Grab?,
    lifted: LiftedLead?,
    haptics: HapticFeedback,
) {
    val near = candidate
    val count = homes(vm).size
    val overRack = t.canDrop(pos, count)
    when (g) {
        is Grab.Whole ->
            when {
                overRack && !g.fromTray -> putAway(vm, g.part, t, this)
                overRack -> {}
                near != null -> commit(vm, g, near, haptics)
                // Nowhere to plug in: it is put down on the bench where it was let go.
                else -> restWhole(vm, g, pos)
            }
        is Grab.Pin ->
            when {
                overRack && !g.fromTray && g.part.type != "meter" ->
                    if (!putAway(vm, g.part, t, this)) lifted?.putBack(vm)
                overRack || t.contains(pos, count) -> lifted?.putBack(vm)
                near != null -> commit(vm, g, near, haptics)
                else -> restLead(vm, g, pos)
            }
        else -> {}
    }
}

private fun DragState.commit(
    vm: LabSession,
    grab: Grab,
    socket: String,
    haptics: HapticFeedback,
) {
    snap = commitPlacement(vm, grab, socket) ?: return
    placement = null
    if (vm.selected != null) vm.select(null)
    if (vm.hapticsOn && !vm.ui.completed)
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
}
