package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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

/** Which edge of a [TalkBubble] its tail points out of, towards whoever is speaking. */
enum class TailSide {
    Start,
    Bottom,
}

/**
 * A speech bubble's outline: a rounded box with a small tail pointing at the speaker, cut as one
 * shape so the border runs round the tail without a seam.
 */
private class TalkBubbleShape(private val side: TailSide) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val tail = with(density) { TAIL.toPx() }
        val radius = with(density) { Dim.radiusMd.toPx() }
        val body =
            Path().apply {
                val left = if (side == TailSide.Start) tail else 0f
                val bottom = if (side == TailSide.Bottom) size.height - tail else size.height
                addRoundRect(RoundRect(left, 0f, size.width, bottom, CornerRadius(radius)))
            }
        val point =
            Path().apply {
                if (side == TailSide.Start) {
                    // Tail on the left, a little above the middle, leaning down towards the
                    // speaker.
                    val y = (size.height * .5f).coerceAtMost(size.height - radius)
                    moveTo(tail + 1f, y - tail * .7f)
                    lineTo(0f, y + tail * .35f)
                    lineTo(tail + 1f, y + tail * .55f)
                } else {
                    val x = size.width * .5f
                    moveTo(x - tail * .7f, size.height - tail - 1f)
                    lineTo(x, size.height)
                    lineTo(x + tail * .7f, size.height - tail - 1f)
                }
                close()
            }
        return Outline.Generic(Path.combine(PathOperation.Union, body, point))
    }
}

/**
 * What Puff-Puff (or anyone) says, in a real speech bubble with a tail. Use it beside the speaker:
 * [TailSide.Start] when the speaker is on the left, [TailSide.Bottom] when the speaker is below.
 */
@Composable
fun TalkBubble(
    text: String,
    modifier: Modifier = Modifier,
    side: TailSide = TailSide.Start,
) {
    val shape = remember(side) { TalkBubbleShape(side) }
    Box(
        modifier
            .clip(shape)
            .background(Ink.surface)
            .border(Border.outline, Ink.line, shape)
            .padding(
                start = Space.lg + if (side == TailSide.Start) TAIL else 0.dp,
                end = Space.lg,
                top = Space.md,
                bottom = Space.md + if (side == TailSide.Bottom) TAIL else 0.dp,
            )
    ) {
        Txt(text, Type.bubble)
    }
}

/** How far the tail reaches out of the bubble. */
private val TAIL = 12.dp
