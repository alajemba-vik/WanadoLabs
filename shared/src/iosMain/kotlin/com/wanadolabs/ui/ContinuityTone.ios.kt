package com.wanadolabs.ui

import com.wanadolabs.bundledBytes
import com.wanadolabs.data.toNSData
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioPlayer

/** A recorded meter beep: iOS has no simple tone generator. */
private const val CONTINUITY_SOUND = "files/audio/continuity.wav"

/** Made on the first beep and kept, so later beeps start at once. */
private var continuityPlayer: AVAudioPlayer? = null

@OptIn(ExperimentalForeignApi::class)
internal actual suspend fun playContinuityTone() {
    val player =
        continuityPlayer
            ?: AVAudioPlayer(data = bundledBytes(CONTINUITY_SOUND).toNSData(), error = null).also {
                continuityPlayer = it
            }
    player.currentTime = 0.0
    player.play()
}
