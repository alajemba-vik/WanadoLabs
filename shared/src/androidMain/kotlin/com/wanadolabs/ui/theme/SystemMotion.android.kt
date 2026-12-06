package com.wanadolabs.ui.theme

import android.provider.Settings
import com.wanadolabs.data.AndroidApp

/** "Remove animations" in the accessibility settings sets the animator's duration scale to 0. */
internal actual fun systemReducesMotion(): Boolean = runCatching {
    Settings.Global.getFloat(
        AndroidApp.context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
}
    .getOrDefault(false)
