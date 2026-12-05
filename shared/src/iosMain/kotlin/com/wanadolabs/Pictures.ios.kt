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
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIViewController
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@Composable
actual fun rememberPicturePicker(onPicked: (String?) -> Unit): () -> Unit {
    val done by rememberUpdatedState(onPicked)
    val holder = remember { PickerHolder() }
    return remember { { holder.present { done(it) } } }
}

/** Keeps the picker's delegate alive while Photos is open (UIKit holds delegates weakly). */
private class PickerHolder {
    private var delegate: PickerDelegate? = null

    fun present(done: (String?) -> Unit) {
        val config = PHPickerConfiguration()
        config.filter = PHPickerFilter.imagesFilter
        config.selectionLimit = 1
        val picker = PHPickerViewController(configuration = config)
        val d = PickerDelegate { result ->
            delegate = null
            done(result)
        }
        delegate = d
        picker.delegate = d
        val top = topController()
        if (top == null) {
            delegate = null
            done(null)
            return
        }
        top.presentViewController(picker, animated = true, completion = null)
    }

    private fun topController(): UIViewController? {
        var c = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (c?.presentedViewController != null) c = c.presentedViewController
        return c
    }
}

private class PickerDelegate(private val done: (String?) -> Unit) :
    NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val result =
            didFinishPicking.firstOrNull() as? PHPickerResult
                ?: run {
                    done(null)
                    return
                }
        // Photos are often HEIC, which the drawing library can't read: UIKit turns them into JPEG
        // first.
        result.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
            val text = data?.let { raw ->
                runCatching {
                    val jpeg = UIImageJPEGRepresentation(UIImage(data = raw), 0.92) ?: raw
                    shrinkPicture(jpeg.toBytes())
                }
                    .getOrNull()
            }
            dispatch_async(dispatch_get_main_queue()) { done(text) }
        }
    }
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
