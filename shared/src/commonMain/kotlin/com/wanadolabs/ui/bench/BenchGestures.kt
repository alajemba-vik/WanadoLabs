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
    session: LabSession,
    drag: DragState,
    trayFor: (Size) -> Tray,
    dp: Float,
): Modifier =
    pointerInput(session) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type != PointerEventType.Scroll) continue
                // Arranging the workspace leaves the camera exactly where it is.
                if (session.arranging) continue
                val change = event.changes.firstOrNull() ?: continue
                val dy = change.scrollDelta.y
                val dx = change.scrollDelta.x
                val storage = trayFor(Size(size.width.toFloat(), size.height.toFloat()))
                val count = homes(session).size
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
                    session.camera.zoomBy(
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
    session: LabSession,
    drag: DragState,
    trayFor: (Size) -> Tray,
    dp: Float,
    haptics: HapticFeedback,
): Modifier =
    pointerInput(session) {
        awaitEachGesture {
            try {
                val firstDown = awaitFirstDown(requireUnconsumed = false)
                val down = firstDown.position
                val tray = trayFor(Size(size.width.toFloat(), size.height.toFloat()))
                drag.press(session, tray, down, firstDown.type == PointerType.Touch, dp)
                if (session.arranging && drag.grab == null) {
                    // The experiment is set aside while arranging: a touch on the bench does
                    // nothing.
                    do {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                    return@awaitEachGesture
                }
                drag.trayScrollAtDown = drag.trayScroll
                (drag.grab as? Grab.Press)?.let { session.act(it.part.id, ActionKind.PRESS, 1.0) }
                var multi = false
                var last = down
                var lifted: LiftedLead? = null
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.isEmpty()) break
                    if (pressed.size >= 2) {
                        session.puffGazeTarget = null
                        multi = true
                        session.camera.zoomBy(event.calculateZoom(), event.calculateCentroid())
                        session.camera.panBy(event.calculatePan())
                    } else if (!multi) {
                        val pos = pressed.first().position
                        if (!drag.moved && (pos - down).getDistance() > DRAG_SLOP * dp) {
                            drag.moved = true
                            val held = drag.grab
                            lifted = liftLead(session, held)
                            if (
                                held is Grab.Pin &&
                                    !held.fromTray &&
                                    held.part.pins[held.pin] != null &&
                                    lifted == null &&
                                    session.runner.safetyProblem != null
                            )
                                drag.grab = null
                        }
                        if (drag.moved) {
                            drag.pos = pos
                            // Scrolling the rack leaves the event unconsumed.
                            if (drag.scrollTray(tray, pos, down, homes(session).size)) {
                                session.puffGazeTarget = null
                                last = pos
                                continue
                            }
                            session.puffGazeTarget =
                                if (!session.arranging && drag.grab.catchesPuffsEye)
                                    session.benchInRoot + pos
                                else null
                            drag.moveTo(session, tray, pos, down, last, dp)
                        }
                        last = pos
                    }
                    event.changes.forEach { it.consume() }
                }
                drag.release(session, tray, down, multi, lifted, dp, haptics)
            } finally {
                // However the gesture ends (released, cancelled), Puff-Puff looks ahead again.
                session.puffGazeTarget = null
            }
        }
    }

/** A lead end pulled out of its hole by a drag, so it can go back if the drag comes to nothing. */
private class LiftedLead(val lead: Grab.Pin, val socket: String) {
    fun putBack(session: LabSession) {
        session.setPin(lead.part.id, lead.pin, socket)
    }
}

private fun liftLead(session: LabSession, grab: Grab?): LiftedLead? {
    val lead = grab as? Grab.Pin ?: return null
    val socket = lead.part.pins[lead.pin] ?: return null
    if (lead.fromTray || !session.setPin(lead.part.id, lead.pin, null)) return null
    return LiftedLead(lead, socket)
}

/** Starts a gesture: decides what the press at [at] took hold of. */
private fun DragState.press(
    session: LabSession,
    tray: Tray,
    at: Offset,
    touch: Boolean,
    dp: Float,
) {
    this.touch = touch
    pos = at
    moved = false
    candidate = null
    candidatePins = emptyList()
    trayScrolling = false
    val homes = homes(session)
    val count = homes.size
    val inStorage = tray.contains(at, count)
    val home = if (inStorage) homes.getOrNull(tray.slotAt(at, count, trayScroll)) else null
    // Resizing belongs to Arrange workspace. Moving works in both modes: by the handle while
    // learning, and anywhere on the organiser while arranging, when its parts cannot be picked up.
    val arranging = session.arranging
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
                    buildViews(session, tray, dp, this).filter { view ->
                        if (inStorage)
                            view.inTray &&
                                view.part === home &&
                                tray.rackBounds(count).overlaps(view.bounds)
                        else !view.inTray
                    }
                hit(session, touchable, at, dp)
            }
        }
    if (carrying) {
        trayAtDown = tray.rackOrigin(count)
        session.workspace.front = Panel.Tray
    }
    if (resizing) {
        scaleAtDown = session.trayScale
        session.workspace.front = Panel.Tray
    }
    if (grab is Grab.Pan && tray.contains(at, count)) grab = Grab.TrayPan
}

/**
 * A drag along the rack that began on a part in it scrolls the rack instead of taking the part out.
 * Returns true while the rack is scrolling.
 */
private fun DragState.scrollTray(tray: Tray, pos: Offset, down: Offset, count: Int): Boolean {
    if (!grab.takenFromTray || !(trayScrolling || tray.isScroll(pos, down, count))) return false
    trayScrolling = true
    trayScroll = tray.scrolled(trayScrollAtDown, pos, down, count)
    return true
}

