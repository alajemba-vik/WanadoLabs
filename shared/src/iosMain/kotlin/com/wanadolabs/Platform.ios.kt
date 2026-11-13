package com.wanadolabs.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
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

// Written for iOS but never compiled or run. Build it from Xcode on a Mac and fix what the compiler reports.

private fun root(): String =
    (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String) + "/packs"

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toBytes(): ByteArray {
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

actual suspend fun httpGet(url: String): ByteArray = withContext(Dispatchers.Default) {
    val u = NSURL.URLWithString(url) ?: throw IllegalArgumentException("Bad address: $url")
    NSData.dataWithContentsOfURL(u)?.toBytes() ?: throw IllegalStateException("Could not download $url")
}
