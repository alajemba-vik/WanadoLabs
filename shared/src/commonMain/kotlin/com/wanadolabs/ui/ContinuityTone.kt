package com.wanadolabs.ui

/**
 * Sounds once when the bench multimeter first detects continuity, as a real meter beeps. Each
 * platform makes the beep its own way (ContinuityTone.android/ios/wasm).
 */
internal expect suspend fun playContinuityTone()
