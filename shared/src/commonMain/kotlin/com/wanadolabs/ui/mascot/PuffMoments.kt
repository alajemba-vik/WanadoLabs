package com.wanadolabs.ui.mascot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import com.wanadolabs.ui.components.smoothstep
import com.wanadolabs.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

internal val LocalPuffMomentPage = compositionLocalOf<PuffMomentPage?> { null }

@Stable
internal class PuffMomentPage(initiallyEnabled: Boolean) {
    var enabled by mutableStateOf(initiallyEnabled)
    var foreground by mutableStateOf(false)
    var scrolling by mutableStateOf(false)
    var touching by mutableStateOf(false)
    var activity by mutableIntStateOf(0)
        private set

    val quiet: Boolean
        get() = enabled && foreground && !scrolling && !touching && !Motion.reduced

    fun markActivity() {
        activity++
    }
}

internal fun Modifier.observePuffActivity(page: PuffMomentPage): Modifier =
    pointerInput(page) {
            try {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pressed = event.changes.any { it.pressed }
                        if (pressed || page.touching || event.type == PointerEventType.Scroll) {
                            page.markActivity()
                        }
                        page.touching = pressed
                    }
                }
            } finally {
                page.touching = false
                page.markActivity()
            }
        }
        .onPreviewKeyEvent {
            page.markActivity()
            false
        }

internal class PuffMomentGate {
    private var owner: Any? = null
    private var nextAt = 0L

    fun claim(token: Any, now: Long, cooldown: Long): Boolean {
        if (owner != null || now < nextAt) return false
        owner = token
        nextAt = now + cooldown
        return true
    }

    fun release(token: Any) {
        if (owner === token) owner = null
    }

    fun waitMillis(now: Long): Long = (nextAt - now).coerceAtLeast(0L)
}

private object MomentSession {
    val gate = PuffMomentGate()
    private val origin = TimeSource.Monotonic.markNow()

    fun now(): Long = origin.elapsedNow().inWholeMilliseconds
}

internal class PuffMomentRun(
    val phase: State<Float>,
    val tracker: Modifier,
    val canPlay: Boolean,
)

@Composable
internal fun rememberPuffMoment(
    anchorKey: Any,
    durationMillis: Int,
    eligible: Boolean = true,
    awaitCue: suspend () -> Boolean = { true },
): PuffMomentRun {
    val page = LocalPuffMomentPage.current
    val window = LocalWindowInfo.current
    var fullyVisible by remember(anchorKey) { mutableStateOf(false) }
    val tracker =
        remember(anchorKey) {
            Modifier.onGloballyPositioned { coordinates ->
                val bounds = coordinates.boundsInWindow()
                fullyVisible =
                    coordinates.size.width > 0 &&
                        coordinates.size.height > 0 &&
                        bounds.width >= coordinates.size.width - 1f &&
                        bounds.height >= coordinates.size.height - 1f
            }
        }
    val canPlay = page?.quiet == true && window.isWindowFocused && fullyVisible && eligible
    val activity = page?.activity ?: 0
    val cue by rememberUpdatedState(awaitCue)
    val phase = remember(anchorKey) { Animatable(-1f) }
    val token = remember(anchorKey) { Any() }
    LaunchedEffect(page, canPlay, activity, anchorKey) {
        phase.snapTo(-1f)
        if (!canPlay || page == null) return@LaunchedEffect
        val gate = MomentSession.gate
        val quietDelay = Random.nextLong(15_000L, 30_001L)
        delay(maxOf(quietDelay, gate.waitMillis(MomentSession.now())))
        if (!page.quiet || page.activity != activity || !window.isWindowFocused) {
            return@LaunchedEffect
        }
        if (Random.nextFloat() > .78f) return@LaunchedEffect
        val synchronized = withTimeoutOrNull(12_000L) { cue() } == true
        if (
            !synchronized ||
                !page.quiet ||
                page.activity != activity ||
                !window.isWindowFocused ||
                !fullyVisible
        )
            return@LaunchedEffect
        if (!gate.claim(token, MomentSession.now(), Random.nextLong(60_000L, 180_001L))) {
            return@LaunchedEffect
        }
        try {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(durationMillis, easing = LinearEasing))
            phase.snapTo(-1f)
        } finally {
            gate.release(token)
        }
    }
    val state = phase.asState()
    return PuffMomentRun(state, tracker, canPlay)
}

internal data class PuffBalanceFrame(
    val rise: Float,
    val sideways: Float,
    val tilt: Float,
    val markerTurn: Float,
    val opacity: Float,
    val squash: Float,
    val cheer: Boolean,
)

internal fun puffBalanceFrame(phase: Float): PuffBalanceFrame {
    val t = phase.coerceIn(0f, 1f)
    fun span(start: Float, end: Float) = smoothstep((t - start) / (end - start))
    fun hop(start: Float, end: Float): Float {
        if (t <= start || t >= end) return 0f
        return sin(((t - start) / (end - start)) * PI).toFloat().coerceAtLeast(0f)
    }
    val entrance = span(0f, .20f)
    val exit = span(.83f, 1f)
    val jumps = .7f * hop(.24f, .36f) + .85f * hop(.39f, .51f) + hop(.54f, .75f)
    val compression = maxOf(hop(.20f, .24f), hop(.36f, .39f), hop(.51f, .54f), hop(.75f, .80f))
    return PuffBalanceFrame(
        rise = -1.0f * (1f - entrance) + jumps - .5f * exit,
        sideways = -.45f * (1f - entrance) + .22f * exit,
        tilt = 9f * hop(.54f, .75f) - 5f * hop(.39f, .51f),
        markerTurn = 360f * span(.57f, .70f),
        opacity = if (phase < 0f) 0f else span(0f, .12f) * (1f - span(.88f, 1f)),
        squash = compression,
        cheer = t in .76f..1f,
    )
}
