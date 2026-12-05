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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.ui.theme.Fonts

/**
 * Shared shading for everything on the bench. There is one light, above and to the upper left, so
 * every part on every field is lit the same way: highlights on the upper-left edges, shade on the
 * lower right, and shadows falling down and to the right. Sizes are in pixels; `pxPerMm` is pixels
 * per millimetre.
 */
object Light {
    /** How far a shadow falls, per millimetre of height above the mat. */
    const val SHADOW_X = 0.32f
    const val SHADOW_Y = 0.55f
}

/** Bare steel, the default metal. */
private val Steel = Color(0xFFC9CDD3)

/** Steel in shade: screw heads, unlit contacts, marks printed on metal. Every field uses it. */
val METAL_DARK = Color(0xFF8D949E)

/** Text below this size, in pixels, is too small to read and is not drawn. */
private const val SMALLEST_TEXT_PX = 5f

/**
 * Text printed on the bench or a part, centred on [center], [px] pixels tall in [family]. Too small
 * to read is skipped.
 */
fun DrawScope.benchText(
    ctx: RenderCtx,
    text: String,
    center: Offset,
    px: Float,
    color: Color,
    weight: FontWeight = FontWeight.Bold,
    family: FontFamily = Fonts.body,
) {
    if (px < SMALLEST_TEXT_PX || text.isEmpty()) return
    val layout =
        ctx.measurer.measure(
            text,
            TextStyle(
                color = color,
                fontSize = px.toSp(),
                fontWeight = weight,
                fontFamily = family,
            ),
        )
    drawText(
        layout,
        topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f),
    )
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
    pxPerMm: Float,
    strength: Float = 1f,
) {
    val off = Offset(Light.SHADOW_X * height * pxPerMm, Light.SHADOW_Y * height * pxPerMm)
    val spread = 0.30f * height * pxPerMm
    // Many faint layers, each a little larger, sum to a smooth falloff without visible steps.
    val layers = 12
    for (i in 0 until layers) {
        val fraction = i / (layers - 1f)
        val grow = spread * fraction - spread * 0.35f
        val alpha = strength * 0.045f * (1f - fraction * 0.6f)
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
    pxPerMm: Float,
    strength: Float = 1f,
) {
    val shadowCenter =
        center + Offset(Light.SHADOW_X * height * pxPerMm, Light.SHADOW_Y * height * pxPerMm)
    val blur = 0.6f * height * pxPerMm
    drawOval(
        Brush.radialGradient(
            listOf(Color.Black.copy(alpha = 0.34f * strength), Color.Black.copy(alpha = 0f)),
            shadowCenter,
            maxOf(rx, ry) + blur,
        ),
        shadowCenter - Offset(rx + blur, ry + blur),
        Size(2 * (rx + blur), 2 * (ry + blur)),
    )
}

/**
 * A round, insulated wire or tube along [path]: a darker rim, the coloured body, and a thin
 * highlight on the side facing the light, over a shadow on the mat below it.
 */
fun DrawScope.tube(path: Path, color: Color, width: Float, pxPerMm: Float, lift: Float = 1.2f) {
    translate(Light.SHADOW_X * lift * pxPerMm, Light.SHADOW_Y * lift * pxPerMm) {
        drawPath(path, Color.Black.copy(alpha = 0.20f), style = roundStroke(width * 1.15f))
    }
    drawPath(path, color.shade(0.38f), style = roundStroke(width))
    drawPath(path, color, style = roundStroke(width * 0.70f))
    translate(-width * 0.13f, -width * 0.20f) {
        drawPath(path, color.tint(0.55f).copy(alpha = 0.55f), style = roundStroke(width * 0.20f))
    }
}

private fun roundStroke(width: Float) =
    Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** A straight round tube from [from] to [to]: a lead, a pin or a probe shaft. */
fun DrawScope.tube(
    from: Offset,
    to: Offset,
    color: Color,
    width: Float,
    pxPerMm: Float,
    lift: Float = 0.6f,
) =
    tube(
        Path().apply {
            moveTo(from.x, from.y)
            lineTo(to.x, to.y)
        },
        color,
        width,
        pxPerMm,
        lift,
    )

/** Brushed or tinned metal: a light-to-dark sweep along a part, for terminals, plates and pins. */
fun metalBrush(from: Offset, to: Offset, base: Color = Steel): Brush =
    Brush.linearGradient(
        listOf(base.tint(0.55f), base, base.shade(0.18f), base.tint(0.25f), base.shade(0.30f)),
        from,
        to,
    )
