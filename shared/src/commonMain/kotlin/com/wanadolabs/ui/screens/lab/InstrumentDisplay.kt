package com.wanadolabs.ui.screens.lab

import androidx.compose.ui.semantics.contentDescription
import com.wanadolabs.ui.bench.tint
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.theme.raisedShadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.utils.fixed
import kotlin.math.sqrt
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Border

private enum class Signal(val face: Color, val indicator: Color) {
    Idle(Ink.canvasWarm, Ink.muted),
    Reading(Ink.lcd, Ink.electricDark),
    Ready(Ink.goodLight, Ink.forest),
    Warning(Ink.brandLight, Ink.brandDark)
}

private data class Readout(val value: String, val unit: String, val status: String, val signal: Signal) {
    val compact: String get() = if (unit.isEmpty()) value else "$value $unit"
}

private fun Instrument.nameForDisplay(): String = label.ifBlank {
    when (type) {
        "pcmon" -> "PC monitor"
        "rgb" -> "RGB currents"
        else -> "Simulated current"
    }
}

private fun Instrument.current(facts: Map<String, Any>) = (facts[fact] as? Number)?.toDouble() ?: 0.0

private fun reading(instrument: Instrument, facts: Map<String, Any>, goalMet: Boolean): Readout =
    when (instrument.type) {
        "pcmon" -> {
            val value = instrument.current(facts)
            val (number, unit) = when {
                instrument.fact.endsWith("temp") -> fixed(value, 0) to "°C"
                instrument.fact.endsWith("fps") -> fixed(value, 0) to "FPS"
                instrument.fact.endsWith("load") -> fixed(value * 100, 0) to "%"
                else -> fixed(value, 0) to ""
            }
            val screen = (facts["pc.screen"] as? String).orEmpty()
            val signal = when {
                facts["pc.status"] == "BOOTS" || goalMet -> Signal.Ready
                screen.isEmpty() -> Signal.Idle
                else -> Signal.Warning
            }
            val status = when {
                instrument.fact.endsWith("temp") && !((facts["pc.running"] as? Boolean) ?: false) && value >= 95 ->
                    "Last reading: thermal shutdown — add cooling before powering on again"
                else -> screen.ifBlank { "PC is off" }
            }
            Readout(number, unit, status, signal)
        }
        "rgb" -> Readout("View", "", "Red, green, and blue", Signal.Reading)
        else -> {
            val current = instrument.current(facts)
            val (status, signal) = when {
                facts["circuit.status"] == "SHORT" -> "Short circuit" to Signal.Warning
                instrument.fact == "battery.mA" && current > .05 -> "Total supply current" to Signal.Reading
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

/**
 * The lab's reading as a slim strip in the same chrome as the top bar: a status lamp, what is being estimated,
 * the number and, for currents, a small range gauge. It is deliberately not drawn as a device: the real
 * multimeter lives on the bench and has to be wired in to measure. Tap the chevron to tuck the strip into a
 * small pill that keeps just the number; tap the pill to bring it back.
 */
@Composable
internal fun InstrumentReadout(instrument: Instrument, facts: Map<String, Any>, goalMet: Boolean, modifier: Modifier = Modifier) {
    val reading = reading(instrument, facts, goalMet)
    var tucked by remember(instrument) { mutableStateOf(false) }
    val shape = RoundedCornerShape(Dim.radiusLg)
    val (lamp, tone) = when (reading.signal) {
        Signal.Warning -> Ink.brandDark to Ink.brandDark
        Signal.Ready -> Ink.mintDark to Ink.forest
        Signal.Reading -> Ink.electricDark to Ink.ink
        Signal.Idle -> Ink.line to Ink.ink2
    }
    val name = instrument.nameForDisplay()
    val kind = name.substringBefore(' ').takeIf { it == "Simulated" || it == "Estimated" } ?: "Simulated"
    val title = name.removePrefix("Simulated ").removePrefix("Estimated ")
    val chrome = modifier.overBench().raisedShadow(shape).clip(shape).background(Ink.surface)
        .border(Border.hairline, Ink.line.copy(alpha = .7f), shape)
    val described = Modifier.semantics(mergeDescendants = true) {
        contentDescription = "$name: ${reading.compact}. ${reading.status}"
        stateDescription = if (tucked) "Tucked away" else "Shown"
    }
    if (tucked) {
        Row(
            chrome.then(described).clickable(role = Role.Button, onClickLabel = "Show the reading") { tucked = false }
                .heightIn(min = Dim.touch).padding(horizontal = Space.md),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(lamp))
            Txt(if (instrument.type == "rgb") "RGB" else "≈ ${reading.compact}", Type.number, tone, maxLines = 1)
            GlyphIcon(Glyph.ChevronDown, 16.dp, Ink.muted)
        }
        return
    }
    Row(
        chrome.widthIn(min = 260.dp, max = 380.dp).then(described).padding(start = Space.md, end = Space.xxs, top = Space.xs, bottom = Space.xs),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                // The status lamp: grey when idle, blue reading, green in range, coral on a warning.
                Box(Modifier.size(8.dp).clip(CircleShape).background(lamp))
                Txt("${title.uppercase()} · ${kind.uppercase()}", Type.label, Ink.muted, Modifier.weight(1f), maxLines = 1)
            }
            if (instrument.type == "rgb") {
                RgbChannels(instrument, facts, Modifier.fillMaxWidth())
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Txt(if (reading.unit.isEmpty()) reading.value else "≈ ${reading.compact}", Type.number, tone, maxLines = 1)
                    if (instrument.type != "pcmon" && instrument.fact != "battery.mA" && facts["circuit.status"] != "SHORT") {
                        CurrentRange(instrument.current(facts), Modifier.weight(1f))
                    } else Box(Modifier.weight(1f))
                }
                Txt(reading.status, Type.caption, tone, maxLines = 2)
            }
        }
        // Put the strip away; the reading stays in a small pill.
        Box(
            Modifier.size(Dim.touch).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Tuck the reading away") { tucked = true },
            contentAlignment = Alignment.Center
        ) { GlyphIcon(Glyph.ChevronDown, 18.dp, Ink.muted, rotation = 180f) }
    }
}

