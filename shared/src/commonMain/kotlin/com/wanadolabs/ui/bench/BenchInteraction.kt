package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.Offset
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.lab.FeedbackKind
import com.wanadolabs.core.lab.StepKind
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.lab.LabSession
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.labsession_wrong_drawer

// How touches become lab actions: what a touch landed on, carrying a part, putting it down,
// plugging it in. Distances are in dp unless named otherwise.

/** What the lab selects when the board itself is tapped. */
internal const val BOARD_SELECTION = "breadboard"

/** How near a tap must be to a hole while testing holes. */
private const val PROBE_REACH = 18f

/** A wire laid down whole lies this many mm below where its held end was let go. */
private const val LAID_DOWN_DROP_MM = 6.0

/**
 * Puts a carried part back in the cabinet, but only in a drawer for its own kind, as in a shared
 * workshop where the next person looks for resistors in the resistor drawer. A wrong drawer is
 * refused with a word from Puff-Puff, and the part stays where it was. Returns true when the part
 * went in.
 */
internal fun putAway(session: LabSession, part: Part, tray: Tray, drag: DragState): Boolean {
    val homes = homes(session)
    val target = homes.getOrNull(tray.slotAt(drag.pos, homes.size, drag.trayScroll))
    if (target == null || fitsDrawer(homes, target, part)) {
        return session.toTray(part.id)
    }
    session.notice(
        UiText.Resource(
            Res.string.labsession_wrong_drawer,
            session.renderer.drawerName(target.type),
            session.renderer.drawerName(part.type),
        ),
        FeedbackKind.BAD,
    )
    return false
}

/** Lays a one-piece part down on the bench where it was dropped, keeping its shape. */
internal fun restWhole(session: LabSession, held: Grab.Whole, at: Offset) {
    val cam = session.camera
    val natural = session.renderer.naturalPins(held.part)
    val anchor = natural[held.anchorPin] ?: return
    val origin = at + held.anchorOffset
    val spots = natural.mapValues { (_, mm) ->
        cam.toMm(
            origin +
                Offset(
                    ((mm.x - anchor.x) * cam.scale).toFloat(),
                    ((mm.y - anchor.y) * cam.scale).toFloat(),
                )
        )
    }
    session.rest(held.part.id, spots)
}

/**
 * Lays a lead end down where it was dropped. A wire carried whole (from the cabinet, or picked up
 * off the bench) is laid down whole; a wire with another end still plugged in, or one whose end was
 * just pulled out of its hole ([wasPlugged]), keeps its other end where it is.
 */
internal fun restLead(
    session: LabSession,
    held: Grab.Pin,
    at: Offset,
    wasPlugged: Boolean,
) {
    val here = session.camera.toMm(at)
    val spots = LinkedHashMap<String, PointMm>()
    spots[held.pin] = here
    // An end just pulled out of its hole is laid down alone: its other end stays where it was.
    if (held.part.inTray || !wasPlugged && held.part.pins.values.all { it == null }) {
        val natural = session.renderer.naturalPins(held.part)
        val heldEnd = natural[held.pin]
        if (heldEnd != null)
            for ((name, mm) in natural) if (name != held.pin) {
                spots[name] =
                    PointMm(
                        here.x + (mm.x - heldEnd.x),
                        here.y + (mm.y - heldEnd.y) + LAID_DOWN_DROP_MM,
                    )
            }
    }
    session.rest(held.part.id, spots)
}

/**
 * The part tapped to be placed next, while it is still selected, unchanged and on the same step;
 * otherwise null.
 */
internal fun DragState.currentPlacement(session: LabSession): Grab? {
    val pending = placement ?: return null
    val part = pending.grab.partForPlacement() ?: return null
    return pending.grab.takeIf {
        session.selected == part.id &&
            session.runner.scene.part(part.id) === part &&
            session.runner.stepIndex == pending.step
    }
}

internal fun placementSocket(session: LabSession, grab: Grab, at: Offset, reach: Float): String? =
    when (grab) {
        is Grab.Whole -> nearestFit(session, grab.part, at, reach)
        is Grab.Pin -> nearestLeadSocket(session, grab, at, reach)
        else -> null
    }

/** The nearest socket within [reach] where a one-piece part fits. */
internal fun nearestFit(session: LabSession, part: Part, at: Offset, reach: Float): String? =
    nearestSocket(session, at, reach) { session.runner.fit(part.id, it) != null }

/**
 * The nearest socket within [reach] that a lead end may go into, including any the field offers
 * that lead beyond its holes (a battery clip also fits the battery).
 */
