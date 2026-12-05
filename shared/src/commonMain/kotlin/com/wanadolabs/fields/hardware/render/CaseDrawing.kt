package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.core.json.get
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint

/**
 * Draws on the bench in millimetres: [p] turns a position into pixels, [sz] a size, and [box] and
 * [boxBrush] fill a rounded rectangle given its corners. [s] is pixels per millimetre.
 */
internal class Mm(private val scope: DrawScope, private val cam: Camera) {
    val s: Float
        get() = cam.scale

    fun p(x: Double, y: Double): Offset = cam.toPx(x, y)

    fun sz(w: Double, h: Double) = Size((w * s).toFloat(), (h * s).toFloat())

    fun box(x0: Double, y0: Double, x1: Double, y1: Double, color: Color, r: Float = 0f) =
        scope.drawRoundRect(color, p(x0, y0), sz(x1 - x0, y1 - y0), CornerRadius(r * s))

    fun boxBrush(x0: Double, y0: Double, x1: Double, y1: Double, brush: Brush, r: Float = 0f) =
        scope.drawRoundRect(brush, p(x0, y0), sz(x1 - x0, y1 - y0), CornerRadius(r * s))
}

/**
 * The case on its side: folded steel rim, painted interior, the front-panel strip, the cable
 * grommets and the PSU bay.
 */
internal fun DrawScope.drawCase(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        // The case on its side: folded steel rim, painted interior, the front-panel strip and the
        // PSU bay.
        softShadow(p(-36.0, -6.0), sz(141.0, 163.0), 5f * s, 14f, s)
        box(-36.0, -6.0 + 2.5, 105.0, 157.0 + 2.5, CASE_EDGE.shade(.45f), 5f)
        boxBrush(
            -36.0,
            -6.0,
            105.0,
            157.0,
            metalBrush(p(-36.0, -6.0), p(105.0, 157.0), CASE_EDGE),
            5f,
        )
        boxBrush(
            -2.0,
            -4.0,
            103.0,
            155.0,
            Brush.linearGradient(
                listOf(CASE.tint(.08f), CASE, CASE.shade(.12f)),
                p(-2.0, -4.0),
                p(103.0, 155.0),
            ),
            3f,
        )
        drawRoundRect(
            Color.Black.copy(alpha = .35f),
            p(-2.0, -4.0),
            sz(105.0, 159.0),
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
                p(-34.0, 0.0).x,
                p(-20.0, 0.0).x,
            ),
            3f,
        )
        text(ctx, "FRONT", p(-27.0, 80.0), 2.4f * s, SILK.copy(alpha = 0.5f))
        drawCircle(PLUG, 1.4f * s, p(-27.0, 120.0))
        // Rubber grommets where cables pass behind the motherboard tray.
        for (y in listOf(30.0, 70.0, 110.0)) {
            box(100.6, y - 5.0, 102.6, y + 5.0, Color(0xFF15171A), 1f)
            box(100.9, y - 4.4, 101.6, y + 4.4, Color.White.copy(alpha = .06f), .5f)
        }
        drawRoundRect(
            Color.White.copy(alpha = .14f),
            p(18.0, 128.0),
            sz(64.0, 24.0),
            CornerRadius(2 * s),
            style =
                Stroke(
                    0.45f * s,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * s, 1.5f * s)),
                ),
        )
        text(ctx, "PSU BAY", p(50.0, 146.0), 2.4f * s, SILK.copy(alpha = 0.35f))
    }
}
