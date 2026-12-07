package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.isInstrument
import com.wanadolabs.core.lab.FeedbackKind
import com.wanadolabs.core.lab.StepKind
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.Panel
import com.wanadolabs.ui.screens.lab.arranging
import com.wanadolabs.ui.screens.lab.carryLead
import com.wanadolabs.ui.screens.lab.endTurn
import com.wanadolabs.ui.screens.lab.hapticsOn
import com.wanadolabs.ui.screens.lab.scaleTray
import com.wanadolabs.ui.screens.lab.turning
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.bench_no_fit
import wanadolabs.shared.generated.resources.bench_plug_keyed

// One pointer on the bench, from press to release, as lab actions: what it took hold of, where a
// carried part would go, and what letting go does. BenchGestures feeds it the pointer's events;
// tests drive it directly. Distances below are in dp.

/** How far a finger travels before a press becomes a drag. */
private const val DRAG_SLOP = 8f

/** How near a carried part, or a carried lead end, must come to a socket to show it will go in. */
private const val PART_REACH = 22f
private const val LEAD_REACH = 24f

/**
 * Let go with no socket showing, a part still goes into the nearest socket it fits within this many
 * times the reach, rather than lying over the board looking plugged in.
 */
private const val SETTLE_REACH = 1.7f

/** How near a tap must land to a socket to put the part waiting to be placed into it. */
private const val TAP_REACH = 25f

/** A sideways drag this long turns a dial from one end to the other. */
internal const val TURN_SPAN = 300f

