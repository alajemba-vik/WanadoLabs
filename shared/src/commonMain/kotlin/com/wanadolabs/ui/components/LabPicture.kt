package com.wanadolabs.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import com.wanadolabs.data.pictureFrom
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * A made lab's picture (base64 text, as saved), decoded once and kept: lists of saved labs (My labs
 * in Lab Studio's drawer, Home, the Library) show it without decoding it again each time they open.
 * A picture not decoded yet is decoded after a moment, off the first frame, so a sheet or list
 * appears at once with the workshop's art and the picture fills in. Null when there is none.
 */
@Composable
fun rememberLabPicture(base64: String): ImageBitmap? {
    val known = DecodedPictures.get(base64)
    return produceState(known, base64) {
            if (value != null || base64.isBlank()) return@produceState
            delay(DECODE_AFTER)
            value =
                withContext(Dispatchers.Default) { pictureFrom(base64) }
                    ?.also { DecodedPictures.put(base64, it) }
        }
        .value
}

/** Long enough for a sheet's slide to finish before the first picture is decoded. */
private val DECODE_AFTER = 250.milliseconds

/** The pictures decoded so far, the oldest dropped past [KEPT]. Touched only on the main thread. */
private object DecodedPictures {
    private const val KEPT = 48
    private val pictures = LinkedHashMap<String, ImageBitmap>()

    fun get(base64: String): ImageBitmap? = if (base64.isBlank()) null else pictures[base64]

    fun put(base64: String, picture: ImageBitmap) {
        pictures[base64] = picture
        if (pictures.size > KEPT) pictures.remove(pictures.keys.first())
    }
}
