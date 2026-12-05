package com.wanadolabs.data

// The web build keeps downloaded packs in memory for the session and leans on the browser's HTTP
// cache. Replacing this with Cache Storage or IndexedDB would make packs survive a reload offline.
private val packFiles = HashMap<String, ByteArray>()

actual suspend fun packCacheRead(path: String): ByteArray? = packFiles[path]

actual suspend fun packCacheWrite(path: String, bytes: ByteArray) {
    packFiles[path] = bytes
}

actual val packCacheIsPersistent: Boolean = false

actual val isWeb: Boolean = true
