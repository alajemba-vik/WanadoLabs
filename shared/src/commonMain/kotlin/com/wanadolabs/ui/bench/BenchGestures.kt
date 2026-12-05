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
import com.wanadolabs.core.field.isInstrument
import com.wanadolabs.core.lab.StepKind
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
    trayFor: (Size) -> Tray,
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
                val storage = trayFor(Size(size.width.toFloat(), size.height.toFloat()))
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
    trayFor: (Size) -> Tray,
    dp: Float,
    haptics: HapticFeedback,
): Modifier =
    pointerInput(vm) {
        awaitEachGesture {
            val firstDown = awaitFirstDown(requireUnconsumed = false)
            val down = firstDown.position
            val tray = trayFor(Size(size.width.toFloat(), size.height.toFloat()))
            drag.press(vm, tray, down, firstDown.type == PointerType.Touch, dp)
            if (vm.arranging && drag.grab == null) {
                // The experiment is set aside while arranging: a touch on the bench does nothing.
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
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
                        if (drag.scrollTray(tray, pos, down, homes(vm).size)) {
                            last = pos
                            continue
                        }
                        drag.moveTo(vm, tray, pos, down, last, dp)
                    }
                    last = pos
                }
                event.changes.forEach { it.consume() }
            }
            drag.release(vm, tray, down, multi, lifted, dp, haptics)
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
private fun DragState.press(vm: LabSession, tray: Tray, at: Offset, touch: Boolean, dp: Float) {
    this.touch = touch
    pos = at
    moved = false
    candidate = null
    candidatePins = emptyList()
    trayScrolling = false
    val homes = homes(vm)
    val count = homes.size
    val inStorage = tray.contains(at, count)
    val home = if (inStorage) homes.getOrNull(tray.slotAt(at, count, trayScroll)) else null
    // Resizing belongs to Arrange workspace. Moving works in both modes: by the handle while
    // learning, and anywhere on the organiser while arranging, when its parts cannot be picked up.
    val arranging = vm.arranging
    val resizing = arranging && tray.onCorner(at, count)
    val carrying =
        !resizing &&
            homes.isNotEmpty() &&
            (tray.onGrip(at, count) || arranging && tray.contains(at, count))
    grab =
        when {
            resizing -> Grab.TrayResize
            carrying -> Grab.TrayMove
            arranging -> null
            else -> {
                val touchable =
                    buildViews(vm, tray, dp, this).filter { view ->
                        if (inStorage)
                            view.inTray &&
                                view.part === home &&
                                tray.rackBounds(count).overlaps(view.bounds)
                        else !view.inTray
                    }
                hit(vm, touchable, at, dp)
            }
        }
    if (carrying) {
        trayAtDown = tray.rackOrigin(count)
        vm.workspace.front = Panel.Tray
    }
    if (resizing) {
        scaleAtDown = vm.trayScale
        vm.workspace.front = Panel.Tray
    }
    if (grab is Grab.Pan && tray.contains(at, count)) grab = Grab.TrayPan
}

/**
 * A drag along the rack that began on a part in it scrolls the rack instead of taking the part out.
 * Returns true while the rack is scrolling.
 */
private fun DragState.scrollTray(tray: Tray, pos: Offset, down: Offset, count: Int): Boolean {
    val fromTray =
        when (val grabbed = grab) {
            is Grab.Whole -> grabbed.fromTray
            is Grab.Pin -> grabbed.fromTray
            else -> false
        }
    if (!fromTray || !(trayScrolling || tray.isScroll(pos, down, count))) return false
    trayScrolling = true
    trayScroll = tray.scrolled(trayScrollAtDown, pos, down, count)
    return true
}

/** Follows a drag: carries a part or lead, turns a dial, pans the bench or moves the rack. */
private fun DragState.moveTo(
    vm: LabSession,
    tray: Tray,
    pos: Offset,
    down: Offset,
    last: Offset,
    dp: Float,
) {
    when (val grabbed = grab) {
        is Grab.Whole -> {
            val near = nearestFit(vm, grabbed.part, pos + grabbed.anchorOffset, PART_REACH * dp)
            candidate = near
            candidatePins = near?.let { vm.runner.fit(grabbed.part.id, it)?.values } ?: emptyList()
        }
        is Grab.Pin -> {
            val near = nearestLeadSocket(vm, grabbed, pos, LEAD_REACH * dp)
            candidate = near
            candidatePins = listOfNotNull(near)
        }
        is Grab.Turn ->
            vm.act(
                grabbed.part.id,
                ActionKind.TURN,
                (grabbed.start + (pos.x - down.x) / (TURN_SPAN * dp)).coerceIn(0.0, 1.0),
            )
        is Grab.Pan,
        null -> vm.camera.panBy(pos - last)
        Grab.TrayPan -> trayScroll = tray.scrolled(trayScrollAtDown, pos, down, homes(vm).size)
        Grab.TrayResize -> {
            val base = tray.thickness / vm.trayScale * scaleAtDown
            vm.scaleTray(scaleAtDown * (base + tray.grow(down, pos)) / base, save = false)
        }
        // The organiser follows the finger anywhere on the bench, kept whole and below the top bar.
        Grab.TrayMove -> vm.trayAt = tray.clamp(trayAtDown + (pos - down), homes(vm).size)
        else -> {}
    }
}

