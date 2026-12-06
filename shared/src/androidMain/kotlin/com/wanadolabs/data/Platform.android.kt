package com.wanadolabs.data

import android.content.Context
import java.io.File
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

actual val isWeb: Boolean = false

actual fun warnBeforeClosing(enabled: Boolean) = Unit

private val secureRandom = java.security.SecureRandom()

actual fun secureRandomBytes(size: Int): ByteArray = ByteArray(size).also(secureRandom::nextBytes)
