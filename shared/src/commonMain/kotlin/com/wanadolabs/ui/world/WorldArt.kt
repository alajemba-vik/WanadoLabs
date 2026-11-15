package com.wanadolabs.ui.world

import androidx.compose.ui.graphics.ImageBitmap
import com.wanadolabs.bundledBytes
import com.wanadolabs.data.decodeImage

/** Shared authored game art. Screens can gracefully retain their vector fallback while an asset loads. */
object WorldArt {
    private val cache = HashMap<String, ImageBitmap?>()

    suspend fun load(path: String): ImageBitmap? {
        if (path in cache) return cache[path]
        val image = try { decodeImage(bundledBytes("files/world/$path")) } catch (_: Exception) { null }
        cache[path] = image
        return image
    }
}
