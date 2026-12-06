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
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * The pictures bundled with the app: each workshop's object, the welcome pages' circuit and meter,
 * and each workshop's reward badge. [file] is the picture's path inside files/illustrations. They
 * are drawn, not live: the working circuits are on the bench. (Home's Electronics hero loads its
 * own layers; see ElectronicsHero.)
 */
enum class Illustration(val file: String) {
    Circuit("circuit.png"),
    Computer("computer.png"),
    Meter("meter.png"),
    Badge("badge.png"),
    HardwareBadge("hardware-badge.png"),
    SafetyBadge("safety-badge.png"),
    SafetyGoggles("safety-goggles.png"),
    SafetyWristStrap("safety-wrist-strap.png"),
    SafetyElectronics("safety-electronics.png"),
    SafetyHardware("safety-hardware.png"),
    ElectronicsWorkshop("electronics-workshop.webp"),
    LibraryCreated("library-created.png"),
    LibrarySaved("library-saved.png"),
    Challenge("challenge-trophy.png"),
    League("league-banner.png"),
    Community("community-globe.png");

    /** The name lab files use for this picture: its file name without the extension. */
    val id: String
        get() = file.substringBeforeLast('.')

    companion object {
        /** The picture a lab file names as [id] ("safety-goggles"), or null for none it knows. */
        fun byId(id: String?): Illustration? = entries.firstOrNull { it.id == id }
    }
}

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
            image =
                bundledBytes(ILLUSTRATIONS + file).decodeToImageBitmap().also { decoded[file] = it }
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
internal fun DrawScope.fitCentered(content: Size): Rect = fitCentered(content, size)

/** Where a picture of [content] size sits when fitted inside a [box] of this size, centred. */
internal fun fitCentered(content: Size, box: Size): Rect {
    val fit = minOf(box.width / content.width, box.height / content.height)
    val fitted = content * fit
    return Rect(Offset((box.width - fitted.width) / 2f, (box.height - fitted.height) / 2f), fitted)
}
