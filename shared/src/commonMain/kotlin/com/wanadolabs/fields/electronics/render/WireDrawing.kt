package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.fields.electronics.WireColor

/*
 * Jumper wires and the battery connector’s leads.
 */

/** A solid-core jumper wire bowing between its two ends. */
internal fun DrawScope.drawJumper(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    inTray: Boolean,
) {
    val from = pins[Pin.A] ?: return
    val to = pins[Pin.B] ?: return
    val color = wireColor(WireColor.of(part.texts[PartKey.COLOR]))
    val cable = arc(from, to, s)
    val seatedA = !inTray && part.pins[Pin.A] != null
    val seatedB = !inTray && part.pins[Pin.B] != null
    wire(
        trimmed(cable, shoulderOf(seatedA) * s, shoulderOf(seatedB) * s),
        color,
        Cal.JUMPER_WIDTH.toFloat() * s,
        s,
    )
    leadEnd(from, cable.c1, s, color, seatedA)
    leadEnd(to, cable.c2, s, color, seatedB)
}

/**
 * A battery snap's lead: it leaves the snap level, sideways, and only then turns to its hole, so it
 * runs clear of the battery's printed label instead of across it.
 */
internal fun snapLead(from: Offset, to: Offset): Curve {
    val run = to.x - from.x
    return Curve(
        from,
        from + Offset(run * SNAP_LEAD_LEVEL, 0f),
        Offset(from.x + run * SNAP_LEAD_LEVEL, to.y),
        to,
    )
}

/** How far along its run (as a share) a snap's lead stays level before it turns to its hole. */
private const val SNAP_LEAD_LEVEL = .6f

/** The battery snap and its red and black leads, each coloured after its pin. */
internal fun DrawScope.drawConnector(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    inTray: Boolean,
) {
    val cap = pins[Pin.CAP] ?: return
    val w = Cal.SNAP_W.toFloat() * s
    val h = Cal.SNAP_H.toFloat() * s
    for ((pin, wire, y) in
        listOf(Triple(Pin.RED, WireColor.RED, -.2f), Triple(Pin.BLACK, WireColor.BLACK, .2f))) {
        val end = pins[pin] ?: continue
        val color = wireColor(wire)
        val cable = snapLead(cap + Offset(w * .3f, h * y), end)
        wire(cable, color, 1.45f * s, s)
        leadEnd(end, cable.c2, s, color, !inTray && part.pins[pin] != null)
    }
    drawSnap(cap, w, h, s)
}
