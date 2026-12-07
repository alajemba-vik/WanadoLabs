package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.isInstrument
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.screens.lab.LabSession

// What a press took hold of. The part drawn on top wins: a touch first goes to the topmost part
// whose drawing is under it, and only a touch on nothing falls back to the nearest part within a
// fingertip, for small parts on a zoomed-out phone. Distances are in dp.

/** How far outside a part's drawing a press still takes it before anything beneath. */
private const val TOUCH_SLOP = 3f

/** With nothing under the press, how near it must be to a lead end to take it. */
private const val PIN_REACH = 26f

/** Every part is at least this wide to touch, and has this much margin round it. */
private const val FINGERTIP = 44f
private const val BENCH_MARGIN = 6f
private const val TRAY_MARGIN = 10f

/** Held by its body, a lead picks up its nearest end if that end is within this distance. */
private const val LEAD_BODY_REACH = 90f

/** Decides what a press at [at] took hold of among [views]. */
internal fun hit(session: LabSession, views: List<PartView>, at: Offset, dp: Float): Grab {
    val topFirst = session.stack.order(views, session.renderer) { it.part }.asReversed()
    for (view in topFirst) {
        if (view.bounds.isEmpty || !drawnUnder(session, view, at, TOUCH_SLOP * dp)) continue
        grabOf(session, view, at)?.let {
            return it
        }
    }
    return nearestLeadEnd(session, topFirst, at, dp) ?: nearestPart(session, topFirst, at, dp)
}

private fun drawnUnder(session: LabSession, view: PartView, at: Offset, slop: Float): Boolean =
    session.renderer.touches(
        view.part,
        view.pins,
        view.pxPerMm,
        session.camera,
        view.inTray,
        at,
        slop,
    )

/** What taking hold of [view] at [at] holds: an end, a dial, a button or the whole part. */
private fun grabOf(session: LabSession, view: PartView, at: Offset): Grab? {
    val type = session.field.partTypes[view.part.type] ?: return null
    val part = view.part
    if (view.inTray) return fromDrawer(session, view)
    if (part.fixed || session.field.isInstrument(part)) {
        // An instrument's probe is held anywhere along its handle; the rest of it stays put.
        val probe = if (type.freePins) probeHeld(session, view, at) else null
        if (probe != null) return Grab.Pin(part, probe, false)
        // A press on a dial can turn it by dragging round, as well as clicking it with a tap.
        if (session.renderer.hitsFixedDial(part, at, session.camera)) return Grab.Dial(part)
        return Grab.Fixed(part)
    }
    if (type.freePins) {
        val near =
            view.pins
                .filter { (name, _) -> !isAnchored(session, part, name) }
                .minByOrNull { (_, pos) -> (pos - at).getDistance() } ?: return null
        return Grab.Pin(part, near.key, false)
    }
    if (ActionKind.TURN in type.actions) return Grab.Turn(part, session.field.dialPosition(part))
    if (ActionKind.PRESS in type.actions) return Grab.Press(part)
    val first = type.pins.first()
    return Grab.Whole(part, first, (view.pins[first] ?: at) - at, false)
}

/** The probe of an instrument whose handle is under [at], or null for the instrument's body. */
private fun probeHeld(session: LabSession, view: PartView, at: Offset): String? =
    view.pins.entries
        .mapNotNull { (name, tip) ->
            val handleEnd =
                session.renderer.leadHandleEnd(
                    view.part,
                    name,
                    tip,
                    view.pxPerMm,
                    session.camera,
                ) ?: return@mapNotNull null
            name to distanceToSegment(at, tip, handleEnd)
        }
        .filter { it.second <= PROBE_GRIP_MM * view.pxPerMm }
        .minByOrNull { it.second }
        ?.first

/** How near (mm) a probe's handle a press must be to take the probe. */
private const val PROBE_GRIP_MM = 3f

