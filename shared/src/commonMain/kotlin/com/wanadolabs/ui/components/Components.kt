package com.wanadolabs.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun Txt(text: String, style: TextStyle, color: Color = Ink.ink, modifier: Modifier = Modifier, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE) {
    BasicText(text, modifier, style.copy(color = color, textAlign = align ?: TextAlign.Unspecified), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** The tactile button: a solid lower edge that shrinks as the face moves down when pressed. */
@Composable
fun PushButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    fill: Color = Ink.forest, edge: Color = Ink.forestEdge, textColor: Color = Ink.paper, enabled: Boolean = true
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val down = if (pressed && enabled) 3.dp else 0.dp
    Box(modifier.width(IntrinsicSize.Max).height(Dim.touch + 8.dp)) {
        Box(Modifier.fillMaxWidth().height(Dim.touch + 2.dp).offset(y = 5.dp).clip(RoundedCornerShape(Dim.radiusMd)).background(if (enabled) edge else Ink.line))
        Box(
            Modifier.fillMaxWidth().height(Dim.touch + 2.dp).offset(y = down).clip(RoundedCornerShape(Dim.radiusMd))
                .background(if (enabled) fill else Ink.line)
                .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center
        ) { Txt(text, Type.button, if (enabled) textColor else Ink.muted, Modifier.padding(horizontal = 16.dp), maxLines = 1) }
    }
}

@Composable
fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    PushButton(text, onClick, modifier, fill = Ink.paper2, edge = Ink.line, textColor = Ink.ink)

/** Icons drawn with strokes rather than Unicode glyphs, so they render crisp and identical on every platform. */
enum class Glyph { Back, Close, Restart, More, Profile, Settings }

@Composable
fun CircleButton(label: String, glyph: Glyph, onClick: () -> Unit, modifier: Modifier = Modifier, fill: Color = Ink.paper, color: Color = Ink.ink, size: Dp = Dim.iconButton) {
    Box(
        modifier.size(size).clip(CircleShape).background(fill).clickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(size * 0.46f)) {
            val s = this.size.minDimension
            val stroke = Stroke(width = s * 0.13f, cap = StrokeCap.Round)
            when (glyph) {
                Glyph.Back -> drawPath(
                    Path().apply {
                        moveTo(s * 0.64f, s * 0.08f)
                        lineTo(s * 0.22f, s * 0.5f)
                        lineTo(s * 0.64f, s * 0.92f)
                    },
                    color, style = stroke
                )
                Glyph.Close -> {
                    drawLine(color, Offset(s * 0.16f, s * 0.16f), Offset(s * 0.84f, s * 0.84f), stroke.width, cap = StrokeCap.Round)
                    drawLine(color, Offset(s * 0.84f, s * 0.16f), Offset(s * 0.16f, s * 0.84f), stroke.width, cap = StrokeCap.Round)
                }
                Glyph.Restart -> {
                    val r = s * 0.34f
                    val c = Offset(s / 2, s / 2)
                    val startDeg = -50f
                    drawArc(color, startAngle = startDeg, sweepAngle = 280f, useCenter = false, topLeft = Offset(c.x - r, c.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2), style = stroke)
                    val rad = startDeg * (PI.toFloat() / 180f)
                    val tip = Offset(c.x + r * cos(rad), c.y + r * sin(rad))
                    drawPath(
                        Path().apply {
                            moveTo(tip.x - s * 0.02f, tip.y - s * 0.16f)
                            lineTo(tip.x + s * 0.18f, tip.y)
                            lineTo(tip.x - s * 0.1f, tip.y + s * 0.14f)
                            close()
                        },
                        color
                    )
                }
                Glyph.More -> {
                    repeat(3) { i -> drawCircle(color, s * 0.1f, Offset(s * (0.25f + i * 0.25f), s * 0.5f)) }
                }
                Glyph.Profile -> {
                    // Head and shoulders, the familiar "account" mark.
                    drawCircle(color, s * 0.2f, Offset(s * 0.5f, s * 0.3f))
                    drawArc(color, 180f, 180f, useCenter = true, topLeft = Offset(s * 0.12f, s * 0.6f), size = androidx.compose.ui.geometry.Size(s * 0.76f, s * 0.7f))
                }
                Glyph.Settings -> {
                    // A gear: eight teeth around a ring.
                    val c = Offset(s / 2, s / 2)
                    repeat(8) { i ->
                        val a = i * (PI.toFloat() / 4f)
                        drawLine(color, Offset(c.x + cos(a) * s * 0.28f, c.y + sin(a) * s * 0.28f), Offset(c.x + cos(a) * s * 0.47f, c.y + sin(a) * s * 0.47f), s * 0.16f, cap = StrokeCap.Butt)
                    }
                    drawCircle(color, s * 0.33f, c)
                    drawCircle(fill, s * 0.13f, c)
                }
            }
        }
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.clip(shape).background(if (selected) Ink.ink else Color.Transparent)
            .then(if (selected) Modifier else Modifier.border(1.5.dp, Ink.line, shape))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp)
    ) { Txt(text, Type.caption, if (selected) Ink.paper else Ink.ink) }
}

