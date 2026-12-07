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
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.hardware.CableKind
import com.wanadolabs.fields.hardware.PcKey
import com.wanadolabs.fields.hardware.PcPin
import com.wanadolabs.ui.bench.distanceToSegment
import com.wanadolabs.ui.bench.tube
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/*
 * Power, data and front-panel cables: their look per kind, their route and their plugs.
 */

/** How a cable kind looks: its jacket colour, its thickness and its plug's size, in mm. */
private class CableLook(
    val color: Color,
    val width: Float,
    val plugW: Float,
    val plugH: Float,
)

private val POWER_JACKET = Color(0xFF1B1D1F)

private fun cableLook(kind: String?): CableLook =
    when (kind) {
        CableKind.ATX24 -> CableLook(POWER_JACKET, 3.2f, 5f, 9f)
        CableKind.EPS8,
        CableKind.PCIE8 -> CableLook(POWER_JACKET, 2.2f, 4f, 4.5f)
        CableKind.GPU16 -> CableLook(POWER_JACKET, 2.7f, 4.3f, 6.4f)
        CableKind.FAN -> CableLook(Color(0xFF2B2B2E), 0.8f, 2.4f, 1.8f)
        CableKind.HDMI -> CableLook(Color(0xFF151618), 1.7f, 3f, 2.4f)
        CableKind.FRONT_PANEL -> CableLook(Color(0xFF6C7A75), 1.0f, 2.4f, 2f)
        else -> CableLook(POWER_JACKET, 1.5f, 3f, 3f)
    }

/** A cable lying between its two ends, with a plug on each. */
internal fun DrawScope.drawCable(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
) {
    val endA = pins[PcPin.END_A] ?: return
    val endB = pins[PcPin.END_B] ?: return
    val kind = part.texts[PcKey.KIND]
    val look = cableLook(kind)
    val seated = part.pins[PcPin.END_A] != null && part.pins[PcPin.END_B] != null
    val top = if (endA.y < endB.y) endA else endB
    val bottom = if (endA.y < endB.y) endB else endA
    val path =
        when {
            // As in a tidy real build, the 24-pin runs straight up the right-hand edge of the
            // board to its header, not diagonally across the parts.
            kind == CableKind.ATX24 && seated -> rightEdgeRoute(top, bottom, s)
            // The CPU power cable comes round the left-hand edge of the board (behind the tray in
            // a real case) rather than across the socket and heatsinks.
            kind == CableKind.EPS8 && seated -> leftEdgeRoute(top, bottom, s)
            // The display cable drops from under the monitor onto the desk and runs across it into
            // a port in the case's rear wall, meeting it straight on from outside.
            kind == CableKind.HDMI && seated -> deskRoute(endA, endB, s)
            else -> sagRoute(endA, endB, s)
        }
    tube(path, look.color, look.width * s, s, lift = 2.2f)
    // Braided sleeving on the thick power cables: a faint cross-weave.
    if (look.width >= 2.2f)
        drawPath(
            path,
            Color.White.copy(alpha = .06f),
            style =
                Stroke(
                    look.width * s * .6f,
                    cap = StrokeCap.Butt,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(.5f * s, .7f * s)),
                ),
        )
    for (end in listOf(endA, endB)) drawPlug(end, look.plugW * s, look.plugH * s, s, kind)
}

private fun rightEdgeRoute(
    top: Offset,
    bottom: Offset,
    s: Float,
): Path {
    val edge = top.x + 5.5f * s
    return Path().apply {
        moveTo(top.x, top.y)
        cubicTo(top.x + 3f * s, top.y, edge, top.y + 2f * s, edge, top.y + 7f * s)
        lineTo(edge, bottom.y - 16f * s)
        cubicTo(edge, bottom.y - 6f * s, bottom.x + 10f * s, bottom.y - 6f * s, bottom.x, bottom.y)
    }
}

private fun leftEdgeRoute(
    top: Offset,
    bottom: Offset,
    s: Float,
): Path {
    val edge = top.x - 13f * s
    return Path().apply {
        moveTo(top.x, top.y)
        cubicTo(top.x - 2f * s, top.y - 5f * s, edge, top.y - 4f * s, edge, top.y + 4f * s)
        lineTo(edge, bottom.y - 14f * s)
        cubicTo(edge, bottom.y - 4f * s, bottom.x - 12f * s, bottom.y - 6f * s, bottom.x, bottom.y)
    }
}

private fun deskRoute(
    from: Offset,
    to: Offset,
    s: Float,
): Path =
    Path().apply {
        moveTo(from.x, from.y)
        cubicTo(from.x + 16f * s, from.y + 12f * s, to.x - 24f * s, to.y, to.x, to.y)
    }

/** A loose cable hangs in a shallow curve between its ends. */
private fun sagRoute(
    from: Offset,
    to: Offset,
    s: Float,
): Path {
    val span = to - from
    val sag = min(max(1f, span.getDistance()) * 0.18f, 14f * s)
    return Path().apply {
        moveTo(from.x, from.y)
        cubicTo(
            from.x + span.x * 0.25f,
            from.y + span.y * 0.25f + sag,
            from.x + span.x * 0.75f,
            from.y + span.y * 0.75f + sag,
            to.x,
            to.y,
        )
    }
}

/**
 * Whether [at] is on [part]'s plugs, or on the cable itself while it hangs loose. A seated cable is
 * held by a plug, so its run across the board never takes a touch meant for the parts under it.
 */
internal fun cableTouched(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    at: Offset,
    slop: Float,
): Boolean {
    val endA = pins[PcPin.END_A] ?: return false
    val endB = pins[PcPin.END_B] ?: return false
    val look = cableLook(part.texts[PcKey.KIND])
    val halfW = look.plugW * s / 2 + slop
    val halfH = look.plugH * s / 2 + slop
    for (end in listOf(endA, endB)) if (abs(at.x - end.x) <= halfW && abs(at.y - end.y) <= halfH)
        return true
    if (part.pins[PcPin.END_A] != null && part.pins[PcPin.END_B] != null) return false
    val span = endB - endA
    val sag = min(max(1f, span.getDistance()) * 0.18f, 14f * s)
    var last = endA
    for (i in 1..SAG_PIECES) {
        val t = i.toFloat() / SAG_PIECES
        val next = endA + span * t + Offset(0f, sag * SAG_SHAPE * t * (1 - t))
        if (distanceToSegment(at, last, next) <= look.width * s / 2 + slop) return true
        last = next
    }
    return false
}

/** A loose cable is checked as this many straight pieces, bowed like [sagRoute]'s curve. */
private const val SAG_PIECES = 10
/** The bow of [sagRoute]'s curve as a parabola: its control points give 3/4 of the sag at t=1/2. */
private const val SAG_SHAPE = 3f

/** A plug: a raised block with its contacts and the latch clip that snaps over the socket. */
private fun DrawScope.drawPlug(
    end: Offset,
    w: Float,
    h: Float,
    s: Float,
    kind: String?,
) {
    block(end, w, h, PLUG, 0.6f * s, s, depth = .5f, height = 1.5f)
    rect(end, w - 0.8f * s, h - 0.8f * s, Color(0xFF2E3237), 0.4f * s)
    drawRoundRect(
        Color(0xFF3E4348),
        Offset(end.x - w * .18f, end.y - h / 2 - .5f * s),
        Size(w * .36f, .9f * s),
        CornerRadius(.3f * s),
    )
    if (kind == CableKind.GPU16) rect(end, 1.1f * s, 2.5f * s, PLUG, 0.3f * s)
}
