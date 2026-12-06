package com.wanadolabs.data

/*
 * The few things each platform does its own way. Actual implementations are in androidMain,
 * iosMain and wasmJsMain.
 */

/** The folder, inside the app's own storage, that holds downloaded pack files. */
internal const val PACK_CACHE_DIR = "packs"

/** A downloaded pack file ([path] is relative to the pack cache), or null if it isn't saved. */
expect suspend fun packCacheRead(path: String): ByteArray?

/** Saves a downloaded pack file, replacing any older copy in one step where the platform can. */
expect suspend fun packCacheWrite(path: String, bytes: ByteArray)

/**
 * False where the pack cache does not survive a restart (the web build keeps packs in memory for
 * the session).
 */
expect val packCacheIsPersistent: Boolean

/**
 * True in the browser build (where words like "this browser" apply, and a local Ollama can be
 * reached).
 */
expect val isWeb: Boolean

/**
 * [size] bytes from the platform's cryptographically secure generator, for identifiers that must
 * not be guessed (invitation tokens, document ids).
 */
expect fun secureRandomBytes(size: Int): ByteArray

/**
 * While [enabled], closing or reloading the page asks first (the browser's own "Leave site?"
 * prompt), because unsaved work would be lost. Apps keep running in the background, so elsewhere it
 * does nothing.
 */
expect fun warnBeforeClosing(enabled: Boolean)
