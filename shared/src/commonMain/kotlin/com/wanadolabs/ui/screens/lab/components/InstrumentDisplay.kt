package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.utils.fixed
import kotlin.math.sqrt

private enum class Signal {
    Idle,
    Reading,
    Ready,
    Warning,
}

private data class Readout(
    val value: String,
    val unit: String,
    val status: String,
    val signal: Signal,
) {
    val compact: String
        get() = if (unit.isEmpty()) value else "$value $unit"
}

private fun Instrument.nameForDisplay(): String = label.ifBlank {
    when (type) {
        "pcmon" -> "PC monitor"
        "rgb" -> "RGB currents"
        else -> "Simulated current"
    }
}

private fun Instrument.current(facts: Map<String, Any>) =
    (facts[fact] as? Number)?.toDouble() ?: 0.0

private fun reading(instrument: Instrument, facts: Map<String, Any>, goalMet: Boolean): Readout =
    when (instrument.type) {
        "pcmon" -> {
            val value = instrument.current(facts)
            val (number, unit) =
                when {
                    instrument.fact.endsWith("temp") -> fixed(value, 0) to "°C"
                    instrument.fact.endsWith("fps") -> fixed(value, 0) to "FPS"
                    instrument.fact.endsWith("load") -> fixed(value * 100, 0) to "%"
                    else -> fixed(value, 0) to ""
                }
            val screen = (facts["pc.screen"] as? String).orEmpty()
            val signal =
                when {
                    facts["pc.status"] == "BOOTS" || goalMet -> Signal.Ready
                    facts["pc.status"] == "OFF" || screen.isEmpty() -> Signal.Idle
                    else -> Signal.Warning
                }
            val status =
                when {
                    instrument.fact.endsWith("temp") &&
                        !((facts["pc.running"] as? Boolean) ?: false) &&
                        value >= 95 ->
                        "Last reading: thermal shutdown — add cooling before powering on again"
                    instrument.fact.endsWith("temp") && facts["pc.running"] == false ->
                        "PC not running"
                    else -> screen.ifBlank { "PC is off" }
                }
            Readout(number, unit, status, signal)
        }
        "rgb" -> Readout("View", "", "Red, green, and blue", Signal.Reading)
        else -> {
            val current = instrument.current(facts)
            val (status, signal) =
                when {
                    facts["circuit.status"] == "SHORT" -> "Short circuit" to Signal.Warning
                    instrument.fact == "battery.mA" && current > .05 ->
                        "Total supply current" to Signal.Reading
                    current > 30 -> "Overload" to Signal.Warning
                    current > 20 -> "Current is high" to Signal.Warning
                    current >= 10 -> "In range" to Signal.Ready
                    current > .05 -> "Low current" to Signal.Reading
                    else -> "No current" to Signal.Idle
                }
            if (facts["circuit.status"] == "SHORT") Readout("—", "", status, signal)
            else Readout(fixed(current, 1), "mA", status, signal)
        }
    }

@Composable
internal fun InstrumentReadout(
    instrument: Instrument,
    facts: Map<String, Any>,
    goalMet: Boolean,
    modifier: Modifier = Modifier,
    scale: Float = 1f,
    onScale: ((Float, Boolean) -> Unit)? = null,
    arranging: Boolean = false,
) {
    // Made bigger by drawing everything inside at a larger density, so it is laid out (and kept on
    // screen) at its real size.
    val outer = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalDensity provides
            androidx.compose.ui.unit.Density(outer.density * scale, outer.fontScale)
    ) {
        ReadoutBody(instrument, facts, goalMet, modifier, scale, onScale, arranging)
    }
}

