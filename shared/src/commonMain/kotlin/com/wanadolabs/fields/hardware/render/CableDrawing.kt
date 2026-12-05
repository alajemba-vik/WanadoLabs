package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.core.json.get
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.bench.tube
import kotlin.math.max
import kotlin.math.min

/*
 * Power, data and front-panel cables: their look per kind, their route and their plugs.
 */

internal fun cableStyle(kind: String?): Triple<Color, Float, Pair<Float, Float>> =
    when (kind) {
        "atx24" -> Triple(Color(0xFF1B1D1F), 3.2f, 5f to 9f)
        "eps8",
        "pcie8" -> Triple(Color(0xFF1B1D1F), 2.2f, 4f to 4.5f)
        "gpu16" -> Triple(Color(0xFF1B1D1F), 2.7f, 4.3f to 6.4f)
        "fan" -> Triple(Color(0xFF2B2B2E), 0.8f, 2.4f to 1.8f)
        "hdmi" -> Triple(Color(0xFF151618), 1.7f, 3f to 2.4f)
        "fp" -> Triple(Color(0xFF6C7A75), 1.0f, 2.4f to 2f)
        else -> Triple(Color(0xFF1B1D1F), 1.5f, 3f to 3f)
    }

internal fun DrawScope.drawCable(part: Part, pins: Map<String, Offset>, s: Float) {
    val a = pins["a"] ?: return
    val b = pins["b"] ?: return
    val (color, width, plug) = cableStyle(part.str["kind"])
    val d = b - a
    val len = max(1f, d.getDistance())
    val sag = min(len * 0.18f, 14f * s)
    val seated = part.pins["a"] != null && part.pins["b"] != null
    val path =
        if (part.str["kind"] == "atx24" && seated) {
            // As in a tidy real build, the 24-pin runs straight up the right-hand edge of the
            // board to its
            // header, not diagonally across the parts.
            val top = if (a.y < b.y) a else b
            val bottom = if (a.y < b.y) b else a
            val edge = top.x + 5.5f * s
            Path().apply {
                moveTo(top.x, top.y)
                cubicTo(top.x + 3f * s, top.y, edge, top.y + 2f * s, edge, top.y + 7f * s)
                lineTo(edge, bottom.y - 16f * s)
                cubicTo(
                    edge,
                    bottom.y - 6f * s,
                    bottom.x + 10f * s,
                    bottom.y - 6f * s,
                    bottom.x,
                    bottom.y,
                )
            }
        } else if (part.str["kind"] == "eps8" && seated) {
            // The CPU power cable comes round the left-hand edge of the board (behind the tray
            // in a real
            // case) rather than across the socket and heatsinks.
            val top = if (a.y < b.y) a else b
            val bottom = if (a.y < b.y) b else a
            val edge = top.x - 13f * s
            Path().apply {
                moveTo(top.x, top.y)
                cubicTo(
                    top.x - 2f * s,
                    top.y - 5f * s,
                    edge,
                    top.y - 4f * s,
                    edge,
                    top.y + 4f * s,
                )
                lineTo(edge, bottom.y - 14f * s)
                cubicTo(
                    edge,
                    bottom.y - 4f * s,
                    bottom.x - 12f * s,
                    bottom.y - 6f * s,
                    bottom.x,
                    bottom.y,
                )
            }
        } else
            Path().apply {
                moveTo(a.x, a.y)
                cubicTo(
                    a.x + d.x * 0.25f,
                    a.y + d.y * 0.25f + sag,
                    a.x + d.x * 0.75f,
                    a.y + d.y * 0.75f + sag,
                    b.x,
                    b.y,
                )
            }
    tube(path, color, width * s, s, lift = 2.2f)
    // Braided sleeving on the thick power cables: a faint cross-weave.
    if (width >= 2.2f)
        drawPath(
            path,
            Color.White.copy(alpha = .06f),
            style =
                Stroke(
                    width * s * .6f,
                    cap = StrokeCap.Butt,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(.5f * s, .7f * s)),
                ),
        )
    for (end in listOf(a, b)) {
        val w = plug.first * s
        val h = plug.second * s
        block(end, w, h, PLUG, 0.6f * s, s, depth = .5f, height = 1.5f)
        rect(end, w - 0.8f * s, h - 0.8f * s, Color(0xFF2E3237), 0.4f * s)
        // The latch clip that snaps over the socket.
        drawRoundRect(
            Color(0xFF3E4348),
            Offset(end.x - w * .18f, end.y - h / 2 - .5f * s),
            Size(w * .36f, .9f * s),
            CornerRadius(.3f * s),
        )
        if (part.str["kind"] == "gpu16") rect(end, 1.1f * s, 2.5f * s, PLUG, 0.3f * s)
    }
}
