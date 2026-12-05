package com.wanadolabs.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Icons drawn with strokes rather than Unicode glyphs, so they render crisp and identical on every
 * platform.
 */
enum class Glyph {
    Back,
    Close,
    Restart,
    Play,
    Pause,
    More,
    Profile,
    Settings,
    ChevronDown,
    ChevronRight,
    Home,
    Pencil,
    Rotate,
    Grip,
    ZoomOut,
    ZoomIn,
    // Stats and settings
    Wrench,
    Bolt,
    Star,
    Flame,
    Sparkle,
    Tag,
    Vibrate,
    Motion,
    Check,
    SignOut,
    // Camera
    Frame,
    Expand,
}

/**
 * A [Glyph] on its own, for rows and accordions. [rotation] turns it, e.g. 180 for an open
 * accordion.
 */
@Composable
fun GlyphIcon(
    glyph: Glyph,
    size: Dp = 20.dp,
    color: Color = Ink.brand,
    modifier: Modifier = Modifier,
    rotation: Float = 0f,
) {
    // Offscreen, so a glyph's holes (the gear's hub, the flame's core) clear to the background.
    Canvas(
        modifier.size(size).graphicsLayer {
            rotationZ = rotation
            compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
        drawGlyph(glyph, color, hole = null)
    }
}

/**
 * Draws [glyph] in [color]. Its holes are painted [hole] when the background is known (a filled
 * button), or cleared to transparent when [hole] is null (the layer must then be offscreen).
 */
internal fun DrawScope.drawGlyph(glyph: Glyph, color: Color, hole: Color?) {
    fun punch(radius: Float, center: Offset) =
        if (hole != null) drawCircle(hole, radius, center)
        else drawCircle(Color.Black, radius, center, blendMode = BlendMode.Clear)
    val s = this.size.minDimension
    // The tiny utility icons are optically lighter than navigation symbols. At the old shared
    // weight,
    // Restart and Zoom out looked stamped into their circular buttons instead of quietly available.
    val stroke =
        Stroke(
            width =
                s *
                    if (glyph == Glyph.Restart || glyph == Glyph.ZoomOut || glyph == Glyph.ZoomIn)
                        .105f
                    else .13f,
            cap = StrokeCap.Round,
        )
    when (glyph) {
        Glyph.Grip -> {
            for (row in 0..1) for (column in 0..2) {
                drawCircle(
                    color,
                    s * .075f,
                    Offset(s * (.24f + column * .26f), s * (.34f + row * .32f)),
                )
            }
        }
        Glyph.ChevronDown ->
            drawPath(
                Path().apply {
                    moveTo(s * 0.18f, s * 0.36f)
                    lineTo(s * 0.5f, s * 0.68f)
                    lineTo(s * 0.82f, s * 0.36f)
                },
                color,
                style = stroke,
            )
        Glyph.ChevronRight ->
            drawPath(
                Path().apply {
                    moveTo(s * 0.36f, s * 0.18f)
                    lineTo(s * 0.68f, s * 0.5f)
                    lineTo(s * 0.36f, s * 0.82f)
                },
                color,
                style = stroke,
            )
        Glyph.Home -> {
            // A house: roof and walls in one outline, with a door.
            drawPath(
                Path().apply {
                    moveTo(s * 0.12f, s * 0.48f)
                    lineTo(s * 0.5f, s * 0.14f)
                    lineTo(s * 0.88f, s * 0.48f)
                },
                color,
                style = stroke,
            )
            drawPath(
                Path().apply {
                    moveTo(s * 0.24f, s * 0.42f)
                    lineTo(s * 0.24f, s * 0.86f)
                    lineTo(s * 0.76f, s * 0.86f)
                    lineTo(s * 0.76f, s * 0.42f)
                },
                color,
                style = stroke,
            )
            drawLine(
                color,
                Offset(s * 0.5f, s * 0.86f),
                Offset(s * 0.5f, s * 0.64f),
                stroke.width,
                cap = StrokeCap.Round,
            )
        }
        Glyph.Rotate -> {
            // A phone on its side with an arrow curling round it: "turn your phone".
            drawRoundRect(
                color,
                Offset(s * 0.14f, s * 0.36f),
                androidx.compose.ui.geometry.Size(s * 0.6f, s * 0.38f),
                androidx.compose.ui.geometry.CornerRadius(s * 0.07f),
                style = Stroke(s * 0.1f),
            )
            drawArc(
                color,
                200f,
                120f,
                false,
                Offset(s * 0.28f, s * 0.06f),
                androidx.compose.ui.geometry.Size(s * 0.62f, s * 0.5f),
                style = Stroke(s * 0.1f, cap = StrokeCap.Round),
            )
            drawPath(
                Path().apply {
                    moveTo(s * 0.78f, s * 0.08f)
                    lineTo(s * 0.9f, s * 0.24f)
                    lineTo(s * 0.7f, s * 0.26f)
                    close()
                },
                color,
            )
        }
        Glyph.ZoomOut -> {
            // A magnifying glass with a minus: "see the whole bench again".
            drawCircle(color, s * 0.3f, Offset(s * 0.42f, s * 0.42f), style = stroke)
            drawLine(
                color,
                Offset(s * 0.64f, s * 0.64f),
                Offset(s * 0.88f, s * 0.88f),
                stroke.width,
                cap = StrokeCap.Round,
            )
            drawLine(
                color,
                Offset(s * 0.29f, s * 0.42f),
                Offset(s * 0.55f, s * 0.42f),
                stroke.width,
                cap = StrokeCap.Round,
            )
        }
        Glyph.ZoomIn -> {
            // A magnifying glass with a plus: focus the camera on the current work, not navigate
            // away.
            drawCircle(color, s * 0.3f, Offset(s * 0.42f, s * 0.42f), style = stroke)
            drawLine(
                color,
                Offset(s * 0.64f, s * 0.64f),
                Offset(s * 0.88f, s * 0.88f),
                stroke.width,
                cap = StrokeCap.Round,
            )
            drawLine(
                color,
                Offset(s * 0.31f, s * 0.42f),
                Offset(s * 0.53f, s * 0.42f),
                stroke.width,
                cap = StrokeCap.Round,
            )
            drawLine(
                color,
                Offset(s * 0.42f, s * 0.31f),
                Offset(s * 0.42f, s * 0.53f),
                stroke.width,
                cap = StrokeCap.Round,
            )
        }
        Glyph.Pencil -> {
            drawLine(
                color,
                Offset(s * 0.2f, s * 0.8f),
                Offset(s * 0.72f, s * 0.28f),
                s * 0.2f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color,
                Offset(s * 0.16f, s * 0.84f),
                Offset(s * 0.26f, s * 0.74f),
                s * 0.1f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color,
                Offset(s * 0.76f, s * 0.24f),
                Offset(s * 0.84f, s * 0.16f),
                s * 0.2f,
                cap = StrokeCap.Round,
            )
        }
        Glyph.Back ->
            drawPath(
                Path().apply {
                    moveTo(s * 0.64f, s * 0.08f)
                    lineTo(s * 0.22f, s * 0.5f)
                    lineTo(s * 0.64f, s * 0.92f)
                },
                color,
                style = stroke,
            )
        Glyph.Close -> {
            drawLine(
                color,
                Offset(s * 0.16f, s * 0.16f),
                Offset(s * 0.84f, s * 0.84f),
                stroke.width,
                cap = StrokeCap.Round,
            )
            drawLine(
                color,
                Offset(s * 0.84f, s * 0.16f),
                Offset(s * 0.16f, s * 0.84f),
                stroke.width,
                cap = StrokeCap.Round,
            )
        }
        Glyph.Restart -> {
            val r = s * 0.34f
            val c = Offset(s / 2, s / 2)
            val startDeg = -50f
            drawArc(
                color,
                startAngle = startDeg,
                sweepAngle = 280f,
                useCenter = false,
                topLeft = Offset(c.x - r, c.y - r),
                size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                style = stroke,
            )
            val rad = startDeg * (PI.toFloat() / 180f)
            val tip = Offset(c.x + r * cos(rad), c.y + r * sin(rad))
            drawPath(
                Path().apply {
                    moveTo(tip.x - s * 0.02f, tip.y - s * 0.16f)
                    lineTo(tip.x + s * 0.18f, tip.y)
                    lineTo(tip.x - s * 0.1f, tip.y + s * 0.14f)
                    close()
                },
                color,
            )
        }
        Glyph.Play ->
            drawPath(
                Path().apply {
                    moveTo(s * .32f, s * .18f)
                    lineTo(s * .79f, s * .5f)
                    lineTo(s * .32f, s * .82f)
                    close()
                },
                color,
            )
        Glyph.Pause -> {
            drawLine(
                color,
                Offset(s * .34f, s * .22f),
                Offset(s * .34f, s * .78f),
                s * .16f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color,
                Offset(s * .66f, s * .22f),
                Offset(s * .66f, s * .78f),
                s * .16f,
                cap = StrokeCap.Round,
            )
        }
        Glyph.More -> {
            repeat(3) { i ->
                drawCircle(color, s * 0.1f, Offset(s * (0.25f + i * 0.25f), s * 0.5f))
            }
        }
        Glyph.Profile -> {
            // Head and shoulders, the familiar "account" mark.
            drawCircle(color, s * 0.2f, Offset(s * 0.5f, s * 0.3f))
            drawArc(
                color,
                180f,
                180f,
                useCenter = true,
                topLeft = Offset(s * 0.12f, s * 0.6f),
                size = androidx.compose.ui.geometry.Size(s * 0.76f, s * 0.7f),
            )
        }
        Glyph.Wrench -> {
            // A hammer: "builds". A diagonal handle with a square-ended head across its top.
            drawLine(
                color,
                Offset(s * 0.22f, s * 0.86f),
                Offset(s * 0.6f, s * 0.42f),
                s * 0.13f,
                cap = StrokeCap.Round,
            )
            val c = Offset(s * 0.62f, s * 0.34f)
            val n = Offset(0.75f, 0.66f)
            drawLine(
                color,
                c - n * (s * 0.30f),
                c + n * (s * 0.20f),
                s * 0.22f,
                cap = StrokeCap.Square,
            )
        }
        Glyph.Bolt ->
            drawPath(
                Path().apply {
                    // A lightning bolt: energy earned, "XP".
                    moveTo(s * 0.58f, s * 0.08f)
                    lineTo(s * 0.22f, s * 0.56f)
                    lineTo(s * 0.48f, s * 0.56f)
                    lineTo(s * 0.40f, s * 0.92f)
                    lineTo(s * 0.78f, s * 0.42f)
                    lineTo(s * 0.52f, s * 0.42f)
                    close()
                },
                color,
            )
        Glyph.Star ->
            drawPath(
                Path().apply {
                    val c = Offset(s / 2, s * 0.54f)
                    for (i in 0 until 10) {
                        val r = if (i % 2 == 0) s * 0.46f else s * 0.19f
                        val a = (-PI / 2 + i * PI / 5).toFloat()
                        val p = Offset(c.x + r * cos(a), c.y + r * sin(a))
                        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                    }
                    close()
                },
                color,
            )
        Glyph.Flame -> {
            // A flame: days in a row.
            drawPath(
                Path().apply {
                    moveTo(s * 0.5f, s * 0.92f)
                    cubicTo(s * 0.18f, s * 0.92f, s * 0.12f, s * 0.6f, s * 0.3f, s * 0.42f)
                    cubicTo(s * 0.34f, s * 0.56f, s * 0.42f, s * 0.58f, s * 0.44f, s * 0.56f)
                    cubicTo(s * 0.38f, s * 0.36f, s * 0.48f, s * 0.18f, s * 0.6f, s * 0.08f)
                    cubicTo(s * 0.62f, s * 0.3f, s * 0.88f, s * 0.44f, s * 0.86f, s * 0.66f)
                    cubicTo(s * 0.86f, s * 0.82f, s * 0.7f, s * 0.92f, s * 0.5f, s * 0.92f)
                    close()
                },
                color,
            )
            punch(s * 0.1f, Offset(s * 0.52f, s * 0.74f))
        }
        Glyph.Sparkle ->
            drawPath(
                Path().apply {
                    // A four-pointed sparkle: something new.
                    val c = Offset(s / 2, s / 2)
                    moveTo(c.x, s * 0.06f)
                    quadraticTo(c.x + s * 0.07f, c.y - s * 0.07f, s * 0.94f, c.y)
                    quadraticTo(c.x + s * 0.07f, c.y + s * 0.07f, c.x, s * 0.94f)
                    quadraticTo(c.x - s * 0.07f, c.y + s * 0.07f, s * 0.06f, c.y)
                    quadraticTo(c.x - s * 0.07f, c.y - s * 0.07f, c.x, s * 0.06f)
                    close()
                },
                color,
            )
        Glyph.Tag -> {
            // A name tag.
            drawPath(
                Path().apply {
                    moveTo(s * 0.12f, s * 0.14f)
                    lineTo(s * 0.5f, s * 0.14f)
                    lineTo(s * 0.88f, s * 0.52f)
                    lineTo(s * 0.52f, s * 0.88f)
                    lineTo(s * 0.14f, s * 0.5f)
                    close()
                },
                color,
                style =
                    Stroke(
                        stroke.width,
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round,
                    ),
            )
            drawCircle(color, s * 0.07f, Offset(s * 0.32f, s * 0.32f))
        }
        Glyph.Vibrate -> {
            // A phone with motion lines on each side.
            drawRoundRect(
                color,
                Offset(s * 0.34f, s * 0.14f),
                androidx.compose.ui.geometry.Size(s * 0.32f, s * 0.72f),
                androidx.compose.ui.geometry.CornerRadius(s * 0.07f),
                style = Stroke(s * 0.1f),
            )
            for (x in listOf(0.14f, 0.86f)) drawLine(
                color,
                Offset(s * x, s * 0.34f),
                Offset(s * x, s * 0.66f),
                s * 0.1f,
                cap = StrokeCap.Round,
            )
        }
        Glyph.Motion -> {
            // A ball with speed lines behind it: animation.
            drawCircle(color, s * 0.16f, Offset(s * 0.7f, s * 0.5f))
            for ((y, x0) in listOf(0.3f to 0.18f, 0.5f to 0.08f, 0.7f to 0.18f)) drawLine(
                color,
                Offset(s * x0, s * y),
                Offset(s * 0.44f, s * y),
                s * 0.1f,
                cap = StrokeCap.Round,
            )
        }
        Glyph.Check ->
            drawPath(
                Path().apply {
                    moveTo(s * 0.16f, s * 0.52f)
                    lineTo(s * 0.4f, s * 0.76f)
                    lineTo(s * 0.86f, s * 0.26f)
                },
                color,
                style =
                    Stroke(
                        stroke.width,
                        cap = StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round,
                    ),
            )
        Glyph.SignOut -> {
            // A door frame with an arrow leaving it.
            drawPath(
                Path().apply {
                    moveTo(s * 0.46f, s * 0.14f)
                    lineTo(s * 0.16f, s * 0.14f)
                    lineTo(s * 0.16f, s * 0.86f)
                    lineTo(s * 0.46f, s * 0.86f)
                },
                color,
                style = stroke,
            )
            drawLine(
                color,
                Offset(s * 0.38f, s * 0.5f),
                Offset(s * 0.86f, s * 0.5f),
                stroke.width,
                cap = StrokeCap.Round,
            )
            drawPath(
                Path().apply {
                    moveTo(s * 0.68f, s * 0.32f)
                    lineTo(s * 0.86f, s * 0.5f)
                    lineTo(s * 0.68f, s * 0.68f)
                },
                color,
                style = stroke,
            )
        }
        Glyph.Frame -> {
            // Four corner marks around a dot: frame the current step.
            for ((cx, cy) in listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f)) {
                val x = if (cx == 0f) s * 0.14f else s * 0.86f
                val y = if (cy == 0f) s * 0.14f else s * 0.86f
                val dx = if (cx == 0f) 1f else -1f
                val dy = if (cy == 0f) 1f else -1f
                drawPath(
                    Path().apply {
                        moveTo(x, y + dy * s * 0.24f)
                        lineTo(x, y)
                        lineTo(x + dx * s * 0.24f, y)
                    },
                    color,
                    style = stroke,
                )
            }
            drawCircle(color, s * 0.1f, Offset(s / 2, s / 2))
        }
        Glyph.Expand -> {
            // Two arrows pointing apart: see everything.
            drawLine(
                color,
                Offset(s * 0.2f, s * 0.8f),
                Offset(s * 0.8f, s * 0.2f),
                stroke.width,
                cap = StrokeCap.Round,
            )
            drawPath(
                Path().apply {
                    moveTo(s * 0.52f, s * 0.2f)
                    lineTo(s * 0.8f, s * 0.2f)
                    lineTo(s * 0.8f, s * 0.48f)
                },
                color,
                style = stroke,
            )
            drawPath(
                Path().apply {
                    moveTo(s * 0.2f, s * 0.52f)
                    lineTo(s * 0.2f, s * 0.8f)
                    lineTo(s * 0.48f, s * 0.8f)
                },
                color,
                style = stroke,
            )
        }
        Glyph.Settings -> {
            // A gear: eight teeth around a ring.
            val c = Offset(s / 2, s / 2)
            repeat(8) { i ->
                val a = i * (PI.toFloat() / 4f)
                drawLine(
                    color,
                    Offset(c.x + cos(a) * s * 0.28f, c.y + sin(a) * s * 0.28f),
                    Offset(c.x + cos(a) * s * 0.47f, c.y + sin(a) * s * 0.47f),
                    s * 0.16f,
                    cap = StrokeCap.Butt,
                )
            }
            drawCircle(color, s * 0.33f, c)
            punch(s * 0.13f, c)
        }
    }
}