@Composable
private fun ReadoutBody(
    instrument: Instrument,
    facts: Map<String, Any>,
    goalMet: Boolean,
    modifier: Modifier,
    scale: Float,
    onScale: ((Float, Boolean) -> Unit)?,
    arranging: Boolean,
) {
    val reading = reading(instrument, facts, goalMet)
    var tucked by remember(instrument) { mutableStateOf(true) }
    // An instrument, not a card: a dark casing in the lab's chrome colour around a backlit display.
    val shape = RoundedCornerShape(Dim.radiusMd)
    val window = RoundedCornerShape(Dim.radiusSm)
    val casing = Ink.night
    val face = Ink.lcd
    val light = Ink.ink
    val secondary = Ink.muted
    val tone =
        when (reading.signal) {
            Signal.Warning -> Ink.brandDark
            Signal.Ready -> Ink.mintDark
            Signal.Reading -> Ink.electricDark
            Signal.Idle -> light
        }
    val name = instrument.nameForDisplay()
    val kind =
        name.substringBefore(' ').takeIf { it == "Simulated" || it == "Estimated" } ?: "Simulated"
    val title = name.removePrefix("Simulated ").removePrefix("Estimated ")
    val described =
        Modifier.semantics(mergeDescendants = true) {
            contentDescription =
                if (instrument.type == "rgb") {
                    val channels =
                        listOf("red", "green", "blue").joinToString(", ") { channel ->
                            val value =
                                (facts["${instrument.fact}.$channel.mA"] as? Number)?.toDouble()
                                    ?: 0.0
                            "$channel ${fixed(value, 1)} milliamps"
                        }
                    "$title. $kind telemetry. $channels"
                } else "$title. $kind telemetry. ${reading.compact}. ${reading.status}"
            stateDescription = if (tucked) "Collapsed" else "Expanded"
        }
    var casingWidth by remember { mutableStateOf(1) }
    val currentScale = androidx.compose.runtime.rememberUpdatedState(scale)
    Column(
        modifier
            .overBench()
            .widthIn(max = 320.dp)
            .onSizeChanged { casingWidth = it.width.coerceAtLeast(1) }
            .clip(shape)
            .background(casing)
            .border(
                if (arranging) Border.outline else Border.hairline,
                if (arranging) Ink.handle else Ink.nightLine,
                shape,
            )
            .padding(Space.xs),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Row(
            (if (tucked) Modifier else Modifier.fillMaxWidth())
                .clip(window)
                .background(face)
                .then(described)
                .clickable(
                    role = Role.Button,
                    onClickLabel = if (tucked) "Expand telemetry" else "Collapse telemetry",
                ) {
                    tucked = !tucked
                }
                .heightIn(min = Dim.touch)
                .padding(horizontal = Space.sm, vertical = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Column(Modifier.weight(1f, fill = !tucked)) {
                Txt(title, Type.caption, light, maxLines = 2)
                Txt(if (kind == "Estimated") "Estimated" else "Simulated", Type.caption, secondary)
            }
            if (instrument.type == "rgb") {
                val channels = listOf("R" to "red", "G" to "green", "B" to "blue")
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        channels.forEach { (short, full) ->
                            val current =
                                (facts["${instrument.fact}.$full.mA"] as? Number)?.toDouble() ?: 0.0
                            Txt("$short ${fixed(current, 1)}", Type.formula, light, maxLines = 1)
                        }
                    }
                    Txt("mA", Type.caption, secondary)
                }
            } else {
                Column(Modifier.widthIn(max = 156.dp), horizontalAlignment = Alignment.End) {
                    Txt(
                        if (reading.unit.isEmpty()) reading.value else "≈ ${reading.compact}",
                        Type.number.copy(fontFamily = com.wanadolabs.ui.theme.Fonts.readout),
                        tone,
                        maxLines = 1,
                    )
                    if (tucked) Txt(reading.status, Type.caption, secondary, maxLines = 2)
                }
            }
            GlyphIcon(Glyph.ChevronDown, 16.dp, secondary, rotation = if (tucked) 0f else 180f)
        }
        if (!tucked)
            Box(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth()
                        .heightIn(max = 92.dp)
                        .clip(window)
                        .background(face)
                        .verticalScroll(rememberScrollState())
                        .padding(Space.sm),
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    if (instrument.type == "rgb") {
                        RgbChannels(instrument, facts, Modifier.fillMaxWidth())
                    } else {
                        Txt(reading.status, Type.caption, light)
                        if (
                            instrument.type != "pcmon" &&
                                instrument.fact != "battery.mA" &&
                                facts["circuit.status"] != "SHORT"
                        ) {
                            CurrentRange(instrument.current(facts), Modifier.fillMaxWidth())
                        }
                        if (instrument.type == "pcmon") {
                            dialFor(instrument)?.let {
                                PcDial(
                                    it,
                                    instrument.current(facts),
                                    Modifier.align(Alignment.CenterHorizontally),
                                )
                            }
                        }
                    }
                }
                // Drag the corner out to make the whole instrument bigger, in to make it smaller.
                if (onScale != null)
                    ResizeGrip(
                        "reading",
                        Ink.muted,
                        onDrag = { d ->
                            onScale(
                                currentScale.value * (1f + (d.x + d.y) / (2f * casingWidth)),
                                false,
                            )
                        },
                        onStep = { bigger ->
                            onScale(currentScale.value * if (bigger) 1.15f else 1f / 1.15f, true)
                        },
                        modifier = Modifier.align(Alignment.BottomEnd),
                        onEnd = { onScale(currentScale.value, true) },
                        size = 28.dp,
                    )
            }
    }
}

