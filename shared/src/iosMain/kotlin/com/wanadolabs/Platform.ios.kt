package com.wanadolabs.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.wanadolabs.bundledBytes
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import platform.AVFAudio.AVAudioPlayer
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.posix.memcpy
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSURLSession
import platform.Foundation.dataTaskWithRequest
import platform.Foundation.setHTTPBody
import platform.Foundation.setHTTPMethod
import platform.Foundation.setValue
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.dataUsingEncoding
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// Written for iOS but never compiled or run. Build it from Xcode on a Mac and fix what the compiler reports.

private fun root(): String =
    (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String) + "/packs"

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toBytes(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

@OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

actual suspend fun cacheRead(path: String): ByteArray? = withContext(Dispatchers.Default) {
    NSData.dataWithContentsOfFile("${root()}/$path")?.toBytes()
}

@OptIn(ExperimentalForeignApi::class)
actual suspend fun cacheWrite(path: String, bytes: ByteArray) = withContext(Dispatchers.Default) {
    val full = "${root()}/$path"
    NSFileManager.defaultManager.createDirectoryAtPath(full.substringBeforeLast('/'), withIntermediateDirectories = true, attributes = null, error = null)
    bytes.toNSData().writeToFile(full, atomically = true)
    Unit
}

actual val cacheIsPersistent: Boolean = true

actual fun prefGet(key: String): String? = NSUserDefaults.standardUserDefaults.stringForKey(key)
actual fun prefSet(key: String, value: String) = NSUserDefaults.standardUserDefaults.setObject(value, forKey = key)

actual fun epochDay(): Long = (NSDate().timeIntervalSince1970 / 86_400.0).toLong()

actual fun decodeImage(bytes: ByteArray): ImageBitmap = Image.makeFromEncoded(bytes).toComposeImageBitmap()

private var continuityPlayer: AVAudioPlayer? = null

@OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
internal actual suspend fun playContinuityTone() {
    val player = continuityPlayer ?: AVAudioPlayer(
        data = bundledBytes("files/audio/continuity.wav").toNSData(), error = null
    ).also { continuityPlayer = it }
    player.currentTime = 0.0
    player.play()
}

actual suspend fun httpGet(url: String): ByteArray = withContext(Dispatchers.Default) {
    val u = NSURL.URLWithString(url) ?: throw IllegalArgumentException("Bad address: $url")
    NSData.dataWithContentsOfURL(u)?.toBytes() ?: throw IllegalStateException("Could not download $url")
}

@OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
actual suspend fun httpRequest(method: String, url: String, headers: Map<String, String>, body: String?): HttpResult =
    suspendCancellableCoroutine { cont ->
        val u = NSURL.URLWithString(url)
        if (u == null) { cont.resumeWithException(IllegalArgumentException("Bad address: $url")); return@suspendCancellableCoroutine }
        val request = NSMutableURLRequest.requestWithURL(u)
        request.setHTTPMethod(method)
        request.setTimeoutInterval(180.0)
        for ((k, v) in headers) request.setValue(v, forHTTPHeaderField = k)
        if (body != null) request.setHTTPBody(body.encodeToByteArray().toNSData())
        val task = NSURLSession.sharedSession.dataTaskWithRequest(request) { data, response, error ->
            if (error != null) cont.resumeWithException(IllegalStateException(error.localizedDescription))
            else cont.resume(HttpResult((response as? NSHTTPURLResponse)?.statusCode?.toInt() ?: 0, data?.toBytes()?.decodeToString() ?: ""))
        }
        cont.invokeOnCancellation { task.cancel() }
        task.resume()
    }

actual fun nowMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()
actual val isWeb: Boolean = false
