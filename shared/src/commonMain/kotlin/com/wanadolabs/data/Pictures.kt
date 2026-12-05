package com.wanadolabs.data

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * The longest side, in pixels, of a lab's picture. Small enough to keep with the lab, sharp enough
 * for its card.
 */
const val LAB_PICTURE_SIDE = 640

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

@OptIn(ExperimentalEncodingApi::class)
fun base64Encode(bytes: ByteArray): String = Base64.encode(bytes)

@OptIn(ExperimentalEncodingApi::class)
fun base64Decode(text: String): ByteArray = Base64.decode(text)

/** Decodes a PNG or JPEG file. Throws if the bytes aren't a picture. */
fun decodeImage(bytes: ByteArray): ImageBitmap = bytes.decodeToImageBitmap()

/** A lab picture stored as base64 JPEG, ready to draw, or null if it is missing or unreadable. */
fun pictureFrom(base64: String): ImageBitmap? =
    if (base64.isBlank()) null else runCatching { decodeImage(base64Decode(base64)) }.getOrNull()
