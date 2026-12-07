package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Fonts
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.utils.fixed
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.readout_about
import wanadolabs.shared.generated.resources.readout_approx
import wanadolabs.shared.generated.resources.readout_channel_value
import wanadolabs.shared.generated.resources.readout_collapse
import wanadolabs.shared.generated.resources.readout_collapsed
import wanadolabs.shared.generated.resources.readout_estimated
import wanadolabs.shared.generated.resources.readout_expand
import wanadolabs.shared.generated.resources.readout_expanded
import wanadolabs.shared.generated.resources.readout_simulated

/**
 * The reading strip over the bench: the instrument's name, its value and a status line, tucked to
 * one row until tapped open to show its gauge. It is drawn bigger by [scale]. [onScale] is set only
 * while the workspace is being arranged: the strip shows its outline and lets the learner resize it
 * from its corner, saving when the gesture ends.
 */
@Composable
internal fun InstrumentReadout(
    instrument: Instrument,
    facts: Map<String, Any>,
    completed: Boolean,
    modifier: Modifier = Modifier,
    scale: Float = 1f,
    onScale: ((scale: Float, save: Boolean) -> Unit)? = null,
    onFoldedHeight: (Dp) -> Unit = {},
) {
    // Made bigger by drawing everything inside at a larger density, so it is laid out (and kept on
    // screen) at its real size.
    val outer = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(outer.density * scale, outer.fontScale)
    ) {
        ReadoutBody(instrument, facts, completed, modifier, scale, onScale, onFoldedHeight)
    }
}

@Composable
private fun ReadoutBody(
    instrument: Instrument,
    facts: Map<String, Any>,
    completed: Boolean,
    modifier: Modifier,
    scale: Float,
    onScale: ((scale: Float, save: Boolean) -> Unit)?,
    onFoldedHeight: (Dp) -> Unit,
) {
    val reading = reading(instrument, facts, completed)
    val density = LocalDensity.current
    var tucked by remember(instrument) { mutableStateOf(true) }
    // An instrument, not a card: a dark casing in the lab's chrome colour around a backlit display.
    val shape = RoundedCornerShape(Dim.radiusMd)
    var casingWidth by remember { mutableStateOf(1) }
    Column(
        modifier
            .overBench()
            .widthIn(max = READOUT_MAX_WIDTH)
            .onSizeChanged {
                casingWidth = it.width.coerceAtLeast(1)
                // Folded, at its standard size (this is drawn [scale] times bigger).
                if (tucked) onFoldedHeight(with(density) { it.height.toDp() })
            }
            .clip(shape)
            .background(Ink.night)
            .then(
                if (onScale != null) Modifier.arrangeOutline(shape)
                else Modifier.border(Border.hairline, Ink.nightLine, shape)
            )
            .padding(Space.xs),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        ReadoutWindow(instrument, facts, reading, tucked) { tucked = !tucked }
        if (!tucked) ReadoutDetail(instrument, facts, reading, scale, casingWidth, onScale)
    }
}

/**
 * The always-visible row of the display: the instrument's name, its value and, while [tucked], its
 * status. Tapping it opens or tucks the detail below.
 */