internal fun nearestLeadSocket(
    session: LabSession,
    lead: Grab.Pin,
    at: Offset,
    reach: Float,
): String? =
    nearestSocket(
        session,
        at,
        reach,
        extra = session.field.extraSockets(lead.part, lead.pin),
    ) {
        session.runner.canSetPin(lead.part.id, lead.pin, it)
    }

/** Puts the carried part into [socket]. Returns what to show, or null when the lab refused it. */
internal fun commitPlacement(session: LabSession, grab: Grab, socket: String): PlacementSnap? {
    val part = grab.partForPlacement() ?: return null
    val sockets =
        when (grab) {
            is Grab.Whole -> {
                val fit = session.runner.fit(part.id, socket) ?: return null
                if (!session.place(part.id, socket)) return null
                fit.values.distinct()
            }
            is Grab.Pin -> {
                if (!session.setPin(part.id, grab.pin, socket)) return null
                listOf(socket)
            }
            else -> return null
        }
    return PlacementSnap(part, sockets, session.time)
}

/**
 * The socket nearest [at] on screen, within [within] pixels, that [accepts] allows; [extra] adds
 * sockets beyond the workspace's own.
 */
internal fun nearestSocket(
    session: LabSession,
    at: Offset,
    within: Float,
    extra: List<String> = emptyList(),
    accepts: (String) -> Boolean,
): String? {
    val workspace = session.runner.scene.workspace
    var best: String? = null
    var bestDistance = within
    for (socket in session.field.allSockets(workspace) + extra) {
        val pos = session.field.socketPos(workspace, socket) ?: continue
        val distance = (session.camera.toPx(pos) - at).getDistance()
        if (distance < bestDistance && accepts(socket)) {
            bestDistance = distance
            best = socket
        }
    }
    return best
}

/**
 * A tap on what [grab] hit: answers a pick step, tests a hole, flips a switch, or selects a part or
 * the board. Returns true when it clicked a fixed part's dial, for a haptic tick.
 */
internal fun tap(session: LabSession, grab: Grab?, at: Offset, tray: Tray, dp: Float): Boolean {
    val step = session.runner.currentStep
    val part =
        when (grab) {
            is Grab.Whole -> grab.part
            is Grab.Pin -> grab.part
            is Grab.Turn -> grab.part
            is Grab.Fixed -> grab.part
            else -> null
        }
    if (step?.kind == StepKind.PICK && !session.runner.completed) {
        val symbol =
            session.lab.card?.let { card ->
                session.renderer
                    .cardTargets(card, session.camera.toPx(session.renderer.cardRect))
                    .firstOrNull { it.second.contains(at) }
                    ?.first
            }
        (symbol ?: part?.id)?.let { session.pick(it) }
        return false
    }
    // A tap on one of a fixed part's sockets moves its lead there (a meter's red lead to mA).
    val socket =
        if (grab is Grab.Fixed) session.renderer.fixedSocketAt(grab.part, at, session.camera)
        else null
    if (grab is Grab.Fixed && socket != null) {
        session.act(grab.part.id, ActionKind.CONNECT, socket)
        return true
    }
    if (grab is Grab.Fixed && session.renderer.hitsFixedDial(grab.part, at, session.camera)) {
        // A tap on a printed range turns straight to it; a tap on the knob clicks it round once.
        val mark = session.renderer.fixedDialTurn(grab.part, at, session.camera)
        if (mark != null) session.act(grab.part.id, ActionKind.TURN, mark)
        else session.act(grab.part.id, ActionKind.TOGGLE)
        return true
    }
    // While testing holes, a tap tests the hole under it, even where a wire's end overlaps it.
    val probed =
        if (
            step?.kind == StepKind.PROBE &&
                !session.runner.completed &&
                !tray.contains(at, homes(session).size)
        )
            nearestSocket(session, at, PROBE_REACH * dp) { true }
        else null
    val actions = part?.let { session.field.partTypes[it.type]?.actions }.orEmpty()
    when {
        probed != null && grab !is Grab.Fixed && grab !is Grab.Press -> session.tapSocket(probed)
        // A switch on the bench flips when tapped; a part in its drawer turns over instead.
        grab is Grab.Whole && !grab.fromTray && ActionKind.TOGGLE in actions ->
            session.act(grab.part.id, ActionKind.TOGGLE)
        grab is Grab.Whole && grab.fromTray && ActionKind.FLIP in actions ->
            session.act(grab.part.id, ActionKind.FLIP)
        part != null -> session.select(part.id)
        grab is Grab.Press -> {}
        else ->
            session.select(
                if (session.camera.toPx(session.renderer.workspaceBounds).contains(at))
                    BOARD_SELECTION
                else null
            )
    }
    return false
}
