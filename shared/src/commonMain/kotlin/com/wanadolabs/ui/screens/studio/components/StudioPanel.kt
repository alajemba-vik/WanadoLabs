package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Space

/**
 * A tinted, padded panel inside one of Studio's cards (a chat line, the example offer, a saved
 * lab): a fill with no border, so it never reads as a card nested in a card.
 */
internal fun Modifier.studioPanel(fill: Color): Modifier =
    clip(RoundedCornerShape(Dim.radiusMd)).background(fill).padding(Space.md)
