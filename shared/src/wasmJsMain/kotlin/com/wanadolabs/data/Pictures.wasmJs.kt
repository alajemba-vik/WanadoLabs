package com.wanadolabs.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * A file chooser for pictures. The browser shrinks the picture on a canvas and hands back base64
 * JPEG, so the full-size file never has to cross into the app. The size follows the same rule as
 * [fitWithin].
 */
private fun choosePicture(
    maxSide: Int,
    quality: Double,
    done: (String) -> Unit,
): Unit =
    js(
        """{
    const input = document.createElement('input');
    input.type = 'file'; input.accept = 'image/*';
    input.onchange = () => {
        const file = input.files && input.files[0];
        if (!file) { done(''); return; }
        const reader = new FileReader();
        reader.onload = () => {
            const image = new Image();
            image.onload = () => {
                const scale = Math.min(1, maxSide / Math.max(image.width, image.height));
                const canvas = document.createElement('canvas');
                canvas.width = Math.max(1, Math.round(image.width * scale));
                canvas.height = Math.max(1, Math.round(image.height * scale));
                canvas.getContext('2d').drawImage(image, 0, 0, canvas.width, canvas.height);
                done(canvas.toDataURL('image/jpeg', quality).split(',')[1] || '');
            };
            image.onerror = () => done('');
            image.src = reader.result;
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
    return remember {
        {
            choosePicture(LAB_PICTURE_SIDE, LAB_PICTURE_JPEG_QUALITY / 100.0) {
                done(it.ifEmpty { null })
            }
        }
    }
}
