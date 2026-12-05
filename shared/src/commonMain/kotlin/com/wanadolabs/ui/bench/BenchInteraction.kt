package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.isInstrument
import com.wanadolabs.core.lab.FeedbackKind
import com.wanadolabs.core.lab.StepKind
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.lab.LabSession
import kotlin.math.max
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.labsession_wrong_drawer

// How touches become lab actions: what a touch landed on, carrying a part, putting it down,
// plugging it in. Distances are in dp unless named otherwise.

/** What the lab selects when the board itself is tapped. */
internal const val BOARD_SELECTION = "breadboard"

/** How near a touch must be to a lead end, or a tap to a hole while testing holes. */
private const val PIN_REACH = 26f
private const val PROBE_REACH = 18f

/**
 * A meter probe still hanging at the meter is held by its handle, this many mm back from the tip.
 */
private const val PROBE_HANDLE_MM = 24f

/** Every part is at least this wide to touch, and has this much margin round it. */
private const val FINGERTIP = 44f
private const val BENCH_MARGIN = 6f
private const val TRAY_MARGIN = 10f

/** Held by its body, a lead picks up its nearest end if that end is within this distance. */
private const val LEAD_BODY_REACH = 90f

/** A wire laid down whole lies this many mm below where its held end was let go. */
private const val LAID_DOWN_DROP_MM = 6.0

/** What a press took hold of. */
internal sealed interface Grab {
    /** A one-piece part, held at [anchorOffset] from its [anchorPin]. */
    class Whole(
        val part: Part,
        val anchorPin: String,
        val anchorOffset: Offset,
        val fromTray: Boolean,
    ) : Grab

    /** One end of a lead or probe. */
    class Pin(val part: Part, val pin: String, val fromTray: Boolean) : Grab

    /** A dial, turned from its position [start] (0 to 1). */
    class Turn(val part: Part, val start: Double) : Grab

    /** A push button, held down until the press ends. */
    class Press(val part: Part) : Grab

    /** A part that cannot be moved, such as the battery or the meter's body. */
    class Fixed(val part: Part) : Grab

    /** The bench itself. */
    object Pan : Grab

    /** The parts rack's contents, scrolled. */
    object TrayPan : Grab

    /** The rack itself, carried by its handle to another edge of the bench. */
    object TrayMove : Grab

    /**
     * The rack's outer corner, dragged to make the rack (and the parts in it) bigger or smaller.
     */
    object TrayResize : Grab
}

/** What the current gesture is doing, and what the bench remembers between gestures. */
internal class DragState {
    /** What the press took hold of; null between gestures and when it took nothing. */
    var grab: Grab? = null
    /** Where the pointer is now. */
    var pos = Offset.Zero
    /** Whether the press has travelled far enough to be a drag rather than a tap. */
    var moved = false
    /** Whether the gesture is a finger on a touch screen (which gets the magnifier). */
    var touch = false
    /** The socket a carried part or lead end would go into if let go now. */
    var candidate: String? = null
    /** Every socket the carried part would occupy at [candidate], for the guide rings. */
    var candidatePins: Collection<String> = emptyList()
    var trayScroll = 0f
    var trayScrollAtDown = 0f
    var trayScrolling = false
    /** Whether the organiser has been opened at its first full drawer yet. */
    var trayPrimed = false
    /** Where the organiser's corner was when it was picked up by its handle. */
    var trayAtDown = Offset.Zero
    /** The rack's scale when a resize began. */
    var scaleAtDown = 1f
    /** A part tapped to be placed by a second tap on a socket; see [currentPlacement]. */
    var placement: PendingPlacement? = null
    var snap: PlacementSnap? = null
    /**
     * Where each loose lead end is drawn, keyed "partId.pin". They chase their target so wires
     * swing and settle.
     */
    val trail = HashMap<String, Offset>()
    /** The lab clock when [trail] last moved; null before the first frame. */
    var trailTime: Float? = null
}

/** A part (or lead end) tapped during lab step [step], waiting for a tap on a socket. */
internal class PendingPlacement(val grab: Grab, val step: Int)

/** A part that just went into [sockets] at time [at], for the burst drawn there. */
internal data class PlacementSnap(val part: Part, val sockets: List<String>, val at: Float)

