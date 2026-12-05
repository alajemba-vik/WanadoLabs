package com.wanadolabs.ui

import kotlin.time.Duration.Companion.milliseconds

/**
 * Sounds once when the bench multimeter first detects continuity, as a real meter beeps. Each
 * platform makes the beep its own way (ContinuityTone.android/ios/wasmJs).
 */
internal expect suspend fun playContinuityTone()

/** How long the beep lasts where the app makes it itself (iOS plays a recorded one). */
internal val CONTINUITY_TONE_LENGTH = 150.milliseconds