@Composable
private fun RgbChannels(instrument: Instrument, facts: Map<String, Any>, modifier: Modifier) {
    val text = Ink.ink
    val colors =
        listOf(
            "Red" to Color(0xFF9A383D),
            "Green" to Color(0xFF28664B),
            "Blue" to Color(0xFF355693),
        )
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        for ((channel, color) in colors) {
            val current =
                (facts["${instrument.fact}.${channel.lowercase()}.mA"] as? Number)?.toDouble()
                    ?: 0.0
            val fraction by
                animateFloatAsState(
                    (current / 20).toFloat().coerceIn(0f, 1f),
                    tween(if (Motion.reduced) 0 else 185),
                )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Txt(channel, Type.caption, text, Modifier.width(48.dp))
                Box(
                    Modifier.weight(1f)
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(text.copy(alpha = .14f))
                ) {
                    Box(
                        Modifier.fillMaxWidth(fraction)
                            .height(7.dp)
                            .clip(CircleShape)
                            .background(color)
                    )
                }
                Txt(
                    "${fixed(current, 1)} mA",
                    Type.formula,
                    text,
                    Modifier.width(66.dp),
                    align = TextAlign.End,
                )
            }
        }
    }
}

@Composable
private fun CurrentRange(current: Double, modifier: Modifier) {
    val position by
        animateFloatAsState(
            sqrt((current / 80).coerceIn(0.0, 1.0)).toFloat(),
            tween(if (Motion.reduced) 0 else 185),
        )
    // Off, low, the safe 10 to 20 mA band, high, too much: the same bands Puff-Puff talks about.
    BoxWithConstraints(modifier.height(14.dp)) {
        Row(Modifier.fillMaxWidth().height(6.dp).align(Alignment.Center).clip(CircleShape)) {
            Box(Modifier.weight(.354f).height(6.dp).background(Ink.surfaceLine))
            Box(Modifier.weight(.146f).height(6.dp).background(Ink.mintDark))
            Box(Modifier.weight(.112f).height(6.dp).background(Ink.glowDark))
            Box(Modifier.weight(.388f).height(6.dp).background(Ink.bad))
        }
        Box(
            Modifier.offset(x = (maxWidth - 6.dp) * position)
                .size(6.dp, 14.dp)
                .clip(CircleShape)
                .background(Ink.ink)
                .border(Border.hairline, Ink.surface, CircleShape)
        )
    }
}

