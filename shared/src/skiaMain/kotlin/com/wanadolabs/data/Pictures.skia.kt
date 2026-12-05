package com.wanadolabs.data

import kotlin.io.encoding.Base64
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

actual fun shrinkPicture(bytes: ByteArray, maxSide: Int): String {
    val image = Image.makeFromEncoded(bytes)
    val size = fitWithin(image.width, image.height, maxSide)
    val surface = Surface.makeRasterN32Premul(size.width, size.height)
    surface.canvas.drawImageRect(image, Rect.makeWH(size.width.toFloat(), size.height.toFloat()))
    val data =
        surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, LAB_PICTURE_JPEG_QUALITY)
            ?: throw IllegalArgumentException("Couldn't save the picture.")
    return Base64.encode(data.bytes)
}
