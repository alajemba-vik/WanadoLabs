package com.wanadolabs.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlin.math.max
import kotlin.math.roundToInt
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/**
 * A file chooser for pictures. The browser shrinks the picture on a canvas and hands back base64
 * JPEG, so the full-size file never has to cross into the app.
 */
private fun choosePicture(maxSide: Int, done: (String) -> Unit): Unit =
    js(
        """{
    const input = document.createElement('input');
    input.type = 'file'; input.accept = 'image/*';
    input.onchange = () => {
        const file = input.files && input.files[0];
        if (!file) { done(''); return; }
        const reader = new FileReader();
        reader.onload = () => {
            const img = new Image();
            img.onload = () => {
                const scale = Math.min(1, maxSide / Math.max(img.width, img.height));
                const c = document.createElement('canvas');
                c.width = Math.max(1, Math.round(img.width * scale)); c.height = Math.max(1, Math.round(img.height * scale));
                c.getContext('2d').drawImage(img, 0, 0, c.width, c.height);
                done(c.toDataURL('image/jpeg', 0.82).split(',')[1] || '');
            };
            img.onerror = () => done('');
            img.src = reader.result;
        };
        reader.onerror = () => done('');
        reader.readAsDataURL(file);
    };
    input.click();
}"""
    )

@Composable
actual fun rememberPicturePicker(onPicked: (String?) -> Unit): () -> Unit {
    val done by rememberUpdatedState(onPicked)
    return remember { { choosePicture(LAB_PICTURE_SIDE) { done(it.ifEmpty { null }) } } }
}

actual fun shrinkPicture(bytes: ByteArray, maxSide: Int): String {
    val image = Image.makeFromEncoded(bytes)
    val scale = minOf(1f, maxSide.toFloat() / max(image.width, image.height))
    val w = (image.width * scale).roundToInt().coerceAtLeast(1)
    val h = (image.height * scale).roundToInt().coerceAtLeast(1)
    val surface = Surface.makeRasterN32Premul(w, h)
    surface.canvas.drawImageRect(image, Rect.makeWH(w.toFloat(), h.toFloat()))
    val data =
        surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 82)
            ?: throw IllegalArgumentException("Couldn't save the picture.")
    return base64Encode(data.bytes)
}
