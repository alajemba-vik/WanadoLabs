package com.wanadolabs.ui

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit

/** A meter's high beep. */
private const val TONE_FREQUENCY_HZ = 1900

/** Quiet enough to sit under the lab's other sounds (Web Audio gain is 0 to 1). */
private const val TONE_VOLUME = 0.055

/** A short fade in, so the tone starts without a click. */
private val TONE_FADE_IN = 8.milliseconds

/**
 * Plays a sine tone with Web Audio. A browser only allows sound after the person has interacted
 * with the page, so before that it stays silent. In Kotlin/Wasm, js("…") must be the whole body of
 * a top-level function.
 */
private fun beep(
    frequencyHz: Int,
    volume: Double,
    fadeInSeconds: Double,
    seconds: Double,
): Unit =
    js(
        """{
    const Audio = window.AudioContext || window.webkitAudioContext;
    if (!Audio || !navigator.userActivation?.hasBeenActive) return;
    const context = new Audio();
    const tone = context.createOscillator();
    const gain = context.createGain();
    tone.frequency.value = frequencyHz;
    tone.connect(gain).connect(context.destination);
    context.resume().then(() => {
        const start = context.currentTime;
        gain.gain.setValueAtTime(0, start);
        gain.gain.linearRampToValueAtTime(volume, start + fadeInSeconds);
        gain.gain.linearRampToValueAtTime(0, start + seconds);
        tone.onended = () => context.close();
        tone.start(start);
        tone.stop(start + seconds);
    }, () => context.close());
}"""
    )

internal actual suspend fun playContinuityTone() =
    beep(
        TONE_FREQUENCY_HZ,
        TONE_VOLUME,
        TONE_FADE_IN.toDouble(DurationUnit.SECONDS),
        CONTINUITY_TONE_LENGTH.toDouble(DurationUnit.SECONDS),
    )
