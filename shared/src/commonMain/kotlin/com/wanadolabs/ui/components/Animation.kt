package com.wanadolabs.ui.components

import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Motion
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.flow.first

/**
 * Whether an illustration's animation may run: only while it is on screen and its window has focus,
 * and never when motion is reduced. Attach [tracker] to the animated element and key the
 * animation's effect on [canPlay].
 */
@Stable
internal class Playback(private val window: WindowInfo) {
    private var shown by mutableStateOf(false)

    /**
     * Whether none of the element is cut off by the window or a scrolling parent. A character that
     * walks onto the picture should not do it half out of sight.
     */
    var fullyShown by mutableStateOf(false)
        private set

    val tracker: Modifier = Modifier.onGloballyPositioned {
        val bounds = it.boundsInWindow()
        shown = bounds.width > 0f && bounds.height > 0f
        fullyShown =
            shown &&
                bounds.width >= it.size.width - CLIPPED_SLACK &&
                bounds.height >= it.size.height - CLIPPED_SLACK
    }

    val canPlay: Boolean
        get() = shown && window.isWindowFocused && !Motion.reduced
}

/** Pixels an element may lose to rounding at the window's edge and still count as fully shown. */
private const val CLIPPED_SLACK = 1f

@Composable
internal fun rememberPlayback(): Playback {
    val window = LocalWindowInfo.current
    return remember(window) { Playback(window) }
}

/** Eases [value], clamped to 0..1, in and out: slow at both ends. */
internal fun smoothstep(value: Float): Float =
    value.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

/** [smoothstep] as an [Easing], the default for a [Span]. */
internal val SmoothstepEasing = Easing(::smoothstep)

/**
 * A stretch of an illustration's timeline, from [begin] to [end]. Drawn animations (Home's hero, a
 * workshop's idle animations) work out every part's state from one clock, so each change is a span
 * of it rather than an animation of its own.
 */
internal class Span(
    val begin: Duration,
    val end: Duration,
    private val easing: Easing = SmoothstepEasing,
) {
    init {
        require(end > begin) { "A span must end after it begins: $begin to $end" }
    }

    /** How far through this span the moment [time] is, eased, from 0 to 1. */
    fun at(time: Duration): Float =
        easing.transform(((time - begin) / (end - begin)).toFloat().coerceIn(0f, 1f))
}

/** A random length of time from [shortest] to [longest]. */
internal fun randomDuration(shortest: Duration, longest: Duration): Duration =
    shortest + (longest - shortest) * Random.nextDouble()

/**
 * The decorative animations on a page take turns: a workshop picture's idle animations and
 * Puff-Puff's moments never play at the same time, so Puff-Puff never hops beside a picture whose
 * LED is blowing out. Whoever wants to play waits for the turn.
 */
internal object AnimationTurn {
    private var taken by mutableStateOf(false)

    /** Waits until nothing else is playing, then runs [play] with the turn, and gives it back. */
    suspend fun <T> take(play: suspend () -> T): T {
        // Several players may be woken by the same release: each checks again before taking it.
        while (taken) snapshotFlow { taken }.first { !it }
        taken = true
        try {
            return play()
        } finally {
            taken = false
        }
    }
}

/**
 * Calls [onFrame] every frame with the time since the first one, until [length] has passed. Drawn
 * animations work out what to show from that time (see [Span]).
 */
internal suspend fun runFrames(length: Duration, onFrame: (Duration) -> Unit) {
    val start = withFrameNanos { it }
    var elapsed = Duration.ZERO
    while (elapsed < length) {
        elapsed = (withFrameNanos { it } - start).nanoseconds
        onFrame(elapsed)
    }
}

/** How far a card rises as it fades in. */
private val RISE = 10.dp

/**
 * Goes from 0 to 1 once, when the caller first appears, over [duration]. Starts at 1 when motion is
 * reduced. Pair it with [Modifier.rise].
 */
@Composable
fun rememberEntrance(duration: Duration): State<Float> {
    var entered by remember { mutableStateOf(Motion.reduced) }
    LaunchedEffect(Unit) { entered = true }
    return animateFloatAsState(if (entered) 1f else 0f, Motion.tween(duration))
}

/** Fades in and rises [RISE] into place as [progress] goes from 0 to 1. */
fun Modifier.rise(progress: State<Float>): Modifier = graphicsLayer {
    alpha = progress.value
    translationY = (1f - progress.value) * RISE.toPx()
}
