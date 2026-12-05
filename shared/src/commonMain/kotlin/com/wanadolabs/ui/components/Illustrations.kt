package com.wanadolabs.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.wanadolabs.bundledBytes
import com.wanadolabs.data.decodeImage
import kotlinx.coroutines.CancellationException

/** The folder of bundled illustrations, under composeResources. */
private const val ILLUSTRATIONS = "files/illustrations/"

/**
 * Illustrations already decoded this session, by file name. Bounded by the fixed set of bundled
 * illustration files, so it never needs evicting.
 */
private val decoded = mutableMapOf<String, ImageBitmap>()

/**
 * The bundled illustration [file] (a path inside files/illustrations), decoded once and kept for
 * the rest of the session. Null until it has loaded.
 */
@Composable
internal fun rememberIllustration(file: String): ImageBitmap? {
    var image by remember(file) { mutableStateOf(decoded[file]) }
    LaunchedEffect(file) {
        if (image != null) return@LaunchedEffect
        try {
            image = decodeImage(bundledBytes(ILLUSTRATIONS + file)).also { decoded[file] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Every illustration is decoration whose meaning is also in words, so a file that
            // cannot be read leaves an empty space rather than an error.
        }
    }
    return image
}

/**
 * Reports whether the element has any area on screen, so an illustration's animation waits until it
 * can be seen.
 */
internal fun Modifier.onShown(shown: (Boolean) -> Unit): Modifier = onGloballyPositioned {
    val bounds = it.boundsInWindow()
    shown(bounds.width > 0f && bounds.height > 0f)
}

/** Eases [value], clamped to 0..1, in and out: slow at both ends. */
internal fun smoothstep(value: Float): Float =
    value.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
