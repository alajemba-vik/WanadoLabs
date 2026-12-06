package com.wanadolabs.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.LinearOutSlowInEasing
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * What an idle animation changes in a workshop's picture at one moment. The defaults are the
 * picture at rest, which every idle animation starts from and returns to.
 */
internal data class IdleFrame(
    /** The LED's light against its usual glow: 1 is usual, above 1 brighter, 0 out. */
    val ledLight: Float = 1f,
    /** The burst of light as the LED blows, from 0 to 1. */
    val flash: Float = 0f,
    /** How far the wisp of smoke has risen, from 0 (not yet) to 1 (gone). */
    val smoke: Float = 0f,
    /** How far the workshop card has dimmed because the LED that lit it is out, from 0 to 1. */
    val cardDim: Float = 0f,
    /** How far the case fan has turned from where the picture shows it, in degrees. */
    val fanDegrees: Float = 0f,
    /** The processor's glow as it works, from 0 to 1. */
    val processorGlow: Float = 0f,
) {
    companion object {
        val Rest = IdleFrame()
    }
}

/**
 * A change that comes and goes: it builds up over [rise] and dies away over [fall], so it is 0
 * before and after and 1 in between.
 */
private class Pulse(
    private val rise: Span,
    private val fall: Span,
) {
    /** When it has died away. */
    val end: Duration
        get() = fall.end

    fun at(time: Duration): Float = rise.at(time) - fall.at(time)
}

/**
 * The short animations a workshop page's picture plays now and then (see [IdleMotion]). Each one
 * has its own timeline, measured from when it starts, and ends exactly at [IdleFrame.Rest] so the
 * picture never jumps when it finishes. Which picture plays which is [PowerOn.idleAnimations].
 */
internal enum class IdleAnimation {
    /** The LED glows a little brighter for a moment, then settles. */
    LedSwell {
        private val brightens = Span(Duration.ZERO, 1.4.seconds)
        private val settles = Span(1.7.seconds, 3.2.seconds)
        private val glow = Pulse(brightens, settles)
        private val peak = 1.3f
        override val length = settles.end

        override fun frameAt(time: Duration) =
            IdleFrame(ledLight = 1f + (peak - 1f) * glow.at(time))
    },

    /** The LED dims and relights twice, softly, like a signal. */
    LedBlink {
        private val firstBlink =
            Pulse(Span(Duration.ZERO, 0.4.seconds), Span(0.55.seconds, 1.seconds))
        private val secondBlink =
            Pulse(Span(1.3.seconds, 1.7.seconds), Span(1.85.seconds, 2.6.seconds))
        /** How far it dims: not quite out, so it reads as a blink rather than a fault. */
        private val dimmest = 0.25f
        override val length = secondBlink.end

        override fun frameAt(time: Duration) =
            IdleFrame(ledLight = 1f - (1f - dimmest) * (firstBlink.at(time) + secondBlink.at(time)))
    },

    /**
     * The LED brightens and brightens until it blows: a brief flash and a wisp of smoke, and it is
     * dark. The card, which its light was warming, dims with it. After a pause the LED comes back
     * on and the card's colour returns.
     */
    LedBlowOut {
        /** Brightening speeds up towards the end, as if the current kept climbing. */
        private val overdrives = Span(Duration.ZERO, 2.seconds, EaseIn)
        private val peak = 1.5f
        /** Hidden under the flash, so the light seems to go out at once. */
        private val goesOut = Span(overdrives.end, 2.4.seconds)
        /** The flash is at its brightest, and the smoke starts to rise. */
        private val blows = 2.1.seconds
        private val flash =
            Pulse(Span(1.95.seconds, blows, EaseOut), Span(blows, 2.7.seconds, EaseOut))
        private val smokeRises = Span(blows, 4.8.seconds, LinearOutSlowInEasing)
        private val cardDims = Span(2.05.seconds, 3.3.seconds)
        /** The LED and the card recover together, after the picture has sat dark for a while. */
        private val recovers = Span(6.6.seconds, 8.4.seconds)
        override val length = recovers.end

        override fun frameAt(time: Duration): IdleFrame {
            val overdriven = 1f + (peak - 1f) * overdrives.at(time)
            return IdleFrame(
                ledLight = overdriven * (1f - goesOut.at(time)) + recovers.at(time),
                flash = flash.at(time),
                smoke = smokeRises.at(time),
                cardDim = cardDims.at(time) - recovers.at(time),
            )
        }
    },

    /** The case fan turns exactly as it does when the computer switches on. */
    FanTurn {
        private val powersOn = Span(Duration.ZERO, POWER_ON, POWER_ON_EASING)
        override val length = powersOn.end

        override fun frameAt(time: Duration) =
            IdleFrame(fanDegrees = powerOnFanDegrees(powersOn.at(time)))
    },

    /** The case fan spins up, runs for a moment and takes longer to wind down than to start. */
    FanRunsUp {
        /** Gathers speed, then winds down over most of the run. */
        private val windsDown = CubicBezierEasing(.55f, 0f, .2f, 1f)
        private val runs = Span(Duration.ZERO, 4.5.seconds, windsDown)
        private val turns = 5
        override val length = runs.end

        override fun frameAt(time: Duration) =
            IdleFrame(fanDegrees = FULL_TURN * turns * runs.at(time))
    },

    /** The processor glows softly twice, as if it were busy for a moment. */
    ProcessorPulse {
        private val firstBeat =
            Pulse(Span(Duration.ZERO, 0.6.seconds), Span(0.7.seconds, 1.4.seconds))
        private val secondBeat =
            Pulse(Span(1.5.seconds, 2.1.seconds), Span(2.2.seconds, 3.2.seconds))
        override val length = secondBeat.end

        override fun frameAt(time: Duration) =
            IdleFrame(processorGlow = firstBeat.at(time) + secondBeat.at(time))
    };

    /** How long it plays. */
    abstract val length: Duration

    /** The picture [time] after it started. */
    abstract fun frameAt(time: Duration): IdleFrame
}