/** Whether the grab took a part (or a lead end) from its drawer in the parts tray. */
internal val Grab?.takenFromTray: Boolean
    get() =
        when (this) {
            is Grab.Whole -> fromTray
            is Grab.Pin -> fromTray
            else -> false
        }

/** The part a grab carries to a socket, or null for grabs that don't carry anything. */
internal fun Grab?.partForPlacement(): Part? =
    when (this) {
        is Grab.Whole -> part
        is Grab.Pin -> part
        else -> null
    }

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
        session.toTray(part.id)
        return true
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
 * off the bench) is laid down whole; a wire with another end still plugged in keeps that end where
 * it is.
 */
internal fun restLead(session: LabSession, held: Grab.Pin, at: Offset) {
    val here = session.camera.toMm(at)
    val spots = LinkedHashMap<String, PointMm>()
    spots[held.pin] = here
    if (held.part.inTray || held.part.pins.values.all { it == null }) {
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

/** Decides what a touch has landed on. Connectors win over bodies; bodies win over the bench. */
internal fun hit(session: LabSession, views: List<PartView>, at: Offset, dp: Float): Grab {
    val reach = PIN_REACH * dp
    var best: Grab? = null
    var bestDistance = Float.MAX_VALUE
    for (view in views.asReversed()) {
        val type = session.field.partTypes[view.part.type] ?: continue
        if (view.part.fixed || view.inTray || !type.freePins) continue
        for ((name, pos) in view.pins) {
            // A meter probe hanging at the meter is held by its handle, which runs about two
            // centimetres back from the tip. Once it touches the circuit it gets the usual reach,
            // so it can't steal touches meant for the parts around it.
            val pinReach =
                if (session.field.isInstrument(view.part) && view.part.pins[name] == null)
                    max(reach, PROBE_HANDLE_MM * session.camera.scale)
                else reach
            val distance = (pos - at).getDistance()
            if (distance < pinReach && distance < bestDistance) {
                bestDistance = distance
                best = Grab.Pin(view.part, name, false)
            }
        }
    }
    if (best != null) return best
    for (view in views.asReversed()) {
        val type = session.field.partTypes[view.part.type] ?: continue
        // Every part is at least a fingertip (44dp) wide to touch, however far the bench is zoomed
        // out: a placed LED is a few pixels on a phone, and a miss pans the whole bench instead.
        val base = (if (view.inTray) TRAY_MARGIN else BENCH_MARGIN) * dp
        val padX = maxOf(base, (FINGERTIP * dp - view.bounds.width) / 2)
        val padY = maxOf(base, (FINGERTIP * dp - view.bounds.height) / 2)
        val box =
            Rect(
                view.bounds.left - padX,
                view.bounds.top - padY,
                view.bounds.right + padX,
                view.bounds.bottom + padY,
            )
        if (view.bounds.isEmpty || !box.contains(at)) continue
        if (view.part.fixed || session.field.isInstrument(view.part)) return Grab.Fixed(view.part)
        if (view.inTray) {
            return if (type.freePins) Grab.Pin(view.part, type.pins.first(), true)
            else Grab.Whole(view.part, type.pins.first(), Offset.Zero, true)
        }
        // A lead or probe held by its body (a probe's handle, a wire's middle) picks up its nearest
        // end, the way a hand would, instead of letting the touch fall through to the bench.
        if (type.freePins) {
            val near = view.pins.minByOrNull { (_, pos) -> (pos - at).getDistance() } ?: continue
            if ((near.value - at).getDistance() > LEAD_BODY_REACH * dp) continue
            return Grab.Pin(view.part, near.key, false)
        }
        if (ActionKind.TURN in type.actions)
            return Grab.Turn(view.part, session.field.dialPosition(view.part))
        if (ActionKind.PRESS in type.actions) return Grab.Press(view.part)
        val first = type.pins.first()
        return Grab.Whole(view.part, first, (view.pins[first] ?: at) - at, false)
    }
    return Grab.Pan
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
    if (grab is Grab.Fixed && session.renderer.hitsFixedDial(grab.part, at, session.camera)) {
        session.act(grab.part.id, ActionKind.TOGGLE)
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
