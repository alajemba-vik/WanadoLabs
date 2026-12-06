package com.wanadolabs.ui.mascot

import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.wanadolabs.ui.components.Playback
import com.wanadolabs.ui.components.Span
import com.wanadolabs.ui.components.fitCentered
import kotlin.math.PI
import kotlin.math.sin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

// What Puff-Puff does in each moment (see rememberPuffMoment). Each scene works out where Puff-Puff
// is from the one time elapsed into it, as the pictures' own animations do. A scene reads that time
// itself, so only Puff-Puff, not the picture under it, recomposes every frame of a moment.

/**
 * Home's Electronics hero: Puff-Puff walks in beside the breadboard while the orange lead is moved
 * to the LED's strip, looks at the LED, jumps in surprise as it lights, cheers and walks off. The
 * moment waits for the hero's [playback] and [ready]; [awaitCue] returns when the LED is
 * [LED_LIGHTS_IN_WATCH] from lighting. [scene] is the hero's picture size and [led] the LED in it,
 * in its pixels.
 */
@Composable
internal fun PuffWatchesLed(
    playback: Playback,
    ready: Boolean,
    awaitCue: suspend () -> Unit,
    scene: Size,
    led: Offset,
    modifier: Modifier,
) {
    val elapsed = rememberPuffMoment(Unit, WATCHES_LED_LENGTH, playback, ready, awaitCue) ?: return
    var ledInRoot by remember { mutableStateOf<Offset?>(null) }
    val gazeTarget = remember { { ledInRoot } }
    BoxWithConstraints(
        modifier.onGloballyPositioned {
            val frame = fitCentered(scene, it.size.toSize())
            ledInRoot = it.positionInRoot() + frame.topLeft + led * (frame.width / scene.width)
        }
    ) {
        val frame = fitCentered(scene, Size(maxWidth.value, maxHeight.value))
        val sprite =
            (frame.width * WatchesLed.SIZE_SHARE).dp.coerceIn(SPRITE_SMALLEST, SPRITE_LARGEST)
        val arrived = WatchesLed.WALKS_IN.at(elapsed)
        val gone = WatchesLed.WALKS_OFF.at(elapsed)
        val jump = WatchesLed.JUMPS.at(elapsed)
        val x =
            (frame.left + frame.width * (WatchesLed.START + WatchesLed.WALK * (arrived - gone))).dp
        val y = (frame.top + frame.height * WatchesLed.TOP).dp - WatchesLed.JUMP_HEIGHT * jump
        val pose =
            when {
                elapsed < WatchesLed.SURPRISED_FROM -> PuffPose.Calm
                elapsed < WatchesLed.CHEERS_FROM -> PuffPose.Concern
                else -> PuffPose.Cheer
            }
        CompositionLocalProvider(LocalPuffGazeTarget provides gazeTarget) {
            PuffSprite(
                pose,
                Modifier.placedAt(
                        x.keptWithin(maxWidth, sprite),
                        y.keptWithin(maxHeight, sprite),
                        sprite,
                    )
                    .graphicsLayer {
                        alpha =
                            WatchesLed.FADES_IN.at(elapsed) *
                                (1f - WatchesLed.FADES_OUT.at(elapsed))
                        rotationZ =
                            WatchesLed.JUMP_TILT * jump +
                                WatchesLed.WALK_TILT * arrived * (1f - gone)
                        transformOrigin = PUFF_FEET
                    },
            )
        }
    }
}

/**
 * Home's hero when it shows a workshop's picture instead of the Electronics hero (PC Hardware's
 * computer): Puff-Puff peeks up from behind the lower right of the [picture] (its size), smiles,
 * and sinks back. [key] is the picture's lab, and the moment waits for its [playback] and [ready].
 */
