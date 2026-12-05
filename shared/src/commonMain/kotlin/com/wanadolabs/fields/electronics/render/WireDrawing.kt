package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.str
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.ui.bench.Camera

/*
 * Jumper wires and the battery connector’s leads.
 */

internal fun DrawScope.drawJumper(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?) {
    val a = pins["a"] ?: return
    val b = pins["b"] ?: return
    val color = WIRES[part.str["color"]] ?: WIRES.getValue("yellow")
    val cable = arc(a, b, s)
    wire(cable, color, Cal.WIRE.toFloat() * s, s)
    leadEnd(a, cable.c1, s, color, cam != null && part.pins["a"] != null)
    leadEnd(b, cable.c2, s, color, cam != null && part.pins["b"] != null)
}

internal fun DrawScope.drawConnector(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    cam: Camera?,
) {
    val cap = pins["cap"] ?: return
    val w = Cal.CAP_W.toFloat() * s
    val h = Cal.CAP_H.toFloat() * s
    for ((pin, y) in listOf("red" to -.2f, "black" to .2f)) {
        val end = pins[pin] ?: continue
        val color = WIRES.getValue(pin)
        val cable = arc(cap + Offset(w * .3f, h * y), end, s)
        wire(cable, color, 1.45f * s, s)
        leadEnd(end, cable.c2, s, color, cam != null && part.pins[pin] != null)
    }
    drawSnap(cap, w, h, s)
}
