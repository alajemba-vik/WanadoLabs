package com.wanadolabs.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import com.wanadolabs.ui.bench.shade
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/**
 * A workshop page's idle animations: now and then its picture does something small (see
 * [IdleAnimation]). Animations that never stop tire the eye on a page people read, so they are
 * rare: one at a time, picked at random but never the same twice in a row, the first a few seconds
 * after the picture has switched on and the rest after long random gaps.
 *
 * Pass it to [PoweredWorkshopArt], which plays them only while the picture is on screen and the
 * window has focus, and never with reduced motion; the card around the picture takes [cardTint].
 */
@Stable
class IdleMotion internal constructor() {
    private var playing by mutableStateOf<IdleAnimation?>(null)
    private var elapsed by mutableStateOf(Duration.ZERO)
    /** Kept across pauses, so coming back to the page does not repeat what just played. */
    private var lastPlayed: IdleAnimation? = null

    /** The picture now: what the playing animation shows, or the picture at rest. */
    internal val frame: IdleFrame
        get() = playing?.frameAt(elapsed) ?: IdleFrame.Rest

    /** Read through a derived state, so the card recomposes only while its tint really changes. */
    private val cardDim by derivedStateOf { frame.cardDim }

    /**
     * The card's [tint], darker while the LED that seemed to light it is out, and exactly [tint]
     * otherwise.
     */
    fun cardTint(tint: Color): Color =
        if (cardDim == 0f) tint else tint.shade(UNLIT_CARD_SHADE * cardDim)

    /**
     * Plays [choices] until cancelled. Cancelling (the picture leaves the screen, the window loses
     * focus, motion is reduced) puts the picture back at rest at once.
     */
    internal suspend fun run(choices: List<IdleAnimation>) {
        delay(FIRST_IDLE)
        while (true) {
            val next = choices.filter { it != lastPlayed }.ifEmpty { choices }.random()
            // Counted before it plays: one cut short by leaving the page still counts.
            lastPlayed = next
            play(next)
            delay(randomGap())
        }
    }

    /**
     * Plays [animation] to its end, or until cancelled, and leaves the picture at rest either way.
     */
    private suspend fun play(animation: IdleAnimation) {
        playing = animation
        try {
            val start = withFrameNanos { it }
            while (elapsed < animation.length) elapsed = (withFrameNanos { it } - start).nanoseconds
        } finally {
            playing = null
            elapsed = Duration.ZERO
        }
    }
}

/** A workshop page's [IdleMotion], one for each [key] (the workshop). */
@Composable fun rememberIdleMotion(key: Any): IdleMotion = remember(key) { IdleMotion() }

/** How long after the picture has switched on the first idle animation plays. */
private val FIRST_IDLE = 4.seconds

/** The quiet between two idle animations: a random length between these. */
private val IDLE_GAP_SHORTEST = 12.seconds
private val IDLE_GAP_LONGEST = 25.seconds

private fun randomGap(): Duration =
    IDLE_GAP_SHORTEST + (IDLE_GAP_LONGEST - IDLE_GAP_SHORTEST) * Random.nextDouble()

/** How much darker the card is with the LED out: enough to notice, not enough to read as gloom. */
private const val UNLIT_CARD_SHADE = .12f
