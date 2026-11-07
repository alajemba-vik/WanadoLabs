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
/** Downloads a file. Throws if the request fails or the server does not answer 200. */
expect suspend fun httpGet(url: String): ByteArray
