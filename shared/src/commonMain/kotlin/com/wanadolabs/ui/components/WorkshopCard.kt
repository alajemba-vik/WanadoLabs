package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space

/**
 * The one card style: surface fill, [Dim.radiusCard] corners, hairline border, no shadow. Never
 * nest one in another. [tint] replaces the surface fill; a [brush] (a gradient) replaces both.
 */
@Composable
fun WorkshopCard(
    modifier: Modifier = Modifier,
    tint: Color = Ink.surface,
    brush: Brush? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Dim.radiusCard)
    Column(
        modifier
            .clip(shape)
            .then(if (brush == null) Modifier.background(tint) else Modifier.background(brush))
            .border(Border.hairline, Ink.cardLine, shape),
        content = content,
    )
}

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

/**
 * A [WorkshopCard] on top of a small deck: one backing card peeks out underneath for each lab still
 * waiting after this one ([behind]), up to [MAX_BEHIND], staggered toward the end edge. Fewer
 * layers appear as the learner finishes the workshop.
 */
@Composable
fun CardStack(
    behind: Int,
    modifier: Modifier = Modifier,
    tint: Color = Ink.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    val layers = behind.coerceIn(0, MAX_BEHIND)
    val shape = RoundedCornerShape(Dim.radiusCard)
    Box(modifier.padding(bottom = Space.sm * layers)) {
        for (layer in layers downTo 1) {
            Box(
                Modifier.matchParentSize()
                    .offset(y = Space.sm * layer)
                    .padding(start = Space.lg * layer, end = Space.xs * layer)
                    .clip(shape)
                    .background(lerp(tint, Ink.line, LAYER_SHADE * layer))
                    .border(Border.hairline, Ink.line, shape)
            )
        }
        WorkshopCard(Modifier.fillMaxWidth(), tint = tint, content = content)
    }
}

private const val MAX_BEHIND = 2

/** How much darker each card further down the deck is. */
private const val LAYER_SHADE = .36f
