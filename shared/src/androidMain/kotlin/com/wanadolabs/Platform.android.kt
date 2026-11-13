package com.wanadolabs.data

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Set once from MainActivity.onCreate: AndroidApp.context = applicationContext */
object AndroidApp {
    lateinit var context: Context
}

private fun file(path: String) = File(AndroidApp.context.filesDir, "packs/$path")

actual suspend fun cacheRead(path: String): ByteArray? = withContext(Dispatchers.IO) { file(path).takeIf { it.isFile }?.readBytes() }

actual suspend fun cacheWrite(path: String, bytes: ByteArray) = withContext(Dispatchers.IO) {
    val target = file(path)
    target.parentFile?.mkdirs()
    val tmp = File(target.path + ".tmp")
    tmp.writeBytes(bytes)
    if (!tmp.renameTo(target)) { target.writeBytes(bytes); tmp.delete() }
}

actual val cacheIsPersistent: Boolean = true

private fun prefs() = AndroidApp.context.getSharedPreferences("wanadolabs", Context.MODE_PRIVATE)
actual fun prefGet(key: String): String? = prefs().getString(key, null)
actual fun prefSet(key: String, value: String) { prefs().edit().putString(key, value).apply() }

actual fun epochDay(): Long = System.currentTimeMillis() / 86_400_000L

actual fun decodeImage(bytes: ByteArray): ImageBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap()

actual suspend fun httpGet(url: String): ByteArray = withContext(Dispatchers.IO) {
    val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
    c.connectTimeout = 8000; c.readTimeout = 15000
    try {
        if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode} for $url")
        c.inputStream.use { it.readBytes() }
    } finally { c.disconnect() }
}
