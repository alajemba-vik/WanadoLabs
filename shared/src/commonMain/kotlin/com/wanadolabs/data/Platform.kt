package com.wanadolabs.data

/**
 * The few things each platform does its own way. Actual implementations are in androidMain, iosMain
 * and wasmJsMain.
 */
expect suspend fun cacheRead(path: String): ByteArray?

expect suspend fun cacheWrite(path: String, bytes: ByteArray)

/**
 * False where the cache does not survive a restart (the web build keeps packs in memory for the
 * session).
 */
expect val cacheIsPersistent: Boolean

/** Sounds once when the bench multimeter first detects continuity. */
internal expect suspend fun playContinuityTone()

/**
 * True in the browser build (where words like "this browser" apply, and a local Ollama can be
 * reached).
 */
expect val isWeb: Boolean
