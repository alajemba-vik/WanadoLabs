package com.wanadolabs.data.local

import com.russhwolf.settings.Settings

/**
 * Small values kept on the device: progress, settings, the signed-in account, the workspace layout.
 * Each platform backs [settings] with its own store (SharedPreferences, NSUserDefaults,
 * localStorage), wired in that platform's Koin module.
 */
class PreferencesManager(private val settings: Settings) {
    fun getString(key: String): String? = settings.getStringOrNull(key)

    fun putString(key: String, value: String) = settings.putString(key, value)

    /**
     * A yes-or-no setting, or null when it was never set. Flags are stored as the text "1" or "0"
     * rather than with the store's own booleans: that is how devices already saved them, and
     * Android's store refuses to read a saved text as a boolean.
     */
    fun getFlag(key: String): Boolean? = getString(key)?.let { it == FLAG_ON }

    fun putFlag(key: String, value: Boolean) = putString(key, if (value) FLAG_ON else FLAG_OFF)

    /**
     * Whether a one-time moment (a hint, a coach tip) was already shown. It is a flag; the old
     * welcome and the rotate hint used to store the text "seen", which still reads as shown.
     */
    fun hasSeen(key: String): Boolean = getFlag(key) == true || getString(key) == LEGACY_SEEN

    fun markSeen(key: String) = putFlag(key, true)

    /** Every key kept. */
    fun keys(): Set<String> = settings.keys

    /** Removes every value whose key [matches]. */
    fun removeAll(matches: (String) -> Boolean) =
        settings.keys.filter(matches).forEach(settings::remove)

    private companion object {
        const val LEGACY_SEEN = "seen"
        const val FLAG_ON = "1"
        const val FLAG_OFF = "0"
    }
}
