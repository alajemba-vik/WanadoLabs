package com.wanadolabs.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.await
import org.jetbrains.skia.Image
import kotlin.js.Promise

// The web build keeps downloaded packs in memory for the session and leans on the browser's HTTP cache.
// Replacing this with Cache Storage or IndexedDB would make packs survive a reload while offline.
private val memory = HashMap<String, ByteArray>()

actual suspend fun cacheRead(path: String): ByteArray? = memory[path]
actual suspend fun cacheWrite(path: String, bytes: ByteArray) { memory[path] = bytes }
actual val cacheIsPersistent: Boolean = false

// Small JavaScript bridges. In Kotlin/Wasm, js("...") must be the whole body of a top-level function.
private fun lsGet(key: String): String? = js("window.localStorage.getItem(key)")
private fun lsSet(key: String, value: String): Unit = js("window.localStorage.setItem(key, value)")
private fun dateNow(): Double = js("Date.now()")
private fun fetchBuffer(url: String): Promise<JsAny?> =
    js("fetch(url).then(function (r) { if (!r.ok) throw new Error('HTTP ' + r.status + ' for ' + url); return r.arrayBuffer(); })")
private fun bytesOf(buffer: JsAny): JsAny = js("new Uint8Array(buffer)")
private fun lengthOf(array: JsAny): Int = js("array.length")
private fun byteAt(array: JsAny, i: Int): Int = js("array[i]")

actual fun prefGet(key: String): String? = try { lsGet(key) } catch (e: Throwable) { null }
actual fun prefSet(key: String, value: String) { try { lsSet(key, value) } catch (e: Throwable) {} }

actual fun epochDay(): Long = (dateNow() / 86_400_000.0).toLong()

actual fun decodeImage(bytes: ByteArray): ImageBitmap = Image.makeFromEncoded(bytes).toComposeImageBitmap()

actual suspend fun httpGet(url: String): ByteArray {
    val array = bytesOf(fetchBuffer(url).await<JsAny?>() ?: throw IllegalStateException("Empty response for $url"))
    return ByteArray(lengthOf(array)) { byteAt(array, it).toByte() }
}
