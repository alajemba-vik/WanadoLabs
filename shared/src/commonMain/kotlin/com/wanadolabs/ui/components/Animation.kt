package com.wanadolabs.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import com.wanadolabs.ui.theme.Motion

/**
 * Whether an illustration's animation may run: only while it is on screen and its window has focus,
 * and never when motion is reduced. Attach [tracker] to the animated element and key the
 * animation's effect on [canPlay].
 */
@Stable
internal class Playback(private val window: WindowInfo) {
    private var shown by mutableStateOf(false)

    val tracker: Modifier = Modifier.onGloballyPositioned {
        val bounds = it.boundsInWindow()
        shown = bounds.width > 0f && bounds.height > 0f
    }

    val canPlay: Boolean
        get() = shown && window.isWindowFocused && !Motion.reduced
}

@Composable
internal fun rememberPlayback(): Playback {
    val window = LocalWindowInfo.current
    return remember(window) { Playback(window) }
}

/** Eases [value], clamped to 0..1, in and out: slow at both ends. */
internal fun smoothstep(value: Float): Float =
    value.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
