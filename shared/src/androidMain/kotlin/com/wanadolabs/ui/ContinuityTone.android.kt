package com.wanadolabs.ui

import android.media.AudioManager
import android.media.ToneGenerator
import kotlin.time.Duration.Companion.milliseconds

/** Quiet enough to sit under the lab's other sounds (ToneGenerator volume is 0 to 100). */
private const val TONE_VOLUME = 24
private val TONE_LENGTH = 150.milliseconds

// Some devices refuse a ToneGenerator (no audio focus, emulator without audio): then no beep.
private val continuityTone by lazy {
    runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, TONE_VOLUME) }.getOrNull()
}

internal actual suspend fun playContinuityTone() {
    continuityTone?.startTone(
        ToneGenerator.TONE_PROP_BEEP,
        TONE_LENGTH.inWholeMilliseconds.toInt(),
    )
}