@Composable
internal fun PuffPeeks(
    key: Any,
    playback: Playback,
    ready: Boolean,
    picture: Size,
    modifier: Modifier,
) {
    val elapsed = rememberPuffMoment(key, PEEKS_LENGTH, playback, ready) ?: return
    BoxWithConstraints(modifier) {
        val frame = fitCentered(picture, Size(maxWidth.value, maxHeight.value))
        val sprite = (frame.width * Peeks.SIZE_SHARE).dp.coerceIn(PEEK_SMALLEST, SPRITE_LARGEST)
        val up = Peeks.RISES.at(elapsed) * (1f - Peeks.SINKS.at(elapsed))
        val x = (frame.right - frame.width * Peeks.EDGE_INSET).dp - sprite
        val y = (frame.top + frame.height * Peeks.HIDDEN_AT).dp - sprite * Peeks.RISE * up
        PuffSprite(
            if (elapsed >= Peeks.SMILES_FROM) PuffPose.Cheer else PuffPose.Calm,
            Modifier.placedAt(
                    x.keptWithin(maxWidth, sprite),
                    y.keptWithin(maxHeight, sprite),
                    sprite,
                )
                .graphicsLayer {
                    alpha = Peeks.FADES_IN.at(elapsed) * (1f - Peeks.FADES_OUT.at(elapsed))
                    rotationZ = Peeks.TILT * up
                },
        )
    }
}

/**
 * The workshop page's progress bar: Puff-Puff appears by the amber marker, hops twice, then jumps
 * high while the marker spins round once under it, lands, cheers and fades. [rise] is in jumps (the
 * bar decides how high one is), [sideways] in Puff-Puff's widths, [tilt] and [markerTurn] in
 * degrees, [squash] from 0 (none) to 1 (crouched to take off or land).
 */
internal data class PuffBalanceFrame(
    val rise: Float,
    val sideways: Float,
    val tilt: Float,
    val markerTurn: Float,
    val opacity: Float,
    val squash: Float,
    val cheer: Boolean,
)

/** The progress bar's moment, [elapsed] into it. */
internal fun puffBalanceFrame(elapsed: Duration): PuffBalanceFrame {
    val entered = Balance.ENTERS.at(elapsed)
    val leaving = Balance.LEAVES.at(elapsed)
    val jumps =
        Balance.FIRST_HOP_HEIGHT * Balance.FIRST_HOP.at(elapsed) +
            Balance.SECOND_HOP_HEIGHT * Balance.SECOND_HOP.at(elapsed) +
            Balance.BIG_JUMP.at(elapsed)
    return PuffBalanceFrame(
        rise = Balance.START_BELOW * (1f - entered) + jumps - Balance.SINKS * leaving,
        sideways = Balance.START_LEFT * (1f - entered) + Balance.DRIFTS_RIGHT * leaving,
        tilt =
            Balance.BIG_JUMP_TILT * Balance.BIG_JUMP.at(elapsed) +
                Balance.SECOND_HOP_TILT * Balance.SECOND_HOP.at(elapsed),
        markerTurn = FULL_TURN * Balance.MARKER_TURNS.at(elapsed),
        opacity = Balance.FADES_IN.at(elapsed) * (1f - Balance.FADES_OUT.at(elapsed)),
        squash = Balance.CROUCHES.maxOf { it.at(elapsed) },
        cheer = elapsed >= Balance.CHEERS_FROM,
    )
}

/** How long the progress bar's moment lasts. */
internal val BALANCE_LENGTH = 5.6.seconds

/** When the hero's LED lights, into [PuffWatchesLed]; the hero cues the moment by it. */
internal val LED_LIGHTS_IN_WATCH = 1.6.seconds

/** How long the hero's moments last. */
private val WATCHES_LED_LENGTH = 4.4.seconds
private val PEEKS_LENGTH = 3.8.seconds

/** Places a sprite [size] across with its top left at [x], [y] in the parent. */
internal fun Modifier.placedAt(
    x: Dp,
    y: Dp,
    size: Dp,
): Modifier = offset { IntOffset(x.roundToPx(), y.roundToPx()) }.size(size)

/** This position for a sprite [size] across, moved if need be so it stays inside [room]. */
internal fun Dp.keptWithin(room: Dp, size: Dp): Dp =
    coerceIn(0.dp, (room - size).coerceAtLeast(0.dp))

/**
 * A jump: up and back down along a sine over [begin] to [end], 0 outside it and 1 at its height.
 */
