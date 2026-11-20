package com.wanadolabs.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.floatingShadow
import com.wanadolabs.ui.theme.raisedShadow
import com.wanadolabs.utils.fixed
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun Txt(text: String, style: TextStyle, color: Color = Ink.ink, modifier: Modifier = Modifier, align: TextAlign? = null, maxLines: Int = Int.MAX_VALUE) {
    BasicText(text, modifier, style.copy(color = color, textAlign = align ?: TextAlign.Unspecified), maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

/** The tactile button: a solid lower edge that shrinks as the face moves down when pressed. */
@Composable
fun PushButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    fill: Color = Ink.brand, edge: Color = Ink.brandDark, textColor: Color = Ink.paper, enabled: Boolean = true
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val down = if (pressed && enabled) 3.dp else 0.dp
    Box(modifier.height(Dim.touch + 8.dp)) {
        Box(Modifier.fillMaxWidth().height(Dim.touch + 2.dp).offset(y = 5.dp).clip(RoundedCornerShape(Dim.radiusMd)).background(if (enabled) edge else Ink.line))
        Box(
            Modifier.fillMaxWidth().height(Dim.touch + 2.dp).offset(y = down).clip(RoundedCornerShape(Dim.radiusMd))
                .background(if (enabled) fill else Ink.line)
                .clickable(source, null, enabled = enabled, onClick = onClick),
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

/**
 * Progress bars: one per step plus one for the goal. Steps used to carry their own text label
 * underneath, but on a phone-width top bar there's rarely more than 15-20dp per step — nowhere near
 * enough for a word, so it just ellipsized into unreadable fragments. The mascot's speech bubble over
 * the bench already says what the current step is; these just need to show progress through it.
 */
@Composable
fun Pips(count: Int, done: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (i < done) Ink.brandLight else Ink.paper.copy(alpha = 0.2f)))
        }
    }
}

@Composable
fun StarRow(stars: Int, size: Dp = 20.dp, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(3) { i -> Txt("★", Type.title.copy(fontSize = Type.title.fontSize * (size.value / 20f)), if (i < stars) Ink.star else Ink.line) }
    }
}

/**
 * The pocket meter: the one bold element on a lab screen. What it shows depends on the lab's instrument:
 * an ammeter with a gauge, a multimeter's text display, or three channel bars for an RGB LED.
 */
@Composable
fun PocketMeter(instrument: Instrument, facts: Map<String, Any>, goalMet: Boolean, modifier: Modifier = Modifier) {
    Column(
        modifier.raisedShadow(RoundedCornerShape(Dim.radiusMd)).clip(RoundedCornerShape(Dim.radiusMd)).background(Ink.brandDark).padding(bottom = 4.dp)
            .clip(RoundedCornerShape(Dim.radiusMd)).background(Ink.brand).padding(8.dp)
    ) {
        if (instrument.label.isNotEmpty()) Txt(instrument.label.uppercase(), Type.label, Ink.paper, Modifier.padding(bottom = 6.dp))
        when (instrument.type) {
            "multimeter" -> {
                val text = facts["meter.text"] as? String ?: ""
                val mode = facts["meter.mode"] as? String ?: "OFF"
                val unit = when (mode) { "V" -> "V"; "mA" -> "mA"; "CONT" -> "♪"; else -> "" }
                val bad = text == "FUSE" || text == "OVER"
                Lcd(if (mode == "OFF") "OFF" else text, unit, if (mode == "OFF") "Dial is off" else modeName(mode), if (bad) Ink.badLight else if (facts["meter.beep"] == true) Ink.goodLight else Ink.mint)
            }
            "rgb" -> {
                Column(Modifier.clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.mint).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((ch, c) in listOf("red" to Color(0xFFE5334B), "green" to Color(0xFF12A56B), "blue" to Color(0xFF2D4BFF))) {
                        val mA = (facts["${instrument.fact}.$ch.mA"] as? Double) ?: 0.0
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Txt(ch.take(1).uppercase(), Type.label, Ink.ink, Modifier.width(14.dp))
                            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Ink.paper)) {
                                Box(Modifier.fillMaxWidth((mA / 20.0).toFloat().coerceIn(0f, 1f)).height(10.dp).background(c))
                            }
                            Txt(fixed(mA, 1), Type.formula, Ink.ink, Modifier.width(44.dp).padding(start = 6.dp), align = TextAlign.End)
                        }
                    }
                }
            }
            "pcmon" -> {
                val (value, unit) = pcReading(instrument.fact, facts)
                val screen = facts["pc.screen"] as? String ?: ""
                val ok = facts["pc.status"] == "BOOTS"
                Lcd(value, unit, screen.ifEmpty { "PC is off" }, if (ok || goalMet) Ink.goodLight else if (screen.isEmpty()) Ink.surfaceMuted else Ink.badLight)
            }
            else -> {
                val mA = (facts[instrument.fact] as? Double) ?: 0.0
                val word = when { mA > 30 -> "Overload"; mA > 20 -> "Too high"; mA >= 10 -> "Good"; mA >= 2 -> "Dim"; mA > 0.05 -> "Barely on"; else -> "Open circuit" }
                Lcd(fixed(mA, 1), "mA", word, if (mA > 30) Ink.badLight else if (goalMet || mA in 10.0..20.0) Ink.goodLight else Ink.mint)
                Gauge(sqrt((mA / 80.0).coerceIn(0.0, 1.0)).toFloat(), Modifier.padding(top = 10.dp))
            }
        }
    }
}

