package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.floatingShadow
import com.wanadolabs.ui.theme.raisedShadow

/**
 * A card that floats over the bench rather than resting on the paper: the guide, a part's
 * spotlight, the end-of-lab result. It is a [WorkshopCard] with a shadow, so it reads as lifted off
 * whatever it covers.
 *
 * A [sheet] is the larger, higher kind (the result): a [Dim.radiusLg] corner and the floating
 * shadow. Pass [entrance] (from [rememberEntrance]) to have the card rise into place.
 */
@Composable
fun FloatingCard(
    modifier: Modifier = Modifier,
    sheet: Boolean = false,
    tint: Color = Ink.surface,
    entrance: State<Float>? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(if (sheet) Dim.radiusLg else Dim.radiusCard)
    Column(
        modifier
            .then(if (entrance != null) Modifier.rise(entrance) else Modifier)
            .then(if (sheet) Modifier.floatingShadow(shape) else Modifier.raisedShadow(shape))
            .clip(shape)
            .background(tint)
            .border(Border.hairline, Ink.cardLine, shape),
        content = content,
    )
}
