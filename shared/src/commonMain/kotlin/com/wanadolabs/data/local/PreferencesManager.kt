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
}
