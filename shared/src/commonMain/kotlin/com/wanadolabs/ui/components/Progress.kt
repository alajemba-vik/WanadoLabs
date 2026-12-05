package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Inlaid track with a brass marker, styled after the lab's physical bench controls. */
@Composable
fun WorkshopProgress(fraction: Float, modifier: Modifier = Modifier) {
    val value = fraction.coerceIn(0f, 1f)
    val progress = animateFloatAsState(value, Motion.tween(260))
    Canvas(modifier.height(18.dp).progressSemantics(value)) {
        val y = size.height / 2f
        val track = 6.dp.toPx()
        // The marker is the brand's amber diamond, the spark at the centre of the app icon. The
        // track is inset
        // by half its width so it sits fully inside the bar at 0% and at 100%.
        val half = 8.dp.toPx().coerceAtMost(size.width / 2f)
        val start = half
        val end = (size.width - half).coerceAtLeast(start)
        val x = start + (end - start) * progress.value
        val corner = androidx.compose.ui.geometry.CornerRadius(track / 2f, track / 2f)
        // A translucent plum track: Ink.line vanished on the lavender cards. It reads as "still to
        // do" on every light surface.
        drawRoundRect(
            Ink.brand.copy(alpha = .32f),
            Offset(start - track / 2f, y - track / 2f),
            androidx.compose.ui.geometry.Size(end - start + track, track),
            corner,
        )
        if (x > start)
            drawRoundRect(
                Ink.brand,
                Offset(start - track / 2f, y - track / 2f),
                androidx.compose.ui.geometry.Size(x - start + track, track),
                corner,
            )
        fun diamond(r: Float) =
            Path().apply {
                moveTo(x, y - r)
                lineTo(x + r, y)
                lineTo(x, y + r)
                lineTo(x - r, y)
                close()
            }
        // A pale halo separates it from the track; it is a marker, not a draggable slider thumb.
        drawPath(diamond(half), Ink.surface)
        drawPath(diamond(half - 1.5.dp.toPx()), Ink.brandDark)
        drawPath(diamond(half - 3.dp.toPx()), Ink.apricot)
        // A glint on the upper-left facet, as on a lit bead.
        val g = half * .38f
        drawLine(
            Color.White.copy(alpha = .75f),
            Offset(x - g, y - g * .35f),
            Offset(x - g * .35f, y - g),
            1.4.dp.toPx(),
            StrokeCap.Round,
        )
    }
}

@Composable
fun StarRow(stars: Int, size: Dp = 20.dp, modifier: Modifier = Modifier, reveal: Boolean = false) {
    val earned = stars.coerceIn(0, 3)
    val animate = reveal && !Motion.reduced
    val entrance =
        if (animate) {
            remember(earned) { Animatable(0f) }
                .also { motion -> LaunchedEffect(motion) { motion.animateTo(1f, tween(530)) } }
        } else null
    Canvas(
        modifier.size(width = size * 3.1f, height = size * 1.22f).semantics {
            contentDescription = "$earned of 3 stars"
        }
    ) {
        val unit = this.size.width / 3.1f
        repeat(3) { index ->
            val middle = index == 1
            val x = unit * (.56f + index)
            val y = unit * if (middle) .50f else .75f
            val amount =
                if (index < earned)
                    (((entrance?.value ?: 1f) - index * .18f) / .58f).coerceIn(0f, 1f)
                else 1f
            val radius = unit * (if (middle) .46f else .38f) * (.68f + .32f * amount)
            val star =
                Path().apply {
                    repeat(10) { point ->
                        val angle = -PI / 2 + point * PI / 5 + (index - 1) * .15
                        val r = if (point % 2 == 0) radius else radius * .49f
                        val px = x + cos(angle).toFloat() * r
                        val py = y + sin(angle).toFloat() * r
                        if (point == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
            drawPath(star, if (index < earned) Ink.glow.copy(alpha = amount) else Ink.canvasWarm)
            drawPath(
                star,
                if (index < earned) Ink.glowDark.copy(alpha = amount) else Ink.line,
                style = Stroke(1.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round),
            )
        }
    }
}
