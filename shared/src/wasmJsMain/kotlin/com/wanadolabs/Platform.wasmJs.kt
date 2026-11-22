package com.wanadolabs.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.await
import org.jetbrains.skia.Image
import kotlin.js.Promise
import com.wanadolabs.core.json.toJson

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
// Headers travel as a JSON string because Kotlin/Wasm cannot hand a Map straight to JavaScript.
private fun fetchText(url: String, method: String, headersJson: String, body: String?): Promise<JsAny?> =
    js("fetch(url, { method: method, headers: JSON.parse(headersJson), body: body == null ? undefined : body }).then(function (r) { return r.text().then(function (t) { return { s: r.status, t: t }; }); })")
private fun resultStatus(r: JsAny): Int = js("r.s")
private fun resultText(r: JsAny): String = js("r.t")
private fun bytesOf(buffer: JsAny): JsAny = js("new Uint8Array(buffer)")
private fun lengthOf(array: JsAny): Int = js("array.length")
private fun byteAt(array: JsAny, i: Int): Int = js("array[i]")

actual fun prefGet(key: String): String? = try { lsGet(key) } catch (e: Throwable) { null }
actual fun prefSet(key: String, value: String) { try { lsSet(key, value) } catch (e: Throwable) {} }

actual fun epochDay(): Long = (dateNow() / 86_400_000.0).toLong()

actual fun decodeImage(bytes: ByteArray): ImageBitmap = Image.makeFromEncoded(bytes).toComposeImageBitmap()

private fun continuityTone(): Unit = js("""(() => {
    const Audio = window.AudioContext || window.webkitAudioContext;
    if (!Audio || !navigator.userActivation?.hasBeenActive) return;
    const context = new Audio();
    const tone = context.createOscillator();
    const volume = context.createGain();
    tone.frequency.value = 1900;
    tone.connect(volume).connect(context.destination);
    context.resume().then(() => {
        const t = context.currentTime;
        volume.gain.setValueAtTime(0, t);
        volume.gain.linearRampToValueAtTime(0.055, t + 0.008);
        volume.gain.linearRampToValueAtTime(0, t + 0.15);
        tone.onended = () => context.close();
        tone.start(t);
        tone.stop(t + 0.15);
    }, () => context.close());
})()""")

internal actual suspend fun playContinuityTone() = continuityTone()

actual suspend fun httpGet(url: String): ByteArray {
    val array = bytesOf(fetchBuffer(url).await<JsAny?>() ?: throw IllegalStateException("Empty response for $url"))
    return ByteArray(lengthOf(array)) { byteAt(array, it).toByte() }
}

actual suspend fun httpRequest(method: String, url: String, headers: Map<String, String>, body: String?): HttpResult {
    val headersJson = com.wanadolabs.core.json.toJ(headers).toJson()
    val r = try { fetchText(url, method, headersJson, body).await<JsAny?>() } catch (e: Throwable) {
        throw IllegalStateException("Could not reach ${url.substringAfter("//").substringBefore('/')}. Check your connection.")
    } ?: throw IllegalStateException("Empty response from $url")
    return HttpResult(resultStatus(r), resultText(r))
}

actual fun nowMillis(): Long = dateNow().toLong()
actual val isWeb: Boolean = true
