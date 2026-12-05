package com.wanadolabs.data

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import kotlin.io.encoding.Base64
import kotlin.math.max
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * The longest side, in pixels, of a lab's picture. Small enough to keep with the lab, sharp enough
 * for its card.
 */
const val LAB_PICTURE_SIDE = 640

/** JPEG quality (0 to 100) for a lab's picture: small files with no visible blocks. */
internal const val LAB_PICTURE_JPEG_QUALITY = 82

/**
 * Opens the device's own photo picker (Photos on iOS, the system picker on Android, a file chooser
 * on the web). The chosen picture comes back already shrunk to a JPEG, as base64 text, or null if
 * none was chosen.
 */
@Composable expect fun rememberPicturePicker(onPicked: (String?) -> Unit): () -> Unit

/**
 * Shrinks a picture (PNG or JPEG bytes) so its longer side is at most [maxSide], and returns it as
 * base64 JPEG.
 */
expect fun shrinkPicture(bytes: ByteArray, maxSide: Int = LAB_PICTURE_SIDE): String

/** The size of a [width] by [height] picture shrunk so its longer side is at most [maxSide]. */
internal fun fitWithin(width: Int, height: Int, maxSide: Int): IntSize {
    val scale = minOf(1f, maxSide.toFloat() / max(width, height))
    return IntSize(
        (width * scale).roundToInt().coerceAtLeast(1),
        (height * scale).roundToInt().coerceAtLeast(1),
    )
}

/** Decodes a PNG or JPEG file. Throws if the bytes aren't a picture. */
fun decodeImage(bytes: ByteArray): ImageBitmap = bytes.decodeToImageBitmap()

/** A lab picture stored as base64 JPEG, ready to draw, or null if it is missing or unreadable. */
fun pictureFrom(base64: String): ImageBitmap? =
    if (base64.isBlank()) null else runCatching { decodeImage(Base64.decode(base64)) }.getOrNull()
