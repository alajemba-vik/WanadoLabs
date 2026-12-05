package com.wanadolabs.ui

import com.wanadolabs.bundledBytes
import com.wanadolabs.data.toNSData
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioPlayer

private var continuityPlayer: AVAudioPlayer? = null

@OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
internal actual suspend fun playContinuityTone() {
    val player =
        continuityPlayer
            ?: AVAudioPlayer(
                    data = bundledBytes("files/audio/continuity.wav").toNSData(),
                    error = null,
                )
                .also { continuityPlayer = it }
    player.currentTime = 0.0
    player.play()
}
