package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

/**
 * A speech bubble's outline: a rounded box with a small tail out of its start edge, pointing at the
 * speaker, cut as one shape so the border runs round the tail without a seam.
 */
private object TalkBubbleShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val tail = with(density) { TAIL.toPx() }
        val radius = with(density) { Dim.radiusMd.toPx() }
        val body =
            Path().apply {
                addRoundRect(RoundRect(tail, 0f, size.width, size.height, CornerRadius(radius)))
            }
        // The tail sits a little above the middle and leans down towards the speaker. It starts
        // just inside the box so the two join without a gap.
        val y = (size.height * .5f).coerceAtMost(size.height - radius)
        val point =
            Path().apply {
                moveTo(tail + 1f, y - tail * .7f)
                lineTo(0f, y + tail * .35f)
                lineTo(tail + 1f, y + tail * .55f)
                close()
            }
        return Outline.Generic(Path.combine(PathOperation.Union, body, point))
    }
}

/**
 * What Puff-Puff (or anyone) says, in a real speech bubble whose tail points left at the speaker.
 */
@Composable
fun TalkBubble(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(TalkBubbleShape)
            .background(Ink.surface)
            .border(Border.outline, Ink.line, TalkBubbleShape)
            .padding(start = Space.lg + TAIL, end = Space.lg, top = Space.md, bottom = Space.md)
    ) {
        Txt(text, Type.bubble)
    }
}

/** How far the tail reaches out of the bubble. */
private val TAIL = 12.dp