@Composable
private fun ReadoutWindow(
    instrument: Instrument,
    facts: Map<String, Any>,
    reading: Readout,
    tucked: Boolean,
    onToggle: () -> Unit,
) {
    val name = instrument.title()
    val title = name.name.resolve()
    val source =
        stringResource(
            if (name.estimated) Res.string.readout_estimated else Res.string.readout_simulated
        )
    val status = reading.status.resolve()
    val rgb = instrument.kind == InstrumentKind.RGB
    val withUnit = if (reading.unit.isEmpty()) reading.value else "${reading.value} ${reading.unit}"
    val spoken =
        if (rgb)
            Channel.entries
                .map {
                    stringResource(
                        Res.string.readout_channel_value,
                        stringResource(it.label),
                        fixed(instrument.channel(facts, it), 1),
                    )
                }
                .joinToString(", ")
        else "$withUnit. $status"
    val description = stringResource(Res.string.readout_about, title, source, spoken)
    val state =
        stringResource(if (tucked) Res.string.readout_collapsed else Res.string.readout_expanded)
    val toggle =
        stringResource(if (tucked) Res.string.readout_expand else Res.string.readout_collapse)
    Row(
        (if (tucked) Modifier else Modifier.fillMaxWidth())
            .clip(RoundedCornerShape(Dim.radiusSm))
            .background(Ink.lcd)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                stateDescription = state
            }
            .clickable(role = Role.Button, onClickLabel = toggle, onClick = onToggle)
            .heightIn(min = Dim.touch)
            .padding(horizontal = Space.sm, vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        // The name is measured before the value, so a short window (a phone held sideways) wraps it
        // onto a second line instead of cutting it off; the value gives up the room.
        Column(
            if (rgb) Modifier.weight(1f, fill = !tucked)
            else Modifier.widthIn(max = TITLE_MAX_WIDTH)
        ) {
            Txt(title, Type.caption, Ink.ink, maxLines = 2)
            Txt(source, Type.caption, Ink.muted)
        }
        if (rgb) {
            // Each channel's letter over its current, the columns apart, with the unit once after
            // them on the same line, so no number runs into the next letter.
            Row(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalAlignment = Alignment.Bottom,
            ) {
                Channel.entries.forEach { channel ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Txt(stringResource(channel.label).take(1), Type.caption, Ink.muted)
                        Txt(
                            fixed(instrument.channel(facts, channel), 1),
                            ReadoutNumber,
                            Ink.ink,
                            maxLines = 1,
                        )
                    }
                }
                Txt(MA, Type.caption, Ink.muted, maxLines = 1)
            }
        } else {
            Column(
                Modifier.weight(1f, fill = !tucked).widthIn(max = VALUE_MAX_WIDTH),
                horizontalAlignment = Alignment.End,
            ) {
                Txt(
                    if (reading.unit.isEmpty()) reading.value
                    else stringResource(Res.string.readout_approx, withUnit),
                    ReadoutNumber,
                    reading.signal.tone,
                    maxLines = 1,
                )
                if (tucked) Txt(status, Type.caption, Ink.muted, maxLines = 2)
            }
        }
        GlyphIcon(Glyph.ChevronDown, Dim.iconSm, Ink.muted, rotation = if (tucked) 0f else 180f)
    }
}

/**
 * The opened display: the status and a gauge (the current's bands, a PC's dial, or a bar per RGB
 * channel). While the workspace is being arranged ([onScale] set), its corner grip resizes the
 * whole instrument: drag out to make it bigger, in to make it smaller.
 */
@Composable
private fun ReadoutDetail(
    instrument: Instrument,
    facts: Map<String, Any>,
    reading: Readout,
    scale: Float,
    casingWidth: Int,
    onScale: ((scale: Float, save: Boolean) -> Unit)?,
) {
    val currentScale = rememberUpdatedState(scale)
    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth()
                .heightIn(max = DETAIL_MAX_HEIGHT)
                .clip(RoundedCornerShape(Dim.radiusSm))
                .background(Ink.lcd)
                .verticalScroll(rememberScrollState())
                .padding(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            if (instrument.kind == InstrumentKind.RGB)
                RgbChannels(instrument, facts, Modifier.fillMaxWidth())
            else {
                Txt(reading.status.resolve(), Type.caption, Ink.ink)
                if (instrument.showsCurrentRange(facts))
                    CurrentRange(instrument.current(facts), Modifier.fillMaxWidth())
                if (instrument.kind == InstrumentKind.PC_MONITOR)
                    dialFor(instrument)?.let {
                        PcDial(
                            it,
                            instrument.current(facts),
                            Modifier.align(Alignment.CenterHorizontally),
                        )
                    }
            }
        }
        if (onScale != null)
            ResizeGrip(
                Resizable.Reading,
                Ink.muted,
                ResizeHandlers(
                    onDrag = { drag ->
                        onScale(
                            currentScale.value * (1f + (drag.x + drag.y) / (2f * casingWidth)),
                            false,
                        )
                    },
                    onStep = { bigger -> onScale(currentScale.value * resizeStep(bigger), true) },
                    onEnd = { onScale(currentScale.value, true) },
                ),
                Modifier.align(Alignment.BottomEnd),
                size = READOUT_GRIP,
            )
    }
}

/** The colour of the value: what the reading's [Signal] says about the build. */
private val Signal.tone: Color
    get() =
        when (this) {
            Signal.Warning -> Ink.brandDark
            Signal.Ready -> Ink.mintDark
            Signal.Reading -> Ink.electricDark
            Signal.Idle -> Ink.ink
        }

/** The reading's value: the instrument's own display face, with equal-width digits. */
private val ReadoutNumber: TextStyle
    get() = Type.number.copy(fontFamily = Fonts.readout)

private val READOUT_MAX_WIDTH = 320.dp
private val VALUE_MAX_WIDTH = 156.dp
private val TITLE_MAX_WIDTH = 120.dp
private val DETAIL_MAX_HEIGHT = 92.dp
private val READOUT_GRIP = 28.dp