@Composable
private fun RgbChannels(instrument: Instrument, facts: Map<String, Any>, modifier: Modifier) {
    val text = Ink.forest
    val colors = listOf("Red" to Color(0xFFC94D4B), "Green" to Color(0xFF317654), "Blue" to Color(0xFF3B5FAE))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        for ((channel, color) in colors) {
            val current = (facts["${instrument.fact}.${channel.lowercase()}.mA"] as? Number)?.toDouble() ?: 0.0
            val fraction by animateFloatAsState((current / 20).toFloat().coerceIn(0f, 1f), tween(if (Motion.reduced) 0 else 185))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Txt(channel, Type.caption, text, Modifier.width(48.dp))
                Box(Modifier.weight(1f).height(7.dp).clip(CircleShape).background(text.copy(alpha = .14f))) {
                    Box(Modifier.fillMaxWidth(fraction).height(7.dp).clip(CircleShape).background(color))
                }
                Txt("${fixed(current, 1)} mA", Type.formula, text, Modifier.width(66.dp), align = TextAlign.End)
            }
        }
    }
}

@Composable
private fun CurrentRange(current: Double, modifier: Modifier) {
    val position by animateFloatAsState(sqrt((current / 80).coerceIn(0.0, 1.0)).toFloat(), tween(if (Motion.reduced) 0 else 185))
    // Off, low, the safe 10 to 20 mA band, high, too much: the same bands Puff-Puff talks about.
    BoxWithConstraints(modifier.height(14.dp)) {
        Row(Modifier.fillMaxWidth().height(6.dp).align(Alignment.Center).clip(CircleShape)) {
            Box(Modifier.weight(.354f).height(6.dp).background(Ink.line))
            Box(Modifier.weight(.146f).height(6.dp).background(Ink.mintDark))
            Box(Modifier.weight(.112f).height(6.dp).background(Ink.glowDark))
            Box(Modifier.weight(.388f).height(6.dp).background(Ink.brandDark))
        }
        Box(
            Modifier.offset(x = (maxWidth - 6.dp) * position).size(6.dp, 14.dp).clip(CircleShape).background(Ink.ink)
                .border(Border.hairline, Ink.surface, CircleShape)
        )
    }
}
