package com.wanadolabs.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream
import kotlin.io.encoding.Base64

@Composable
actual fun rememberPicturePicker(onPicked: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val done by rememberUpdatedState(onPicked)
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            // A picture that can't be opened or read counts as none chosen, as on the other
            // platforms.
            val picture = uri?.let { chosen ->
                runCatching {
                    context.contentResolver.openInputStream(chosen)?.use {
                        shrinkPicture(it.readBytes())
                    }
                }
                    .getOrNull()
            }
            done(picture)
        }
    return {
        launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}

actual fun shrinkPicture(bytes: ByteArray, maxSide: Int): String {
    val full =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalArgumentException("That file isn't a picture.")
    val size = fitWithin(full.width, full.height, maxSide)
    val small = Bitmap.createScaledBitmap(full, size.width, size.height, true)
    val out = ByteArrayOutputStream()
    small.compress(Bitmap.CompressFormat.JPEG, LAB_PICTURE_JPEG_QUALITY, out)
    return Base64.encode(out.toByteArray())
}
