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

/** [size] bytes from the browser's `crypto.getRandomValues`, as hexadecimal text. */
private fun secureRandomHex(size: Int): String =
    js(
        """Array.from(crypto.getRandomValues(new Uint8Array(size)),
            (b) => b.toString(16).padStart(2, '0')).join('')"""
    )

actual fun secureRandomBytes(size: Int): ByteArray =
    secureRandomHex(size).chunked(2).map { it.toInt(16).toByte() }.toByteArray()

actual fun warnBeforeClosing(enabled: Boolean) = setBeforeUnload(enabled)

/** Sets or clears the page's `beforeunload` handler, which makes the browser ask before leaving. */
private fun setBeforeUnload(enabled: Boolean): Unit =
    js(
        """{ window.onbeforeunload = enabled
            ? (e) => { e.preventDefault(); e.returnValue = ''; return ''; }
            : null; }"""
    )
