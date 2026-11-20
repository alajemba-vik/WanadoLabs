package com.wanadolabs.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.data.prefGet
import com.wanadolabs.data.prefSet

/**
 * The "Reduce motion" setting, readable from any composable and applied the moment it changes:
 * screens switch without sliding, the map's sparks stop, and Puff-Puff holds still.
 */
object Motion {
    var reduced by mutableStateOf(prefGet("settings.reduce-motion") == "1")
        private set

    fun reduce(on: Boolean) { reduced = on; prefSet("settings.reduce-motion", if (on) "1" else "0") }
}
