package com.wanadolabs.data

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.Security.SecRandomCopyBytes
import platform.Security.errSecSuccess
import platform.Security.kSecRandomDefault
import platform.posix.memcpy

/** The pack cache, in the app's Application Support folder. */
private fun packCacheRoot(): String =
    (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true)
        .first() as String) + "/" + PACK_CACHE_DIR

@OptIn(ExperimentalForeignApi::class)
internal fun NSData.toBytes(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

@OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
internal fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData()
    else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

actual suspend fun packCacheRead(path: String): ByteArray? =
    withContext(Dispatchers.Default) {
        NSData.dataWithContentsOfFile("${packCacheRoot()}/$path")?.toBytes()
    }

@OptIn(ExperimentalForeignApi::class)
actual suspend fun packCacheWrite(path: String, bytes: ByteArray) =
    withContext(Dispatchers.Default) {
        val full = "${packCacheRoot()}/$path"
        NSFileManager.defaultManager.createDirectoryAtPath(
            full.substringBeforeLast('/'),
            withIntermediateDirectories = true,
            attributes = null,
            error = null,
        )
        // Like the other platforms, a file that can't be saved fails the download.
        check(bytes.toNSData().writeToFile(full, atomically = true)) { "Could not save $path" }
    }

actual val packCacheIsPersistent: Boolean = true

actual val isWeb: Boolean = false

actual fun warnBeforeClosing(enabled: Boolean) = Unit

@OptIn(ExperimentalForeignApi::class)
actual fun secureRandomBytes(size: Int): ByteArray {
    val bytes = ByteArray(size)
    if (size == 0) return bytes
    val status = bytes.usePinned {
        SecRandomCopyBytes(kSecRandomDefault, size.toULong(), it.addressOf(0))
    }
    check(status == errSecSuccess) { "The secure random generator failed ($status)" }
    return bytes
}