/** One press on the bench, from [down] to release. */
internal class BenchPointer(
    private val session: LabSession,
    private val drag: DragState,
    private val dp: Float,
    private val haptics: HapticFeedback,
) {
    private var down = Offset.Zero
    private var last = Offset.Zero
    private var multi = false
    private var lifted: LiftedLead? = null
    /** True once the press carries what it took, so the tray no longer scrolls under it. */
    private var carrying = false

    /** The press at [at]: decides what it took hold of. */
    fun press(at: Offset, tray: Tray, touch: Boolean) {
        down = at
        last = at
        multi = false
        lifted = null
        carrying = false
        drag.press(session, tray, at, touch, dp)
        drag.trayScrollAtDown = drag.trayScroll
        (drag.grab as? Grab.Press)?.let { session.act(it.part.id, ActionKind.PRESS, 1.0) }
    }

    /** A second finger came down: the gesture is a pinch from now on. */
    fun pinch() {
        multi = true
    }

    /** The pointer moved to [pos]. */
    fun move(pos: Offset, tray: Tray) {
        if (multi) return
        if (!drag.moved && (pos - down).getDistance() > DRAG_SLOP * dp) {
            drag.moved = true
            val held = drag.grab
            // A dial turns from here: the few dp it took to tell a turn from a tap don't jump it.
            if (held is Grab.Turn) {
                down = pos
                last = pos
            }
            lifted = liftLead(held)
            // A lead end the bench would not let go of (the circuit is live) stays where it is, and
            // the drag that tried it moves nothing else: not the bench under it either.
            if (
                held is Grab.Pin &&
                    !held.fromTray &&
                    held.part.pins[held.pin] != null &&
                    lifted == null
            )
                drag.grab = Grab.Fixed(held.part)
        }
        if (!drag.moved) return
        drag.pos = pos
        if (!carrying && drag.scrollTray(tray, pos, down, homes(session).size)) {
            session.bench.puffGazeTarget = null
            last = pos
            return
        }
        // A part taken from the tray is carried from here on, even back over the tray.
        carrying = true
        session.bench.puffGazeTarget =
            if (!session.arranging && drag.grab.catchesPuffsEye) session.bench.benchInRoot + pos
            else null
        drag.moveTo(session, tray, pos, down, last, dp)
        last = pos
    }

    /** The last finger lifted: a tap acts on what it hit, a drag puts down what it carried. */
    fun release(tray: Tray) {
        val grabbed = drag.grab
        session.bench.puffGazeTarget = null
        if (grabbed === Grab.TrayResize) {
            session.scaleTray(session.trayScale)
            drag.endGesture()
            return
        }
        if (grabbed is Grab.TrayPage) {
            val count = homes(session).size
            val step = tray.page(count) * if (grabbed.forward) 1 else -1
            drag.trayScroll = (drag.trayScroll + step).coerceIn(0f, tray.maxScroll(count))
            drag.endGesture()
            return
        }
        if (grabbed === Grab.TrayMove) {
            if (drag.moved) session.panelMoved()
            drag.endGesture()
            return
        }
        (grabbed as? Grab.Press)?.let { session.act(it.part.id, ActionKind.PRESS, 0.0) }
        if (grabbed is Grab.Turn) session.endTurn()
        when {
            multi -> lifted?.putBack(session)
            !drag.moved -> tapAt(tray, grabbed)
            !drag.trayScrolling -> {
                drop(tray, grabbed)
                if (grabbed is Grab.Pin && grabbed.fromTray) anchor(grabbed.part)
            }
        }
        // A lead carried off its hole is down now: the steps judge where it went.
        session.endTurn()
        drag.endGesture()
    }

    /** Plugs a part's fixed end into its source once the part is out of the tray. */
    private fun anchor(part: Part) {
        if (part.inTray) return
        val (end, source) = session.renderer.anchoredEnd(part) ?: return
        if (part.pins[end] == null && session.runner.canSetPin(part.id, end, source))
            session.setPin(part.id, end, source)
    }

    private fun liftLead(grab: Grab?): LiftedLead? {
        val lead = grab as? Grab.Pin ?: return null
        val socket = lead.part.pins[lead.pin] ?: return null
        if (lead.fromTray) return null
        // Held before it comes out, so no step finishes on the moment it is out of its hole.
        session.carryLead()
        if (!session.setPin(lead.part.id, lead.pin, null)) {
            session.endTurn()
            return null
        }
        return LiftedLead(lead, socket)
    }

    /**
     * A tap. With a part waiting to be placed, a tap near a socket puts it there; otherwise the tap
     * goes to [tap], and may leave the part it selected waiting to be placed.
     */
    private fun tapAt(tray: Tray, grabbed: Grab?) {
        val armed = drag.currentPlacement(session)
        val sameLead =
            armed is Grab.Pin &&
                grabbed is Grab.Pin &&
                armed.part === grabbed.part &&
                armed.pin == grabbed.pin
        // A probe can land beside an existing lead, even when that lead's hit target is wider than
        // the hole.
        val probeTarget =
            armed is Grab.Pin &&
                session.field.isInstrument(armed.part) &&
                grabbed is Grab.Pin &&
                grabbed.part !== armed.part
        val socket =
            if (
                armed != null &&
                    !tray.contains(down, homes(session).size) &&
                    (grabbed is Grab.Pan || grabbed is Grab.Fixed || sameLead || probeTarget)
            )
                placementSocket(session, armed, down, TAP_REACH * dp)
            else null
        if (armed != null && socket != null) {
            commit(armed, socket)
            return
        }
        val dialClicked = tap(session, grabbed, down, tray, dp)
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
        drag.placement = waiting?.let { PendingPlacement(it, session.runner.stepIndex) }
    }

    /**
     * Lets go of a carried part or lead: into a socket, back in its drawer, or down on the bench.
     */
    private fun drop(tray: Tray, grabbed: Grab?) {
        val pos = drag.pos
        val near = drag.candidate
        val count = homes(session).size
        val overRack = tray.canDrop(pos, count)
        when (grabbed) {
            is Grab.Whole ->
                when {
                    overRack && !grabbed.fromTray -> putAway(session, grabbed.part, tray, drag)
                    overRack -> {}
                    near != null -> commit(grabbed, near)
                    else -> settleWhole(grabbed, pos)
                }
            is Grab.Pin ->
                when {
                    overRack && !grabbed.fromTray && !session.field.isInstrument(grabbed.part) ->
                        if (!putAway(session, grabbed.part, tray, drag)) lifted?.putBack(session)
                    overRack || tray.contains(pos, count) -> lifted?.putBack(session)
                    near != null -> commit(grabbed, near)
                    else -> settleLead(grabbed, pos)
                }
            else -> {}
        }
    }

    /**
     * A one-piece part let go with no socket showing: into the nearest socket it fits a little
     * further off; else, over the work, back where it came from with a word, so it never lies over
     * the board looking plugged in; else down on the mat.
     */
    private fun settleWhole(grabbed: Grab.Whole, pos: Offset) {
        val anchor = pos + grabbed.anchorOffset
        nearestFit(session, grabbed.part, anchor, PART_REACH * SETTLE_REACH * dp)?.let {
            commit(grabbed, it)
            return
        }
        if (session.camera.toPx(session.renderer.workspaceBounds).contains(anchor)) {
            // The power comes first: a part that may not move now says so, not that it didn't fit.
            if (!grabbed.fromTray && !session.runner.mayRemove(grabbed.part.id)) return
            // On a socket made for another kind of part it is a wrong move, with its reason.
            val wrong = wrongSocket(grabbed.part, null, anchor, PART_REACH * dp)
            val counted = wrong != null && session.runner.refused(grabbed.part.id, null, wrong)
            val note =
                wrong?.let { session.renderer.wrongSlotNote(grabbed.part, it) }
                    ?: UiText.Resource(Res.string.bench_no_fit)
            session.notice(note, if (counted) FeedbackKind.BAD else FeedbackKind.INFO)
            return
        }
        restWhole(session, grabbed, pos)
    }

    /**
     * A lead end let go with no socket showing: into a socket a little further off, or the one
     * whose part it was dropped on (a snap on its battery); refused by a keyed socket with a word;
     * otherwise laid down where it was let go.
     */
    private fun settleLead(grabbed: Grab.Pin, pos: Offset) {
        val reach = LEAD_REACH * SETTLE_REACH * dp
        val covered =
            session.renderer
                .socketCovering(grabbed.part, grabbed.pin, session.camera.toMm(pos))
                ?.takeIf { session.runner.canSetPin(grabbed.part.id, grabbed.pin, it) }
        val socket = covered ?: nearestLeadSocket(session, grabbed, pos, reach)
        if (socket != null) {
            if (commit(grabbed, socket)) return
            lifted?.putBack(session)
            return
        }
        val keyed =
            nearestSocket(session, pos, LEAD_REACH * dp) {
                !session.field.pinAllowed(grabbed.part, grabbed.pin, it)
            }
        if (keyed != null) {
            lifted?.putBack(session)
            // A plug pushed at a header of another kind is a wrong move.
            val counted =
                wrongSocket(grabbed.part, grabbed.pin, pos, LEAD_REACH * dp)?.let {
                    session.runner.refused(grabbed.part.id, grabbed.pin, it)
                } == true
            session.notice(
                UiText.Resource(Res.string.bench_plug_keyed),
                if (counted) FeedbackKind.BAD else FeedbackKind.INFO,
            )
            return
        }
        restLead(session, grabbed, pos, wasPlugged = lifted != null)
    }

    /**
     * The socket nearest [at], within [reach], when it is made for another kind than [part] (or its
     * plug [pin]) and none of its own kind is as near, so the learner plainly aimed at it.
     */
    private fun wrongSocket(part: Part, pin: String?, at: Offset, reach: Float): String? {
        val wrong = { socket: String -> session.field.wrongKind(part, pin, socket) }
        val nearest = nearestSocket(session, at, reach) { true } ?: return null
        if (!wrong(nearest)) return null
        return nearest.takeIf { nearestSocket(session, at, reach) { !wrong(it) } == null }
    }

    /** Puts what [grab] carries into [socket]; false when the lab refused it. */
    private fun commit(grab: Grab, socket: String): Boolean {
        drag.snap = commitPlacement(session, grab, socket) ?: return false
        drag.placement = null
        if (session.selected != null) session.select(null)
        if (session.hapticsOn && !session.ui.completed)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        return true
    }
}

