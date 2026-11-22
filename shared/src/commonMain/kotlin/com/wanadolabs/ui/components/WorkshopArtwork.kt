package com.wanadolabs.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import com.wanadolabs.bundledBytes
import com.wanadolabs.data.decodeImage
import kotlinx.coroutines.CancellationException

/**
 * Purpose-made editorial art for the product surfaces. This deliberately sits apart from the
 * interactive bench renderer: a welcome surface can be warm and tactile without pretending to be
 * a live circuit diagram.
 */
enum class WorkshopObject(val file: String) {
    Circuit("electronics_hero_v1.png"),
    Computer("computer.png"),
    Meter("meter.png"),
    Badge("badge.png")
}

enum class BenchLook(val nameForDisplay: String, val objectArt: WorkshopObject, val tint: Color) {
    Electronics("Electronics", WorkshopObject.Circuit, Color(0xFFF6E8CA)),
    Computer("Build a PC", WorkshopObject.Computer, Color(0xFFDFEDE7));

    companion object {
        fun forField(id: String): BenchLook = if (id == "hardware") Computer else Electronics
    }
}

@Composable
fun WorkshopArt(
    art: WorkshopObject,
    modifier: Modifier = Modifier,
    description: String? = null
) {
    var image by remember(art) { mutableStateOf(artCache[art]) }
    LaunchedEffect(art) {
        if (image == null) {
            try {
                image = decodeImage(bundledBytes("files/illustrations/${art.file}"))
                image?.let { artCache[art] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The headings and controls remain available if decorative art cannot load.
            }
        }
    }
    Box(modifier) {
        image?.let { Image(it, description, Modifier.matchParentSize(), contentScale = ContentScale.Fit) }
    }
}

private val artCache = mutableMapOf<WorkshopObject, ImageBitmap>()
