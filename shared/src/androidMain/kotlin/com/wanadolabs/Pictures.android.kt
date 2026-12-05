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
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
actual fun rememberPicturePicker(onPicked: (String?) -> Unit): () -> Unit {
    val context = LocalContext.current
    val done by rememberUpdatedState(onPicked)
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            done(
                uri?.let { u ->
                    runCatching {
                        context.contentResolver.openInputStream(u)!!.use {
                            shrinkPicture(it.readBytes())
                        }
                    }
                        .getOrNull()
                }
            )
        }
    return {
        launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}

actual fun shrinkPicture(bytes: ByteArray, maxSide: Int): String {
    val full =
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: throw IllegalArgumentException("That file isn't a picture.")
    val scale = minOf(1f, maxSide.toFloat() / max(full.width, full.height))
    val small =
        Bitmap.createScaledBitmap(
            full,
            (full.width * scale).roundToInt().coerceAtLeast(1),
            (full.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
    val out = ByteArrayOutputStream()
    small.compress(Bitmap.CompressFormat.JPEG, 82, out)
    return base64Encode(out.toByteArray())
}
