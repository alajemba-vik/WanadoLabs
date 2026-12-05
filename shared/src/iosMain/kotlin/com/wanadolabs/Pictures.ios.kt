package com.wanadolabs.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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

/** Near-lossless: this JPEG is only a step on the way to the shrunk picture. */
private const val HEIC_TO_JPEG_QUALITY = 0.92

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
        val pickerDelegate = PickerDelegate { result ->
            delegate = null
            done(result)
        }
        delegate = pickerDelegate
        picker.delegate = pickerDelegate
        val top = topController()
        if (top == null) {
            delegate = null
            done(null)
            return
        }
        top.presentViewController(picker, animated = true, completion = null)
    }

    private fun topController(): UIViewController? {
        var controller = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (controller?.presentedViewController != null) controller =
            controller.presentedViewController
        return controller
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
                    val jpeg =
                        UIImageJPEGRepresentation(UIImage(data = raw), HEIC_TO_JPEG_QUALITY) ?: raw
                    shrinkPicture(jpeg.toBytes())
                }
                    .getOrNull()
            }
            dispatch_async(dispatch_get_main_queue()) { done(text) }
        }
    }
}