/** A lead end pulled out of its hole by a drag, so it can go back if the drag comes to nothing. */
private class LiftedLead(val lead: Grab.Pin, val socket: String) {
    fun putBack(session: LabSession) {
        session.setPin(lead.part.id, lead.pin, socket)
    }
}

/** Forgets the gesture that just ended. */
private fun DragState.endGesture() {
    grab = null
    candidate = null
    candidatePins = emptyList()
    moved = false
    trayScrolling = false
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
    val page = if (arranging) null else tray.pagerAt(at, count, trayScroll)
    val resizing = arranging && tray.onCorner(at, count)
    val carrying =
        !resizing &&
            homes.isNotEmpty() &&
            (tray.onGrip(at, count) || arranging && tray.contains(at, count))
    grab =
        when {
            page != null -> Grab.TrayPage(page)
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
 * A drag along the rack that began on a part in it scrolls the rack instead of taking the part out,
 * until it leaves the rack. Returns true while the rack is scrolling.
 */
private fun DragState.scrollTray(tray: Tray, pos: Offset, down: Offset, count: Int): Boolean {
    if (!grab.takenFromTray || !(trayScrolling || tray.isScroll(pos, down, count))) return false
    // Drawn out of the tray while scrolling it, the part comes too, and the tray scrolls back.
    if (!tray.contains(pos, count)) {
        trayScrolling = false
        trayScroll = trayScrollAtDown
        return false
    }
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
            session.turning(
                grabbed.part.id,
                (grabbed.start + (pos.x - down.x) / (TURN_SPAN * dp)).coerceIn(0.0, 1.0),
            )
        // Dragging round a dial clicks it to each setting the finger points at on the way.
        is Grab.Dial ->
            session.renderer.fixedDialPointedAt(grabbed.part, pos, session.camera)?.let { mark ->
                if (mark != grabbed.mark) {
                    grabbed.mark = mark
                    session.act(grabbed.part.id, ActionKind.TURN, mark)
                }
            }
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
