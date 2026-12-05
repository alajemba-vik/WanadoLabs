package com.wanadolabs.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * A file chooser for pictures. The browser shrinks the picture on a canvas and hands back base64
 * JPEG, so the full-size file never has to cross into the app.
 */
private fun choosePicture(maxSide: Int, quality: Double, done: (String) -> Unit): Unit =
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
                done(c.toDataURL('image/jpeg', quality).split(',')[1] || '');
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
    return remember {
        {
            choosePicture(LAB_PICTURE_SIDE, LAB_PICTURE_JPEG_QUALITY / 100.0) {
                done(it.ifEmpty { null })
            }
        }
    }
}
