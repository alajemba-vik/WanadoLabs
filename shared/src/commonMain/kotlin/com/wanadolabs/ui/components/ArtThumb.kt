package com.wanadolabs.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Space

/** The usual size of an [ArtThumb] beside a row's text. */
val ART_THUMB = DpSize(64.dp, 56.dp)

/**
 * A workshop's object on its tint in a rounded frame: the picture beside a workshop or a made lab.
 * A workshop without an object (one this app version doesn't know) leaves the tint plain. When
 * [picture] is given (a lab's own photo or drawing) it fills the frame instead. The frame's size
 * comes from [modifier]; [art] can move or scale the object, e.g. with [lifted]. [tint] replaces
 * the workshop's own colour where the frame stands for something not made yet.
 */
@Composable
fun ArtThumb(
    look: WorkshopLook,
    modifier: Modifier = Modifier,
    picture: ImageBitmap? = null,
    pictureLabel: String? = null,
    inset: Dp = Space.xs,
    art: Modifier = Modifier,
    tint: Color = look.tint,
) {
    Box(
        modifier.clip(RoundedCornerShape(Dim.radiusMd)).background(tint),
        contentAlignment = Alignment.Center,
    ) {
        if (picture != null)
            Image(picture, pictureLabel, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else look.illustration?.let { WorkshopArt(it, art.fillMaxSize().padding(inset)) }
    }
}
