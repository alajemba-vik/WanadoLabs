package com.wanadolabs.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.wanadolabs.bundledBytes
import com.wanadolabs.data.decodeImage
import kotlinx.coroutines.CancellationException

/**
 * The pictures bundled with the app: each workshop's object, the onboarding scenes, the reward
 * badge and the Electronics hero's finished scene. [file] is the picture's path inside
 * files/illustrations. They are drawn, not live: the working circuits are on the bench.
 */
enum class Illustration(val file: String) {
    Circuit("circuit.png"),
    Computer("computer.png"),
    Meter("meter.png"),
    Badge("badge.png"),
    ElectronicsWorkshop("living-science/electronics-workshop.webp"),
    ElectronicsHeroScene("living-science/hero-sculptural-base.webp"),
}

/** The old name of [Illustration], until the lab and onboarding screens move to the new one. */
typealias WorkshopObject = Illustration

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
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Every illustration is decoration whose meaning is also in words, so a file that
            // cannot be read leaves an empty space rather than an error.
        }
    }
    return image
}

/** Where a picture of [content] size sits when fitted inside the canvas, centred. */
internal fun DrawScope.fitCentered(content: Size): Rect {
    val fit = minOf(size.width / content.width, size.height / content.height)
    val fitted = content * fit
    return Rect(
        Offset((size.width - fitted.width) / 2f, (size.height - fitted.height) / 2f),
        fitted,
    )
}
