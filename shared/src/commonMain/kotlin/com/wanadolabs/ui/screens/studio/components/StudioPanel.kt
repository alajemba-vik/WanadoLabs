package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Space

/**
 * A tinted, padded panel inside one of Studio's cards (a chat line, the example offer, a saved
 * lab): a fill with no border, so it never reads as a card nested in a card. A panel that holds a
 * whole card's worth of content (the lab's summary) takes the card's [padding].
 */
internal fun Modifier.studioPanel(fill: Color, padding: Dp = Space.md): Modifier =
    clip(RoundedCornerShape(Dim.radiusMd)).background(fill).padding(padding)
