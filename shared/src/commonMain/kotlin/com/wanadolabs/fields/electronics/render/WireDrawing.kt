package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.fields.electronics.WireColor
import com.wanadolabs.ui.bench.Camera

/*
 * Jumper wires and the battery connector’s leads.
 */

/** A solid-core jumper wire bowing between its two ends. */
internal fun DrawScope.drawJumper(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?) {
    val from = pins[Pin.A] ?: return
    val to = pins[Pin.B] ?: return
    val color = wireColor(WireColor.of(part.texts[PartKey.COLOR]))
    val cable = arc(from, to, s)
    wire(cable, color, Cal.WIRE.toFloat() * s, s)
    leadEnd(from, cable.c1, s, color, cam != null && part.pins[Pin.A] != null)
    leadEnd(to, cable.c2, s, color, cam != null && part.pins[Pin.B] != null)
}

/** The battery snap and its red and black leads, each coloured after its pin. */
internal fun DrawScope.drawConnector(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    cam: Camera?,
) {
    val cap = pins[Pin.CAP] ?: return
    val w = Cal.CAP_W.toFloat() * s
    val h = Cal.CAP_H.toFloat() * s
    for ((pin, wire, y) in
        listOf(Triple(Pin.RED, WireColor.RED, -.2f), Triple(Pin.BLACK, WireColor.BLACK, .2f))) {
        val end = pins[pin] ?: continue
        val color = wireColor(wire)
        val cable = arc(cap + Offset(w * .3f, h * y), end, s)
        wire(cable, color, 1.45f * s, s)
        leadEnd(end, cable.c2, s, color, cam != null && part.pins[pin] != null)
    }
    drawSnap(cap, w, h, s)
}