/** One coloured band on a [PcDial], from [from] to [to] in the reading's own unit. */
private data class DialZone(val from: Double, val to: Double, val color: Color)

/**
 * The scale of a PC reading: its range and the bands Puff-Puff talks about (cool, warm, hot; smooth
 * or choppy).
 */
private data class DialScale(val min: Double, val max: Double, val zones: List<DialZone>)

private fun dialFor(instrument: Instrument): DialScale? =
    when {
        instrument.fact.endsWith("temp") ->
            DialScale(
                20.0,
                100.0,
                listOf(
                    DialZone(20.0, 60.0, Ink.mintDark),
                    DialZone(60.0, 85.0, Ink.glowDark),
                    DialZone(85.0, 100.0, Ink.brandDark),
                ),
            )
        instrument.fact.endsWith("fps") ->
            DialScale(
                0.0,
                200.0,
                listOf(
                    DialZone(0.0, 30.0, Ink.brandDark),
                    DialZone(30.0, 60.0, Ink.glowDark),
                    DialZone(60.0, 200.0, Ink.mintDark),
                ),
            )
        instrument.fact.endsWith("load") ->
            DialScale(
                0.0,
                1.2,
                listOf(
                    DialZone(0.0, .8, Ink.mintDark),
                    DialZone(.8, 1.0, Ink.glowDark),
                    DialZone(1.0, 1.2, Ink.brandDark),
                ),
            )
        else -> null
    }

/**
 * A half-round analog gauge: coloured bands, a few ticks and a needle that eases to the reading.
 */
@Composable
private fun PcDial(scale: DialScale, value: Double, modifier: Modifier = Modifier) {
    fun angleOf(v: Double) =
        180f + 180f * ((v - scale.min) / (scale.max - scale.min)).coerceIn(0.0, 1.0).toFloat()
    val needle by animateFloatAsState(angleOf(value), tween(if (Motion.reduced) 0 else 420))
    androidx.compose.foundation.Canvas(modifier.size(width = 64.dp, height = 38.dp)) {
        val stroke = 6.dp.toPx()
        val r = size.width / 2f - stroke / 2f
        val centre = Offset(size.width / 2f, size.height - 3.dp.toPx())
        val box = androidx.compose.ui.geometry.Size(r * 2, r * 2)
        val topLeft = Offset(centre.x - r, centre.y - r)
        for (zone in scale.zones) {
            val start = angleOf(zone.from)
            drawArc(
                zone.color,
                start,
                angleOf(zone.to) - start,
                false,
                topLeft,
                box,
                style = androidx.compose.ui.graphics.drawscope.Stroke(stroke),
            )
        }
        // Ticks at the quarters, inside the bands.
        for (i in 0..4) {
            val a = (180f + 45f * i) * (kotlin.math.PI.toFloat() / 180f)
            val outer = r - stroke / 2f - 1.dp.toPx()
            val inner = outer - 3.dp.toPx()
            drawLine(
                Ink.muted,
                Offset(
                    centre.x + kotlin.math.cos(a) * inner,
                    centre.y + kotlin.math.sin(a) * inner,
                ),
                Offset(
                    centre.x + kotlin.math.cos(a) * outer,
                    centre.y + kotlin.math.sin(a) * outer,
                ),
                1.dp.toPx(),
                androidx.compose.ui.graphics.StrokeCap.Round,
            )
        }
        val a = needle * (kotlin.math.PI.toFloat() / 180f)
        val tip = r - stroke
        drawLine(
            Ink.ink,
            centre,
            Offset(centre.x + kotlin.math.cos(a) * tip, centre.y + kotlin.math.sin(a) * tip),
            2.dp.toPx(),
            androidx.compose.ui.graphics.StrokeCap.Round,
        )
        drawCircle(Ink.ink, 3.5.dp.toPx(), centre)
        drawCircle(Ink.surface, 1.5.dp.toPx(), centre)
    }
}