/** Follows a drag: carries a part or lead, turns a dial, pans the bench or moves the rack. */
private fun DragState.moveTo(
    session: LabSession,
    tray: Tray,
    pos: Offset,
    down: Offset,
    last: Offset,
    dp: Float,
) {
    when (val grabbed = grab) {
        is Grab.Whole -> {
            val near =
                nearestFit(session, grabbed.part, pos + grabbed.anchorOffset, PART_REACH * dp)
            candidate = near
            candidatePins =
                near?.let { session.runner.fit(grabbed.part.id, it)?.values } ?: emptyList()
        }
        is Grab.Pin -> {
            val near = nearestLeadSocket(session, grabbed, pos, LEAD_REACH * dp)
            candidate = near
            candidatePins = listOfNotNull(near)
        }
        is Grab.Turn ->
            session.act(
                grabbed.part.id,
                ActionKind.TURN,
                (grabbed.start + (pos.x - down.x) / (TURN_SPAN * dp)).coerceIn(0.0, 1.0),
            )
        is Grab.Pan,
        null -> session.camera.panBy(pos - last)
        Grab.TrayPan -> trayScroll = tray.scrolled(trayScrollAtDown, pos, down, homes(session).size)
        Grab.TrayResize -> {
            val base = tray.thickness / session.trayScale * scaleAtDown
            session.scaleTray(scaleAtDown * (base + tray.grow(down, pos)) / base, save = false)
        }
        // The organiser follows the finger anywhere on the bench, kept whole and below the top bar.
        Grab.TrayMove -> session.trayAt = tray.clamp(trayAtDown + (pos - down), homes(session).size)
        else -> {}
    }
}

/** Ends a gesture: a tap acts on what it hit, a drag puts down what it carried. */
private fun DragState.release(
    session: LabSession,
    tray: Tray,
    down: Offset,
    multi: Boolean,
    lifted: LiftedLead?,
    dp: Float,
    haptics: HapticFeedback,
) {
    val grabbed = grab
    if (grabbed === Grab.TrayResize) {
        session.scaleTray(session.trayScale)
        grab = null
        moved = false
        return
    }
    if (grabbed === Grab.TrayMove) {
        if (moved) session.panelMoved()
        grab = null
        moved = false
        return
    }
    (grabbed as? Grab.Press)?.let { session.act(it.part.id, ActionKind.PRESS, 0.0) }
    when {
        multi -> lifted?.putBack(session)
        !moved -> tapAt(session, tray, grabbed, down, dp, haptics)
        !trayScrolling -> drop(session, tray, grabbed, lifted, haptics)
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
    session: LabSession,
    tray: Tray,
    grabbed: Grab?,
    at: Offset,
    dp: Float,
    haptics: HapticFeedback,
) {
    val armed = currentPlacement(session)
    val sameLead =
        armed is Grab.Pin &&
            grabbed is Grab.Pin &&
            armed.part === grabbed.part &&
            armed.pin == grabbed.pin
    // A probe can land beside an existing lead, even when that lead's hit target is wider than the
    // hole.
    val probeTarget =
        armed is Grab.Pin &&
            session.field.isInstrument(armed.part) &&
            grabbed is Grab.Pin &&
            grabbed.part !== armed.part
    val socket =
        if (
            armed != null &&
                !tray.contains(at, homes(session).size) &&
                (grabbed is Grab.Pan || grabbed is Grab.Fixed || sameLead || probeTarget)
        )
            placementSocket(session, armed, at, TAP_REACH * dp)
        else null
    if (armed != null && socket != null) {
        commit(session, armed, socket, haptics)
        return
    }
    val dialClicked = tap(session, grabbed, at, tray, dp)
    if (dialClicked && session.hapticsOn)
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    val waiting =
        when {
            session.runner.completed ||
                session.runner.currentStep?.kind in setOf(StepKind.PICK, StepKind.PROBE) -> null
            grabbed is Grab.Whole && grabbed.fromTray && session.selected == grabbed.part.id ->
                grabbed
            grabbed is Grab.Pin && session.selected == grabbed.part.id -> grabbed
            else -> null
        }
    placement = waiting?.let { PendingPlacement(it, session.runner.stepIndex) }
}

/** Lets go of a carried part or lead: into a socket, back in its drawer, or down on the bench. */
private fun DragState.drop(
    session: LabSession,
    tray: Tray,
    grabbed: Grab?,
    lifted: LiftedLead?,
    haptics: HapticFeedback,
) {
    val near = candidate
    val count = homes(session).size
    val overRack = tray.canDrop(pos, count)
    when (grabbed) {
        is Grab.Whole ->
            when {
                overRack && !grabbed.fromTray -> putAway(session, grabbed.part, tray, this)
                overRack -> {}
                near != null -> commit(session, grabbed, near, haptics)
                // Nowhere to plug in: it is put down on the bench where it was let go.
                else -> restWhole(session, grabbed, pos)
            }
        is Grab.Pin ->
            when {
                overRack && !grabbed.fromTray && !session.field.isInstrument(grabbed.part) ->
                    if (!putAway(session, grabbed.part, tray, this)) lifted?.putBack(session)
                overRack || tray.contains(pos, count) -> lifted?.putBack(session)
                near != null -> commit(session, grabbed, near, haptics)
                else -> restLead(session, grabbed, pos)
            }
        else -> {}
    }
}

private fun DragState.commit(
    session: LabSession,
    grab: Grab,
    socket: String,
    haptics: HapticFeedback,
) {
    snap = commitPlacement(session, grab, socket) ?: return
    placement = null
    if (session.selected != null) session.select(null)
    if (session.hapticsOn && !session.ui.completed)
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
}
