package com.wanadolabs.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space

/**
 * A full-width [WorkshopCard] whose content is a padded column: the usual card for text, forms and
 * buttons. Use a bare WorkshopCard when the content runs to the edges (a picture, a list of rows).
 */
@Composable
fun PaddedCard(
    modifier: Modifier = Modifier,
    tint: Color = Ink.surface,
    padding: Dp = Space.card,
    spacing: Dp = Space.md,
    content: @Composable ColumnScope.() -> Unit,
) {
    WorkshopCard(modifier.fillMaxWidth(), tint = tint) {
        Column(
            Modifier.fillMaxWidth().padding(padding),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}
