package com.wanadolabs.data

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Set once from MainActivity.onCreate: AndroidApp.context = applicationContext */
object AndroidApp {
    lateinit var context: Context
}

private fun file(path: String) = File(AndroidApp.context.filesDir, "packs/$path")

actual suspend fun cacheRead(path: String): ByteArray? =
    withContext(Dispatchers.IO) { file(path).takeIf { it.isFile }?.readBytes() }

actual suspend fun cacheWrite(path: String, bytes: ByteArray) =
    withContext(Dispatchers.IO) {
        val target = file(path)
        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.writeBytes(bytes)
            tmp.delete()
        }
    }

actual val cacheIsPersistent: Boolean = true

private val continuityTone by lazy {
    runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 24) }.getOrNull()
}

internal actual suspend fun playContinuityTone() {
    continuityTone?.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
}

actual val isWeb: Boolean = false
