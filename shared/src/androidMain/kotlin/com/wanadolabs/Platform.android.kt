package com.wanadolabs.data

import android.content.Context
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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

actual fun epochDay(): Long = System.currentTimeMillis() / 86_400_000L

actual fun decodeImage(bytes: ByteArray): ImageBitmap =
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap()

private val continuityTone by lazy {
    runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 24) }.getOrNull()
}

internal actual suspend fun playContinuityTone() {
    continuityTone?.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
}

actual suspend fun httpGet(url: String): ByteArray =
    withContext(Dispatchers.IO) {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 15000
        try {
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode} for $url")
            c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }

actual suspend fun httpRequest(
    method: String,
    url: String,
    headers: Map<String, String>,
    body: String?,
): HttpResult =
    withContext(Dispatchers.IO) {
        val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 180_000 // an AI answer can take a couple of minutes
        // HttpURLConnection has no PATCH; Google's APIs accept the standard override header
        // instead.
        if (method == "PATCH") {
            c.requestMethod = "POST"
            c.setRequestProperty("X-HTTP-Method-Override", "PATCH")
        } else c.requestMethod = method
        for ((k, v) in headers) c.setRequestProperty(k, v)
        try {
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.encodeToByteArray()) }
            }
            val status = c.responseCode
            val text =
                (if (status in 200..299) c.inputStream else c.errorStream)?.use {
                    it.readBytes().decodeToString()
                } ?: ""
            HttpResult(status, text)
        } finally {
            c.disconnect()
        }
    }

actual fun nowMillis(): Long = System.currentTimeMillis()

actual val isWeb: Boolean = false