/**
 * A part taken out of its drawer. A lead comes by its first end; a one-piece part is held with its
 * legs centred on the pointer, so they go into the holes where it is let go, whatever its body
 * looks like above them (an LED's dome, a resistor's bands).
 */
private fun fromDrawer(session: LabSession, view: PartView): Grab {
    val part = view.part
    val type = session.field.partTypes.getValue(part.type)
    val first = type.pins.first()
    if (type.freePins) {
        // A cable fixed at one end comes out of the tray by its free end.
        val held = type.pins.firstOrNull { it != session.renderer.anchoredEnd(part)?.first }
        return Grab.Pin(part, held ?: first, true)
    }
    val natural = session.renderer.naturalPins(part)
    val unit = natural.mapValues { (_, mm) -> Offset(mm.x.toFloat(), mm.y.toFloat()) }
    val legs =
        if (unit.isEmpty()) session.renderer.bounds(part, unit, 1f, session.camera, true).center
        else unit.values.reduce { sum, at -> sum + at } / unit.size.toFloat()
    val anchor = unit[first] ?: legs
    return Grab.Whole(part, first, (anchor - legs) * session.camera.scale, true)
}

/** True when [pin] is [part]'s fixed end and sits in its source: it is not picked up alone. */
private fun isAnchored(session: LabSession, part: Part, pin: String): Boolean =
    session.renderer.anchoredEnd(part)?.let { (end, source) ->
        end == pin && part.pins[pin] == source
    } == true

/** With nothing under the press: the nearest lead end within reach, as a finger would take it. */
private fun nearestLeadEnd(
    session: LabSession,
    topFirst: List<PartView>,
    at: Offset,
    dp: Float,
): Grab? {
    val reach = PIN_REACH * dp
    var best: Grab? = null
    var bestDistance = Float.MAX_VALUE
    for (view in topFirst) {
        val type = session.field.partTypes[view.part.type] ?: continue
        if (view.part.fixed || view.inTray || !type.freePins) continue
        for ((name, pos) in view.pins) {
            if (isAnchored(session, view.part, name)) continue
            // A meter probe hanging at the meter is held anywhere along the handle the renderer
            // draws; once it touches the circuit it is held by its tip.
            val handleEnd =
                if (view.part.pins[name] == null)
                    session.renderer.leadHandleEnd(
                        view.part,
                        name,
                        pos,
                        view.pxPerMm,
                        session.camera,
                    )
                else null
            val distance =
                if (handleEnd != null) distanceToSegment(at, pos, handleEnd)
                else (pos - at).getDistance()
            if (distance < reach && distance < bestDistance) {
                bestDistance = distance
                best = Grab.Pin(view.part, name, false)
            }
        }
    }
    return best
}

/** With nothing under the press: the topmost part within a fingertip of it, or the bench. */
private fun nearestPart(
    session: LabSession,
    topFirst: List<PartView>,
    at: Offset,
    dp: Float,
): Grab {
    for (view in topFirst) {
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
        if (
            type.freePins &&
                !view.inTray &&
                !view.part.fixed &&
                !session.field.isInstrument(view.part)
        ) {
            // A lead held near its body picks up its nearest end, the way a hand would.
            val near = view.pins.minByOrNull { (_, pos) -> (pos - at).getDistance() } ?: continue
            if ((near.value - at).getDistance() > LEAD_BODY_REACH * dp) continue
        }
        grabOf(session, view, at)?.let {
            return it
        }
    }
    return Grab.Pan
}

/** How far [point] is from the nearest point of the segment from [start] to [end]. */
internal fun distanceToSegment(point: Offset, start: Offset, end: Offset): Float {
    val segment = end - start
    val lengthSquared = segment.getDistanceSquared()
    if (lengthSquared == 0f) return (point - start).getDistance()
    val along = point - start
    val share = ((along.x * segment.x + along.y * segment.y) / lengthSquared).coerceIn(0f, 1f)
    return (point - (start + segment * share)).getDistance()
}
