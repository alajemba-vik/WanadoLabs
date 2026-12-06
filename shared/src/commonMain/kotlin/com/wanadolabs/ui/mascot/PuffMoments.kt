package com.wanadolabs.ui.mascot

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.ui.components.AnimationTurn
import com.wanadolabs.ui.components.Playback
import com.wanadolabs.ui.components.randomDuration
import com.wanadolabs.ui.components.rememberIllustration
import com.wanadolabs.ui.components.runFrames
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.compose.koinInject

/*
 * Puff-Puff's moments: now and then, on a page left alone for a while, Puff-Puff appears at one
 * place on it (Home's hero, a workshop's progress bar), does something small and goes. They are
 * rare, one at a time across the app, and only for someone who is not busy with the page.
 */

/** The page whose moments the places on it take part in; null on a page without moments. */
internal val LocalPuffMomentPage = compositionLocalOf<PuffMomentPage?> { null }

/**
 * A page where Puff-Puff has moments. A moment waits for the page to be [quiet]: Puff-Puff is
 * switched on in Settings, the page is in the foreground, and no one is scrolling its [scroll] or
 * touching it. Any input starts the wait again.
 */
@Stable
internal class PuffMomentPage(enabled: Boolean, private val scroll: ScrollState) {
    /** Whether Puff-Puff is switched on in Settings. */
    var enabled by mutableStateOf(enabled)
        private set

    private var foreground by mutableStateOf(false)
    private var touching by mutableStateOf(false)

    /** Counts input on the page, so a moment waiting for quiet can start its wait again. */
    var activity by mutableIntStateOf(0)
        private set

    val quiet: Boolean
        get() = enabled && foreground && !scroll.isScrollInProgress && !touching

    /**
     * Watches the page's touches, clicks, wheel and keys, without taking any of them: it sees
     * pointer events first and leaves them unconsumed for the page.
     */
    val inputWatcher: Modifier =
        Modifier.pointerInput(Unit) {
                try {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val pressed = event.changes.any { it.pressed }
                            // A release counts too: it ends a touch.
                            if (pressed || touching || event.type == PointerEventType.Scroll) {
                                activity++
                            }
                            touching = pressed
                        }
                    }
                } finally {
                    touching = false
                    activity++
                }
            }
            .onPreviewKeyEvent {
                activity++
                false
            }

    fun update(enabled: Boolean, foreground: Boolean) {
        this.enabled = enabled
        this.foreground = foreground
    }
}

/**
 * The [PuffMomentPage] for a page that scrolls with [scroll]. Put its [PuffMomentPage.inputWatcher]
 * round the page and provide it as [LocalPuffMomentPage].
 */
@Composable
internal fun rememberPuffMomentPage(scroll: ScrollState): PuffMomentPage {
    val progress = koinInject<ProgressRepository>()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val page = remember(scroll) { PuffMomentPage(progress.puffPuffOn, scroll) }
    // The setting is read again whenever the page recomposes: it changes only in Settings, another
    // page, so it is fresh each time this page is shown.
    SideEffect {
        page.update(
            enabled = progress.puffPuffOn,
            foreground = lifecycle.isAtLeast(Lifecycle.State.RESUMED),
        )
    }
    return page
}

/**
 * After a moment, none for a while on any page, so Puff-Puff stays a surprise. Times are measured
 * from the start of the app's session.
 */
internal class PuffMomentCooldown {
    private var nextAllowed = Duration.ZERO

    /** How long from [now] until a moment may play. */
    fun remaining(now: Duration): Duration = (nextAllowed - now).coerceAtLeast(Duration.ZERO)

    /** Starts a moment at [now] if one may play, and the [cooldown] after it. */
    fun claim(now: Duration, cooldown: Duration): Boolean {
        if (now < nextAllowed) return false
        nextAllowed = now + cooldown
        return true
    }
}

/** The app's one cooldown, and the clock it is measured on. */
private object MomentSession {
    val cooldown = PuffMomentCooldown()
    private val start = TimeSource.Monotonic.markNow()

    fun now(): Duration = start.elapsedNow()
}

/**
 * A moment [length] long at one place on the [LocalPuffMomentPage]: how far into it Puff-Puff is,
 * or null when it is not playing. [key] is what the place shows (a lab, a progress value): a moment
 * starts afresh when it changes.
 *
 * It plays only while [playback] can (the place is on screen, the window has focus, motion is not
 * reduced) with the whole place in sight, [ready] (its picture is in place) and the page quiet. It
 * then waits a random quiet while; any input, or any of those changing, starts the wait again. Even
 * then it plays only by chance, after [awaitCue] (the place's own right moment, such as just before
 * the hero's LED lights, given up after [CUE_TIMEOUT]), outside the cooldown, and in its
 * [AnimationTurn], so never with another moment or a picture's idle animation.
 */
@Composable
internal fun rememberPuffMoment(
    key: Any,
    length: Duration,
    playback: Playback,
    ready: Boolean = true,
    awaitCue: suspend () -> Unit = {},
): Duration? {
    val page = LocalPuffMomentPage.current
    val posesLoaded = rememberIllustration(PUFF_POSES_FILE) != null
    val canPlay =
        page != null &&
            page.quiet &&
            playback.canPlay &&
            playback.fullyShown &&
            ready &&
            posesLoaded
    val cue by rememberUpdatedState(awaitCue)
    var elapsed by remember(key) { mutableStateOf<Duration?>(null) }
    LaunchedEffect(key, canPlay, page?.activity) {
        if (!canPlay) return@LaunchedEffect
        val cooldown = MomentSession.cooldown
        delay(
            maxOf(
                randomDuration(QUIET_SHORTEST, QUIET_LONGEST),
                cooldown.remaining(MomentSession.now()),
            )
        )
        if (Random.nextFloat() > PLAY_CHANCE) return@LaunchedEffect
        withTimeoutOrNull(CUE_TIMEOUT) { cue() } ?: return@LaunchedEffect
        AnimationTurn.take {
            val now = MomentSession.now()
            if (!cooldown.claim(now, randomDuration(COOLDOWN_SHORTEST, COOLDOWN_LONGEST))) {
                return@take
            }
            try {
                runFrames(length) { elapsed = it }
            } finally {
                elapsed = null
            }
        }
    }
    return if (canPlay) elapsed else null
}

/** A moment first waits this long, at random, with the page quiet. */
private val QUIET_SHORTEST = 15.seconds
private val QUIET_LONGEST = 30.seconds

/** The chance a moment plays once the page has been quiet long enough. */
private const val PLAY_CHANCE = .78f

/** How long a moment waits for its cue before giving up. */
private val CUE_TIMEOUT = 12.seconds

/** After a moment, none plays anywhere for a random while from this to that. */
private val COOLDOWN_SHORTEST = 60.seconds
private val COOLDOWN_LONGEST = 180.seconds