/** Ends a gesture: a tap acts on what it hit, a drag puts down what it carried. */
private fun DragState.release(
    vm: LabSession,
    tray: Tray,
    down: Offset,
    multi: Boolean,
    lifted: LiftedLead?,
    dp: Float,
    haptics: HapticFeedback,
) {
    val grabbed = grab
    if (grabbed === Grab.TrayResize) {
        vm.scaleTray(vm.trayScale)
        grab = null
        moved = false
        return
    }
    if (grabbed === Grab.TrayMove) {
        if (moved) vm.panelMoved()
        grab = null
        moved = false
        return
    }
    (grabbed as? Grab.Press)?.let { vm.act(it.part.id, ActionKind.PRESS, 0.0) }
    when {
        multi -> lifted?.putBack(vm)
        !moved -> tapAt(vm, tray, grabbed, down, dp, haptics)
        !trayScrolling -> drop(vm, tray, grabbed, lifted, haptics)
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
    tray: Tray,
    grabbed: Grab?,
    at: Offset,
    dp: Float,
    haptics: HapticFeedback,
) {
    val armed = currentPlacement(vm)
    val sameLead =
        armed is Grab.Pin &&
            grabbed is Grab.Pin &&
            armed.part === grabbed.part &&
            armed.pin == grabbed.pin
    // A probe can land beside an existing lead, even when that lead's hit target is wider than the
    // hole.
    val probeTarget =
        armed is Grab.Pin &&
            vm.field.isInstrument(armed.part) &&
            grabbed is Grab.Pin &&
            grabbed.part !== armed.part
    val socket =
        if (
            armed != null &&
                !tray.contains(at, homes(vm).size) &&
                (grabbed is Grab.Pan || grabbed is Grab.Fixed || sameLead || probeTarget)
        )
            placementSocket(vm, armed, at, TAP_REACH * dp)
        else null
    if (armed != null && socket != null) {
        commit(vm, armed, socket, haptics)
        return
    }
    val dialClicked = tap(vm, grabbed, at, tray, dp)
    if (dialClicked && vm.hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    placement =
        when {
            vm.runner.completed ||
                vm.runner.currentStep?.kind in listOf(StepKind.PICK, StepKind.PROBE) -> null
            grabbed is Grab.Whole && grabbed.fromTray && vm.selected == grabbed.part.id -> grabbed
            grabbed is Grab.Pin && vm.selected == grabbed.part.id -> grabbed
            else -> null
        }
    placementStep = vm.runner.stepIndex
}

/** Lets go of a carried part or lead: into a socket, back in its drawer, or down on the bench. */
private fun DragState.drop(
    vm: LabSession,
    tray: Tray,
    grabbed: Grab?,
    lifted: LiftedLead?,
    haptics: HapticFeedback,
) {
    val near = candidate
    val count = homes(vm).size
    val overRack = tray.canDrop(pos, count)
    when (grabbed) {
        is Grab.Whole ->
            when {
                overRack && !grabbed.fromTray -> putAway(vm, grabbed.part, tray, this)
                overRack -> {}
                near != null -> commit(vm, grabbed, near, haptics)
                // Nowhere to plug in: it is put down on the bench where it was let go.
                else -> restWhole(vm, grabbed, pos)
            }
        is Grab.Pin ->
            when {
                overRack && !grabbed.fromTray && !vm.field.isInstrument(grabbed.part) ->
                    if (!putAway(vm, grabbed.part, tray, this)) lifted?.putBack(vm)
                overRack || tray.contains(pos, count) -> lifted?.putBack(vm)
                near != null -> commit(vm, grabbed, near, haptics)
                else -> restLead(vm, grabbed, pos)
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
