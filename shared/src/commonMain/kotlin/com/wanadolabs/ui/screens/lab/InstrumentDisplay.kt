package com.wanadolabs.ui.screens.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.lab.Instrument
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
    Reading(Color(0xFFE5EDCF), Ink.electricDark),
    Ready(Color(0xFFDBE9C4), Ink.forest),
    Warning(Color(0xFFF6D9CB), Ink.brandDark)
}

private data class Readout(val value: String, val unit: String, val status: String, val signal: Signal) {
    val compact: String get() = if (unit.isEmpty()) value else "$value $unit"
}

private fun Instrument.nameForDisplay(): String = label.ifBlank {
    when (type) {
        "multimeter" -> "Multimeter"
        "pcmon" -> "PC monitor"
        "rgb" -> "RGB currents"
        else -> "Current"
    }
}

private fun Instrument.current(facts: Map<String, Any>) = (facts[fact] as? Number)?.toDouble() ?: 0.0

private fun reading(instrument: Instrument, facts: Map<String, Any>, goalMet: Boolean): Readout =
    when (instrument.type) {
        "multimeter" -> {
            val mode = facts["meter.mode"] as? String ?: "OFF"
            val value = (facts[instrument.fact] as? String ?: facts["meter.text"] as? String).orEmpty()
            when {
                mode == "OFF" -> Readout("Off", "", "Choose a mode on the bench", Signal.Idle)
                value == "FUSE" -> Readout(value, "", "Fuse blown", Signal.Warning)
                value == "OVER" -> Readout(value, "", "Reading out of range", Signal.Warning)
                mode == "CONT" -> {
                    val connected = facts["meter.beep"] == true
                    Readout(value.ifBlank { "—" }, "", if (connected) "Connection detected" else "Continuity", if (connected) Signal.Ready else Signal.Reading)
                }
                mode == "mA" -> Readout(value.ifBlank { "—" }, "mA", "Current", Signal.Reading)
                else -> Readout(value.ifBlank { "—" }, if (mode == "V") "V" else "", if (mode == "V") "Voltage" else mode, Signal.Reading)
            }
        }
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
            Readout(number, unit, screen.ifBlank { "PC is off" }, signal)
        }
        "rgb" -> Readout("View", "", "Red, green, and blue", Signal.Reading)
        else -> {
            val current = instrument.current(facts)
            val (status, signal) = when {
                current > 30 -> "Overload" to Signal.Warning
                current > 20 -> "Current is high" to Signal.Warning
                current >= 10 -> "In range" to Signal.Ready
                current > .05 -> "Low current" to Signal.Reading
                else -> "No current" to Signal.Idle
            }
            Readout(fixed(current, 1), "mA", status, signal)
        }
    }

@Composable
internal fun InstrumentChip(instrument: Instrument, facts: Map<String, Any>, goalMet: Boolean, expanded: Boolean, toggle: () -> Unit) {
    val reading = reading(instrument, facts, goalMet)
    val shape = RoundedCornerShape(Dim.radiusMd)
    Row(
        Modifier.heightIn(min = Dim.touch).clip(shape).background(Ink.surface).border(Border.hairline, Ink.line, shape)
            .clickable(role = Role.Button, onClickLabel = if (expanded) "Hide reading details" else "Show reading details", onClick = toggle)
            .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(reading.signal.indicator))
        Txt(instrument.nameForDisplay(), Type.caption, Ink.ink)
        Txt(reading.compact, Type.formula, Ink.forest, Modifier.clip(RoundedCornerShape(Dim.radiusSm)).background(reading.signal.face).padding(horizontal = Space.sm, vertical = Space.xs))
        Canvas(Modifier.size(12.dp)) {
            val edge = size.height * if (expanded) .62f else .38f
            val tip = size.height - edge
            val middle = Offset(size.width / 2, tip)
            drawLine(Ink.forest, Offset(size.width * .16f, edge), middle, 1.5.dp.toPx(), cap = StrokeCap.Round)
            drawLine(Ink.forest, middle, Offset(size.width * .84f, edge), 1.5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
internal fun InstrumentDetails(instrument: Instrument, facts: Map<String, Any>, goalMet: Boolean, modifier: Modifier = Modifier) {
    val reading = reading(instrument, facts, goalMet)
    val shape = RoundedCornerShape(Dim.radiusMd)
    Column(
        modifier.widthIn(max = 252.dp).fillMaxWidth().clip(shape).background(Ink.surface).border(Border.hairline, Ink.line, shape)
            .pointerInput(Unit) {
                // Keep touches on the readout from reaching the parts behind it.
                awaitEachGesture {
                    awaitFirstDown()
                    waitForUpOrCancellation()
                }
            }
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        when (instrument.type) {
            "rgb" -> RgbChannels(instrument, facts, Modifier.fillMaxWidth())
            "pcmon" -> Txt(reading.status, Type.caption, Ink.ink2)
            "multimeter" -> {
                Txt(reading.status, Type.caption, if (reading.signal == Signal.Warning) Ink.brandDark else Ink.forest)
                if (reading.signal != Signal.Idle) Txt("Turn the dial to change modes.", Type.caption, Ink.ink2)
            }
            else -> {
                Txt(reading.status, Type.caption, if (reading.signal == Signal.Warning) Ink.brandDark else Ink.forest)
                CurrentRange(instrument.current(facts), Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun RgbChannels(instrument: Instrument, facts: Map<String, Any>, modifier: Modifier) {
    val colors = listOf("Red" to Color(0xFFC94D4B), "Green" to Color(0xFF317654), "Blue" to Color(0xFF3B5FAE))
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        for ((channel, color) in colors) {
            val current = (facts["${instrument.fact}.${channel.lowercase()}.mA"] as? Number)?.toDouble() ?: 0.0
            val fraction by animateFloatAsState((current / 20).toFloat().coerceIn(0f, 1f), tween(if (Motion.reduced) 0 else 185))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Txt(channel, Type.caption, Ink.forest, Modifier.width(48.dp))
                Box(Modifier.weight(1f).height(7.dp).clip(CircleShape).background(Ink.forest.copy(alpha = .14f))) {
                    Box(Modifier.fillMaxWidth(fraction).height(7.dp).clip(CircleShape).background(color))
                }
                Txt("${fixed(current, 1)} mA", Type.formula, Ink.forest, Modifier.width(66.dp), align = TextAlign.End)
            }
        }
    }
}

@Composable
private fun CurrentRange(current: Double, modifier: Modifier) {
    val position by animateFloatAsState(sqrt((current / 80).coerceIn(0.0, 1.0)).toFloat(), tween(if (Motion.reduced) 0 else 185))
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(16.dp)) {
            Row(Modifier.fillMaxWidth().height(7.dp).align(Alignment.Center).clip(CircleShape)) {
                Box(Modifier.weight(.354f).height(7.dp).background(Ink.forest.copy(alpha = .24f)))
                Box(Modifier.weight(.146f).height(7.dp).background(Ink.mintDark))
                Box(Modifier.weight(.112f).height(7.dp).background(Ink.glowDark))
                Box(Modifier.weight(.388f).height(7.dp).background(Ink.brandDark))
            }
            Box(Modifier.offset(x = (maxWidth - 8.dp) * position).size(8.dp, 16.dp).clip(CircleShape).background(Ink.forestEdge))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Txt("Low", Type.caption, Ink.forest)
            Txt("High", Type.caption, Ink.forest)
        }
    }
}
