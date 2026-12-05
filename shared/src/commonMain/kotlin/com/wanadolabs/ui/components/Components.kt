package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun Txt(
    text: String,
    style: TextStyle,
    color: Color = Ink.ink,
    modifier: Modifier = Modifier,
    align: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(
        text,
        modifier,
        style.copy(color = color, textAlign = align ?: TextAlign.Unspecified),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/**
 * The primary button: a tactile face over a darker lower edge that shrinks when pressed. Use it for
 * the one main action on a screen or dialog, and with `fill = Ink.brandDark` for a destructive one.
 * Everything else is a [QuietButton].
 *
 * On a phone held upright ([LocalCompact]) buttons fill the width of their card. Two side by side
 * share it with `Modifier.weight(1f)`. Pass `fillOnCompact = false` only where full width would
 * break the layout, such as controls floating over the bench.
 */
@Composable
fun PushButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Color = Ink.apricot,
    edge: Color = Ink.apricotDark,
    textColor: Color = Ink.ink,
    enabled: Boolean = true,
    fillOnCompact: Boolean = true,
    trailing: Glyph? = null,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val down = if (pressed && enabled) Border.buttonPress else 0.dp
    val shape = RoundedCornerShape(Dim.radiusMd)
    Box(
        modifier
            .compactFill(fillOnCompact)
            .width(IntrinsicSize.Max)
            .clip(shape)
            .background(if (enabled) edge else Ink.line)
    ) {
        Box(
            Modifier.fillMaxWidth()
                .padding(bottom = Border.buttonEdge)
                .offset(y = down)
                .heightIn(min = BUTTON_FACE)
                .clip(shape)
                .background(if (enabled) fill else Ink.line)
                .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = Space.lg, vertical = Space.sm),
            contentAlignment = Alignment.Center,
        ) {
            if (trailing == null)
                Txt(
                    text,
                    Type.button,
                    if (enabled) textColor else Ink.muted,
                    align = TextAlign.Center,
                )
            else
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Txt(
                        text,
                        Type.button,
                        if (enabled) textColor else Ink.muted,
                        Modifier.weight(1f),
                    )
                    GlyphIcon(trailing, 20.dp, textColor)
                }
        }
    }
}

private val BUTTON_FACE = Dim.touch + 2.dp

@Composable
private fun Modifier.compactFill(enabled: Boolean): Modifier =
    if (enabled && LocalCompact.current) fillMaxWidth() else this

/**
 * The secondary button: flat, outlined, no lower edge, so it never competes with the [PushButton]
 * beside it. Use it for "cancel", "keep going", "sign in" next to "create account", and similar. It
 * takes the same height as a PushButton so the two line up in a row.
 */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fillOnCompact: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(Dim.radiusMd)
    Box(
        modifier
            .compactFill(fillOnCompact)
            .width(IntrinsicSize.Max)
            .heightIn(min = BUTTON_FACE + Border.buttonEdge)
            .clip(shape)
            .background(if (pressed && enabled) Ink.canvasWarm else Ink.surface)
            .border(Border.outline, if (enabled) Ink.forest.copy(alpha = .55f) else Ink.line, shape)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.lg, vertical = Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, Type.button, if (enabled) Ink.forest else Ink.muted, align = TextAlign.Center)
    }
}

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
    color: Color = Ink.forest,
    modifier: Modifier = Modifier,
    rotation: Float = 0f,
) {
    Canvas(modifier.size(size).graphicsLayer { rotationZ = rotation }) {
        drawGlyph(glyph, color, Color.Transparent)
    }
}

private fun DrawScope.drawGlyph(glyph: Glyph, color: Color, fill: Color) {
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
            drawCircle(fill, s * 0.1f, Offset(s * 0.52f, s * 0.74f))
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
            drawCircle(fill, s * 0.13f, c)
        }
    }
}

@Composable
fun CircleButton(
    label: String,
    glyph: Glyph,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Color = Ink.paper,
    color: Color = Ink.ink,
    size: Dp = Dim.iconButton,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(fill)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * 0.46f)) { drawGlyph(glyph, color, fill) }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .clip(shape)
            .background(if (selected) Ink.ink else Color.Transparent)
            .then(if (selected) Modifier else Modifier.border(1.5.dp, Ink.line, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = Space.md, vertical = Space.sm)
    ) {
        Txt(text, Type.caption, if (selected) Ink.paper else Ink.ink)
    }
}

/** Inlaid track with a brass marker, styled after the lab's physical bench controls. */
@Composable
fun WorkshopProgress(fraction: Float, modifier: Modifier = Modifier) {
    val value = fraction.coerceIn(0f, 1f)
    val progress = animateFloatAsState(value, tween(if (Motion.reduced) 0 else 260))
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

@Composable fun VSpace(h: Dp) = Spacer(Modifier.height(h))
