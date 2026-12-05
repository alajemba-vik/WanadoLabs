package com.wanadolabs.data

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The application context, for the platform code that needs one (files, preferences). MainActivity
 * sets it in onCreate, before Koin starts.
 */
object AndroidApp {
    lateinit var context: Context
}

private fun packFile(path: String) = File(AndroidApp.context.filesDir, "$PACK_CACHE_DIR/$path")

actual suspend fun packCacheRead(path: String): ByteArray? =
    withContext(Dispatchers.IO) { packFile(path).takeIf { it.isFile }?.readBytes() }

actual suspend fun packCacheWrite(path: String, bytes: ByteArray) =
    withContext(Dispatchers.IO) {
        val target = packFile(path)
        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.writeBytes(bytes)
            tmp.delete()
        }
    }

actual val packCacheIsPersistent: Boolean = true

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

actual val isWeb: Boolean = false
