package com.wanadolabs.data

// The web build keeps downloaded packs in memory for the session and leans on the browser's HTTP
// cache. Replacing this with Cache Storage or IndexedDB would make packs survive a reload offline.
private val packFiles = HashMap<String, ByteArray>()

actual suspend fun packCacheRead(path: String): ByteArray? = packFiles[path]

actual suspend fun packCacheWrite(path: String, bytes: ByteArray) {
    packFiles[path] = bytes
}

actual val packCacheIsPersistent: Boolean = false

// In Kotlin/Wasm, js("...") must be the whole body of a top-level function.
private fun continuityTone(): Unit =
    js(
        """(() => {
    const Audio = window.AudioContext || window.webkitAudioContext;
    if (!Audio || !navigator.userActivation?.hasBeenActive) return;
    const context = new Audio();
    const tone = context.createOscillator();
    const volume = context.createGain();
    tone.frequency.value = 1900;
    tone.connect(volume).connect(context.destination);
    context.resume().then(() => {
        const t = context.currentTime;
        volume.gain.setValueAtTime(0, t);
        volume.gain.linearRampToValueAtTime(0.055, t + 0.008);
        volume.gain.linearRampToValueAtTime(0, t + 0.15);
        tone.onended = () => context.close();
        tone.start(t);
        tone.stop(t + 0.15);
    }, () => context.close());
})()"""
    )

internal actual suspend fun playContinuityTone() = continuityTone()

actual val isWeb: Boolean = true
