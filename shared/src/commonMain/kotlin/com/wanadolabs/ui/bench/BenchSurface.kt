package com.wanadolabs.ui.bench

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale

internal val BenchWoodColor = Color(0xFFC79F79)

/** The same worktop fills the bench and the areas behind the system bars. */
@Composable
fun BenchSurface(wood: ImageBitmap?, modifier: Modifier) {
    Box(modifier.background(BenchWoodColor).clipToBounds()) {
        if (wood != null) Image(wood, contentDescription = null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(Color(0x33FFF4DC), Color(0x18FFF4DC), Color(0x26FFF4DC)))
            )
        )
    }
}