private class Hop(begin: Duration, end: Duration) {
    private val span = Span(begin, end, LinearEasing)

    fun at(time: Duration): Float = sin(span.at(time) * PI).toFloat().coerceAtLeast(0f)
}

private const val FULL_TURN = 360f

/** Puff-Puff's size on Home's hero: a share of the picture's width, kept between these. */
private val SPRITE_SMALLEST = 22.dp
private val PEEK_SMALLEST = 24.dp
private val SPRITE_LARGEST = 52.dp

/** [PuffWatchesLed]'s timeline and places, as shares of the hero's picture. */
private object WatchesLed {
    const val SIZE_SHARE = .145f
    /** Where Puff-Puff starts, across the picture, and how far it walks in. */
    const val START = .015f
    const val WALK = .10f
    /** Where Puff-Puff's top is, down the picture: beside the breadboard. */
    const val TOP = .53f
    val JUMP_HEIGHT = 9.dp
    const val JUMP_TILT = -9f
    const val WALK_TILT = 4f

    val FADES_IN = Span(Duration.ZERO, 440.milliseconds)
    val WALKS_IN = Span(Duration.ZERO, 968.milliseconds)
    val SURPRISED_FROM = 1628.milliseconds
    val JUMPS = Hop(SURPRISED_FROM, 2464.milliseconds)
    val CHEERS_FROM = 2508.milliseconds
    val WALKS_OFF = Span(3388.milliseconds, WATCHES_LED_LENGTH)
    val FADES_OUT = Span(3828.milliseconds, WATCHES_LED_LENGTH)
}

/** [PuffPeeks]'s timeline and places, as shares of the picture. */
private object Peeks {
    const val SIZE_SHARE = .16f
    /** How far in from the picture's right edge Puff-Puff peeks. */
    const val EDGE_INSET = .05f
    /** Where Puff-Puff hides, down the picture, and how much of itself it shows when up. */
    const val HIDDEN_AT = .77f
    const val RISE = .72f
    const val TILT = 11f

    val FADES_IN = Span(Duration.ZERO, 570.milliseconds)
    val RISES = Span(Duration.ZERO, 950.milliseconds)
    val SMILES_FROM = 1710.milliseconds
    val SINKS = Span(2774.milliseconds, PEEKS_LENGTH)
    val FADES_OUT = Span(3268.milliseconds, PEEKS_LENGTH)
}

/** [puffBalanceFrame]'s timeline, and its heights and shifts in [PuffBalanceFrame]'s units. */
private object Balance {
    const val START_BELOW = -1f
    const val START_LEFT = -.45f
    const val SINKS = .5f
    const val DRIFTS_RIGHT = .22f
    const val FIRST_HOP_HEIGHT = .7f
    const val SECOND_HOP_HEIGHT = .85f
    const val SECOND_HOP_TILT = -5f
    const val BIG_JUMP_TILT = 9f

    val FADES_IN = Span(Duration.ZERO, 672.milliseconds)
    val ENTERS = Span(Duration.ZERO, 1120.milliseconds)
    val FIRST_HOP = Hop(1344.milliseconds, 2016.milliseconds)
    val SECOND_HOP = Hop(2184.milliseconds, 2856.milliseconds)
    val BIG_JUMP = Hop(3024.milliseconds, 4200.milliseconds)
    /** The marker spins while Puff-Puff is high in the big jump. */
    val MARKER_TURNS = Span(3192.milliseconds, 3920.milliseconds)
    val CHEERS_FROM = 4256.milliseconds
    val LEAVES = Span(4648.milliseconds, BALANCE_LENGTH)
    val FADES_OUT = Span(4928.milliseconds, BALANCE_LENGTH)

    /** Puff-Puff crouches before each take-off and as it lands from the big jump. */
    val CROUCHES =
        listOf(
            Hop(1120.milliseconds, 1344.milliseconds),
            Hop(2016.milliseconds, 2184.milliseconds),
            Hop(2856.milliseconds, 3024.milliseconds),
            Hop(4200.milliseconds, 4480.milliseconds),
        )
}
