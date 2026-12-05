package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.PcPart
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint

/**
 * The case on its side: folded steel rim, painted interior, the front-panel strip, the cable
 * grommets and the PSU bay.
 */
internal fun DrawScope.drawCase(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        softShadow(at(-36.0, -6.0), span(141.0, 163.0), 5f * s, 14f, s)
        box(-36.0, -6.0 + 2.5, 105.0, 157.0 + 2.5, CASE_EDGE.shade(.45f), 5f)
        boxBrush(
            -36.0,
            -6.0,
            105.0,
            157.0,
            metalBrush(at(-36.0, -6.0), at(105.0, 157.0), CASE_EDGE),
            5f,
        )
        boxBrush(
            -2.0,
            -4.0,
            103.0,
            155.0,
            Brush.linearGradient(
                listOf(CASE.tint(.08f), CASE, CASE.shade(.12f)),
                at(-2.0, -4.0),
                at(103.0, 155.0),
            ),
            3f,
        )
        drawRoundRect(
            Color.Black.copy(alpha = .35f),
            at(-2.0, -4.0),
            span(105.0, 159.0),
            CornerRadius(3 * s),
            style = Stroke(.5f * s),
        )
        boxBrush(
            -34.0,
            48.0,
            -20.0,
            155.0,
            Brush.horizontalGradient(
                listOf(CASE.tint(.12f), CASE.tint(.04f), CASE.shade(.10f)),
                at(-34.0, 0.0).x,
                at(-20.0, 0.0).x,
            ),
            3f,
        )
        val frontPanel = Case.at(Case.CASE_FP)
        benchText(ctx, "FRONT", at(frontPanel.x, 80.0), 2.4f * s, SILK.copy(alpha = 0.5f))
        drawCircle(PLUG, 1.4f * s, at(frontPanel.x, frontPanel.y))
        // Rubber grommets where cables pass behind the motherboard tray.
        for (y in listOf(30.0, 70.0, 110.0)) {
            box(100.6, y - 5.0, 102.6, y + 5.0, Color(0xFF15171A), 1f)
            box(100.9, y - 4.4, 101.6, y + 4.4, Color.White.copy(alpha = .06f), .5f)
        }
        // The PSU bay: a dashed outline the size of the power supply, round its socket.
        val bay = Case.at(Case.PSU_BAY)
        val (psuW, psuH) = sizeOf(PcPart.PSU)
        drawRoundRect(
            Color.White.copy(alpha = .14f),
            at(bay.x - psuW / 2, bay.y - psuH / 2),
            span(psuW, psuH),
            CornerRadius(2 * s),
            style =
                Stroke(
                    0.45f * s,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * s, 1.5f * s)),
                ),
        )
        benchText(ctx, "PSU BAY", at(bay.x, bay.y + 6.0), 2.4f * s, SILK.copy(alpha = 0.35f))
    }
}