/** The number a PC monitor instrument shows for its fact, with its unit. */
fun pcReading(fact: String, facts: Map<String, Any>): Pair<String, String> {
    val v = (facts[fact] as? Double) ?: 0.0
    return when {
        fact.endsWith("temp") -> fixed(v, 0) to "°C"
        fact.endsWith("fps") -> fixed(v, 0) to "FPS"
        fact.endsWith("load") -> fixed(v * 100, 0) to "%"
        else -> fixed(v, 0) to ""
    }
}

private fun modeName(mode: String) = when (mode) { "V" -> "Volts"; "mA" -> "Milliamps"; "CONT" -> "Continuity"; else -> mode }

@Composable
private fun Lcd(value: String, unit: String, status: String, fill: Color) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm)).background(fill).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            // The live value should read like an instrument, not dominate the workshop. 30sp remains
            // legible at arm's length while avoiding a giant purple card on compact displays.
            Txt(value, Type.reading.copy(fontSize = 30.sp, lineHeight = 32.sp), Ink.ink, maxLines = 1)
            if (unit.isNotEmpty()) Txt(unit, Type.bodyStrong, Ink.ink, Modifier.padding(start = 4.dp, bottom = 4.dp))
        }
        Txt(status.uppercase(), Type.label, Ink.ink, maxLines = 1)
    }
}

@Composable
private fun Gauge(position: Float, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(position, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
    Column(modifier) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(19.dp)) {
            Row(Modifier.fillMaxWidth().height(9.dp).align(Alignment.Center).clip(RoundedCornerShape(5.dp)).border(2.dp, Ink.ink, RoundedCornerShape(5.dp))) {
                Box(Modifier.weight(0.354f).height(9.dp).background(Ink.line))
                Box(Modifier.weight(0.146f).height(9.dp).background(Ink.good))
                Box(Modifier.weight(0.112f).height(9.dp).background(Ink.warn))
                Box(Modifier.weight(0.388f).height(9.dp).background(Ink.bad))
            }
            Box(Modifier.offset(x = (maxWidth - 7.dp) * p.coerceIn(0f, 1f)).size(7.dp, 19.dp).clip(RoundedCornerShape(4.dp)).background(Ink.ink))
        }
        Row(Modifier.fillMaxWidth().padding(top = 3.dp)) {
            Txt("DIM", Type.label, Ink.paper, Modifier.weight(0.354f), align = TextAlign.Center)
            Txt("GOOD", Type.label, Ink.paper, Modifier.weight(0.146f), align = TextAlign.Center, maxLines = 1)
            Txt("", Type.label, Ink.paper, Modifier.weight(0.112f))
            Txt("BURNS", Type.label, Ink.paper, Modifier.weight(0.388f), align = TextAlign.Center)
        }
    }
}

/** What the mascot says. Optionally with a title, a formula line, answer buttons and follow-up actions. */
@Composable
fun SpeechBubble(
    text: String, modifier: Modifier = Modifier, title: String = "", options: List<String> = emptyList(), onOption: (Int) -> Unit = {},
    action: String = "", onAction: () -> Unit = {}, fill: Color = Ink.paper
) {
    val bubbleShape = RoundedCornerShape(6.dp, Dim.radiusMd, Dim.radiusMd, Dim.radiusMd)
    Column(
        modifier.floatingShadow(bubbleShape).clip(bubbleShape).background(fill).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (title.isNotEmpty()) Txt(title, Type.title)
        val formulaAt = text.indexOf('(').takeIf { it >= 0 && text.contains('=') && text.contains('÷') }
        if (formulaAt != null && formulaAt > 0) {
            Txt(text.substring(0, formulaAt).trim().trimEnd(':'), Type.bubble)
            Box(Modifier.clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.ink).padding(horizontal = 10.dp, vertical = 5.dp)) {
                Txt(text.substring(formulaAt).trim().trimEnd('.'), Type.formula, Ink.paper)
            }
        } else Txt(text, Type.bubble)
        if (options.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEachIndexed { i, o ->
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.brandLight).clickable { onOption(i) }.padding(horizontal = 12.dp, vertical = 9.dp)) {
                    Txt(o, Type.bodyStrong.copy(fontSize = Type.bubble.fontSize), Ink.brandDark)
                }
            }
        }
        if (action.isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(50)).background(Ink.brand).clickable(onClick = onAction).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Txt(action, Type.caption.copy(fontWeight = Type.bodyStrong.fontWeight), Ink.paper)
        }
    }
}

/**
 * The one options menu used across the app: a paper card that drops from the top-right "More"
 * button over a dimmed scrim. The lab controls and the home menu both use it, so they look and
 * animate the same way. Tapping outside the card closes it.
 */
@Composable
fun OptionsMenu(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val amount by animateFloatAsState(if (shown) 1f else 0f, tween(180))
    Box(Modifier.fillMaxSize().background(Ink.ink.copy(alpha = 0.34f)).clickable { close() }, contentAlignment = Alignment.TopEnd) {
        Column(
            Modifier.padding(top = 62.dp, end = 12.dp).width(264.dp)
                .graphicsLayer { alpha = amount; translationY = -16f * (1f - amount); scaleX = 0.96f + 0.04f * amount; scaleY = 0.96f + 0.04f * amount }
                .floatingShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper)
                .clickable(enabled = false) {}.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Txt(title, Type.label, Ink.muted)
            content()
        }
    }
}

@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))
