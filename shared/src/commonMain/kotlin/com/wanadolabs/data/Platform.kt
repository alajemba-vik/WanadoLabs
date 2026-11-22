package com.wanadolabs.data

import androidx.compose.ui.graphics.ImageBitmap

/** The few things each platform does its own way. Actual implementations are in androidMain and wasmJsMain. */
expect suspend fun cacheRead(path: String): ByteArray?
expect suspend fun cacheWrite(path: String, bytes: ByteArray)
/** False where the cache does not survive a restart (the web build keeps packs in memory for the session). */
expect val cacheIsPersistent: Boolean
expect fun prefGet(key: String): String?
expect fun prefSet(key: String, value: String)
/** Whole days since 1 January 1970, used for the daily streak. */
expect fun epochDay(): Long
expect fun decodeImage(bytes: ByteArray): ImageBitmap
/** Sounds once when the bench multimeter first detects continuity. */
internal expect suspend fun playContinuityTone()
/** Downloads a file. Throws if the request fails or the server does not answer 200. */
expect suspend fun httpGet(url: String): ByteArray

/** The answer to [httpRequest]: the status code and the body as text. Never thrown for a non-200 status. */
class HttpResult(val status: Int, val body: String) {
    val ok: Boolean get() = status in 200..299
}

/**
 * A request that sends data (sign-in, saving a lab, asking an AI). Unlike [httpGet] it returns error
 * statuses instead of throwing, because those services explain what went wrong in the body.
 * Throws only when the server cannot be reached.
 */
expect suspend fun httpRequest(method: String, url: String, headers: Map<String, String>, body: String?): HttpResult

/** Milliseconds since 1 January 1970. */
expect fun nowMillis(): Long

/** True in the browser build. Lab Studio is only offered there: writing a lab needs a keyboard and room. */
expect val isWeb: Boolean