/** A signal travels from terminal to terminal as lab steps are completed. */
@Composable
fun Pips(count: Int, done: Int, modifier: Modifier = Modifier) {
    if (count <= 0) return
    val position = animateFloatAsState(done.toFloat(), tween(if (Motion.reduced) 0 else 270))
    Canvas(modifier.height(12.dp).progressSemantics(done.toFloat() / count)) {
        val left = 4.dp.toPx()
        val gap = (size.width - 2 * left) / count
        val y = center.y
        val end = left + gap * count
        val progress = left + gap * position.value.coerceIn(0f, count.toFloat())
        drawLine(Ink.forest.copy(alpha = .20f), Offset(left, y), Offset(end, y), 2.dp.toPx(), StrokeCap.Round)
        drawLine(Ink.forest, Offset(left, y), Offset(progress, y), 2.dp.toPx(), StrokeCap.Round)
        repeat(count + 1) { i ->
            val x = left + i * gap
            drawCircle(if (x <= progress) Ink.forest else Ink.forest.copy(alpha = .44f), 2.4.dp.toPx(), Offset(x, y))
        }
        drawCircle(Ink.forest, 4.7.dp.toPx(), Offset(progress, y))
        drawCircle(Ink.glow, 3.6.dp.toPx(), Offset(progress, y))
    }
}

@Composable
fun StarRow(stars: Int, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(3) { i -> Txt("★", Type.title.copy(fontSize = Type.title.fontSize * (size.value / 20f)), if (i < stars) Ink.star else Ink.line) }
    }
}


/** What the mascot says. Optionally with a title, a formula line, answer buttons and follow-up actions. */
@Composable
fun SpeechBubble(
    text: String, modifier: Modifier = Modifier, title: String = "", options: List<String> = emptyList(), onOption: (Int) -> Unit = {},
    action: String = "", onAction: () -> Unit = {},
    accessory: (@Composable () -> Unit)? = null, onHint: () -> Unit, hintLabel: String
) {
    val bubbleShape = RoundedCornerShape(20.dp)
    Column(
        modifier.raisedShadow(bubbleShape).clip(bubbleShape).background(Ink.surface)
            .border(1.dp, Ink.line.copy(alpha = .72f), bubbleShape).padding(horizontal = 13.dp, vertical = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            accessory?.invoke()
            Txt(title, Type.bodyStrong, Ink.forest, Modifier.weight(1f).padding(start = if (accessory != null) 5.dp else 0.dp))
            Box(
                Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onHint).padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Txt(hintLabel, Type.caption, Ink.electricDark)
            }
        }
        Crossfade(
            text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            animationSpec = tween(if (Motion.reduced) 0 else 165), label = "Lab instruction"
        ) { current ->
            Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val formulaAt = current.indexOf('(').takeIf { it > 0 && current.contains('=') && current.contains('÷') }
                if (formulaAt != null) {
                    Txt(current.substring(0, formulaAt).trim().trimEnd(':'), Type.bubble)
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(Ink.canvasWarm).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Txt(current.substring(formulaAt).trim().trimEnd('.'), Type.formula, Ink.forest)
                    }
                } else {
                    Txt(current, Type.bubble)
                }
            }
        }
        if (options.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { i, o ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.canvasWarm)
                        .clickable(role = Role.Button) { onOption(i) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Txt(o, Type.bodyStrong.copy(fontSize = Type.bubble.fontSize), Ink.forest)
                }
            }
        }
        if (action.isNotEmpty()) WorkshopAction(action, onAction, Modifier.padding(top = 5.dp))
    }
}


@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))
