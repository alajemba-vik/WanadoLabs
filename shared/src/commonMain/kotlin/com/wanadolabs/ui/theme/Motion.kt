package com.wanadolabs.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.data.local.PreferencesManager
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * The "Reduce motion" setting, readable from any composable and applied the moment it changes:
 * screens switch without sliding, and Puff-Puff uses still poses.
 */
object Motion : KoinComponent {
    private val prefs: PreferencesManager by inject()
    var reduced by mutableStateOf(prefs.getString("settings.reduce-motion") == "1")
        private set

    fun reduce(on: Boolean) {
        reduced = on
        prefs.putString("settings.reduce-motion", if (on) "1" else "0")
    }
}
