package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp

/**
 * Shared shading for everything on the bench. There is one light, above and to the upper left, so
 * every part on every field is lit the same way: highlights on the upper-left edges, shade on the
 * lower right, and shadows falling down and to the right. Sizes are in pixels; `s` is pixels per
 * millimetre.
 */
object Light {
    /** How far a shadow falls, per millimetre of height above the mat. */
    const val SHADOW_X = 0.32f
    const val SHADOW_Y = 0.55f
}

/** The colour darkened towards black by [amount] (0 = unchanged, 1 = black). */
fun Color.shade(amount: Float): Color =
    lerp(this, Color.Black, amount.coerceIn(0f, 1f)).copy(alpha = alpha)

/** The colour lightened towards white by [amount] (0 = unchanged, 1 = white). */
fun Color.tint(amount: Float): Color =
    lerp(this, Color.White, amount.coerceIn(0f, 1f)).copy(alpha = alpha)

/**
 * A soft shadow under a rounded box that stands [height] mm above the mat. Several widening, fading
 * layers stand in for a blur, which plain canvas drawing does not offer on every platform.
 */
fun DrawScope.softShadow(
    topLeft: Offset,
    size: Size,
    radius: Float,
    height: Float,
    s: Float,
    strength: Float = 1f,
) {
    val off = Offset(Light.SHADOW_X * height * s, Light.SHADOW_Y * height * s)
    val spread = 0.30f * height * s
    // Many faint layers, each a little larger, sum to a smooth falloff without visible steps.
    val layers = 12
    for (i in 0 until layers) {
        val t = i / (layers - 1f)
        val grow = spread * t - spread * 0.35f
        val alpha = strength * 0.045f * (1f - t * 0.6f)
        drawRoundRect(
            Color.Black.copy(alpha = alpha),
            topLeft + off - Offset(grow, grow),
            Size(size.width + 2 * grow, size.height + 2 * grow),
            CornerRadius((radius + grow).coerceAtLeast(0f)),
        )
    }
}

/** A soft shadow under a round or oval object, centred on [center]. */
fun DrawScope.softShadowOval(
    center: Offset,
    rx: Float,
    ry: Float,
    height: Float,
    s: Float,
    strength: Float = 1f,
) {
    val c = center + Offset(Light.SHADOW_X * height * s, Light.SHADOW_Y * height * s)
    val r = maxOf(rx, ry) + 0.6f * height * s
    drawOval(
        Brush.radialGradient(
            listOf(Color.Black.copy(alpha = 0.34f * strength), Color.Black.copy(alpha = 0f)),
            c,
            r,
        ),
        c - Offset(rx + 0.6f * height * s, ry + 0.6f * height * s),
        Size(2 * (rx + 0.6f * height * s), 2 * (ry + 0.6f * height * s)),
    )
}

/**
 * A round, insulated wire or tube along [path]: a darker rim, the coloured body, and a thin
 * highlight on the side facing the light, over a shadow on the mat below it.
 */
fun DrawScope.tube(path: Path, color: Color, width: Float, s: Float, lift: Float = 1.2f) {
    val round = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
    translate(Light.SHADOW_X * lift * s, Light.SHADOW_Y * lift * s) {
        drawPath(
            path,
            Color.Black.copy(alpha = 0.20f),
            style = Stroke(width * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    drawPath(path, color.shade(0.38f), style = round)
    drawPath(
        path,
        color,
        style = Stroke(width * 0.70f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    translate(-width * 0.13f, -width * 0.20f) {
        drawPath(
            path,
            color.tint(0.55f).copy(alpha = 0.55f),
            style = Stroke(width * 0.20f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** A straight round tube from [a] to [b]: a lead, a pin or a probe shaft. */
fun DrawScope.tube(a: Offset, b: Offset, color: Color, width: Float, s: Float, lift: Float = 0.6f) =
    tube(
        Path().apply {
            moveTo(a.x, a.y)
            lineTo(b.x, b.y)
        },
        color,
        width,
        s,
        lift,
    )

/** Brushed or tinned metal: a light-to-dark sweep along a part, for terminals, plates and pins. */
fun metalBrush(from: Offset, to: Offset, base: Color = Color(0xFFC9CDD3)): Brush =
    Brush.linearGradient(
        listOf(base.tint(0.55f), base, base.shade(0.18f), base.tint(0.25f), base.shade(0.30f)),
        from,
        to,
    )
