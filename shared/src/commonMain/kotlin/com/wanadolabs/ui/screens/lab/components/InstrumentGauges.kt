package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.utils.fixed
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.stringResource

/** The colour of each RGB channel's bar. */
private val Channel.color: Color
    get() =
        when (this) {
            Channel.Red -> Ink.channelRed
            Channel.Green -> Ink.channelGreen
            Channel.Blue -> Ink.channelBlue
        }

/** The colour of a band on a [PcDial]. */
private val Band.color: Color
    get() =
        when (this) {
            Band.Good -> Ink.mintDark
            Band.Caution -> Ink.glowDark
            Band.Danger -> Ink.brandDark
        }

/** A bar per channel of an RGB LED, each with its current. */
@Composable
internal fun RgbChannels(
    instrument: Instrument,
    facts: Map<String, Any>,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        for (channel in Channel.entries) {
            val current = instrument.channel(facts, channel)
            val fraction by
                animateFloatAsState(
                    (current / CHANNEL_FULL_MA).toFloat().coerceIn(0f, 1f),
                    Motion.tween(GAUGE_MOVE),
                )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Txt(
                    stringResource(channel.label),
                    Type.caption,
                    Ink.ink,
                    Modifier.width(CHANNEL_NAME),
                )
                Box(
                    Modifier.weight(1f)
                        .height(CHANNEL_BAR)
                        .clip(CircleShape)
                        .background(Ink.ink.copy(alpha = TRACK_ALPHA))
                ) {
                    Box(
                        Modifier.fillMaxWidth(fraction)
                            .height(CHANNEL_BAR)
                            .clip(CircleShape)
                            .background(channel.color)
                    )
                }
                Txt(
                    "${fixed(current, 1)} $MA",
                    Type.formula,
                    Ink.ink,
                    Modifier.width(CHANNEL_VALUE),
                    align = TextAlign.End,
                )
            }
        }
    }
}

/**
 * Where the current sits on the scale: off, low, the safe band, high, too much. A marker eases to
 * the reading.
 */
@Composable
internal fun CurrentRange(current: Double, modifier: Modifier) {
    val position by animateFloatAsState(currentPosition(current), Motion.tween(GAUGE_MOVE))
    val edges = listOf(0f) + listOf(IN_RANGE_MA, HIGH_MA, OVERLOAD_MA).map(::currentPosition) + 1f
    val colors = listOf(Ink.surfaceLine, Ink.mintDark, Ink.glowDark, Ink.bad)
    BoxWithConstraints(modifier.height(RANGE_MARKER_HEIGHT)) {
        Row(Modifier.fillMaxWidth().height(RANGE_BAR).align(Alignment.Center).clip(CircleShape)) {
            colors.forEachIndexed { i, color ->
                Box(Modifier.weight(edges[i + 1] - edges[i]).height(RANGE_BAR).background(color))
            }
        }
        Box(
            Modifier.offset(x = (maxWidth - RANGE_BAR) * position)
                .size(RANGE_BAR, RANGE_MARKER_HEIGHT)
                .clip(CircleShape)
                .background(Ink.ink)
                .border(Border.hairline, Ink.surface, CircleShape)
        )
    }
}

/**
 * A half-round analog gauge: coloured bands, a few ticks and a needle that eases to the reading.
 */
@Composable
internal fun PcDial(
    scale: DialScale,
    value: Double,
    modifier: Modifier = Modifier,
) {
    fun angleOf(value: Double) = HALF_TURN + HALF_TURN * scale.fraction(value)
    val needle by animateFloatAsState(angleOf(value), Motion.tween(NEEDLE_SWING))
    Canvas(modifier.size(width = DIAL_WIDTH, height = DIAL_HEIGHT)) {
        val stroke = DIAL_BAND.toPx()
        val radius = size.width / 2f - stroke / 2f
        val centre = Offset(size.width / 2f, size.height - HUB_RISE.toPx())
        val topLeft = Offset(centre.x - radius, centre.y - radius)
        for (zone in scale.zones) {
            val start = angleOf(zone.from)
            drawArc(
                zone.band.color,
                start,
                angleOf(zone.to) - start,
                false,
                topLeft,
                Size(radius * 2, radius * 2),
                style = Stroke(stroke),
            )
        }
        fun at(degrees: Float, length: Float): Offset {
            val radians = degrees * (PI.toFloat() / HALF_TURN)
            return Offset(centre.x + cos(radians) * length, centre.y + sin(radians) * length)
        }
        // Ticks at the quarters, inside the bands.
        val outer = radius - stroke / 2f - TICK_GAP.toPx()
        val inner = outer - TICK_LENGTH.toPx()
        for (quarter in 0..4) {
            val tick = HALF_TURN + QUARTER * quarter
            drawLine(
                Ink.muted,
                at(tick, inner),
                at(tick, outer),
                TICK_WIDTH.toPx(),
                StrokeCap.Round,
            )
        }
        drawLine(Ink.ink, centre, at(needle, radius - stroke), NEEDLE_WIDTH.toPx(), StrokeCap.Round)
        drawCircle(Ink.ink, HUB.toPx(), centre)
        drawCircle(Ink.surface, HUB_DOT.toPx(), centre)
    }
}

private const val HALF_TURN = 180f
/** A quarter of the dial's half turn, between ticks. */
private const val QUARTER = 45f
private val GAUGE_MOVE = 185.milliseconds
private val NEEDLE_SWING = 420.milliseconds
private const val TRACK_ALPHA = .14f
private val CHANNEL_NAME = 48.dp
private val CHANNEL_VALUE = 66.dp
private val CHANNEL_BAR = 7.dp
private val RANGE_BAR = 6.dp
private val RANGE_MARKER_HEIGHT = 14.dp
private val DIAL_WIDTH = 64.dp
private val DIAL_HEIGHT = 38.dp
/** The dial's coloured band, and how far its hub sits above the dial's foot. */
private val DIAL_BAND = 6.dp
private val HUB_RISE = 3.dp
/** The ticks: their gap inside the band, their length and width. */
private val TICK_GAP = 1.dp
private val TICK_LENGTH = 3.dp
private val TICK_WIDTH = 1.dp
/** The needle's width, and the hub it turns on with the dot at its centre. */
private val NEEDLE_WIDTH = 2.dp
private val HUB = 3.5.dp
private val HUB_DOT = 1.5.dp
