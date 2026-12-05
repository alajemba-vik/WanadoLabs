package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type

/** The usual size of a [NumberBadge]: a step of a guide. */
private val NUMBER_BADGE = 26.dp

/**
 * A number on a small tinted badge: a step of a guide, a chapter, the lab after this one. Round by
 * default; [square] gives it the small radius of a tile. When [done] it shows a check instead. For
 * a lab on its chapter's path use [LabNode], which also says whether the lab is next.
 */
@Composable
fun NumberBadge(
    number: String,
    modifier: Modifier = Modifier,
    size: Dp = NUMBER_BADGE,
    fill: Color = Ink.brandLight,
    color: Color = Ink.brandDark,
    style: TextStyle = Type.label,
    square: Boolean = false,
    done: Boolean = false,
) {
    Box(
        modifier
            .size(size)
            .clip(if (square) RoundedCornerShape(Dim.radiusSm) else CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        if (done) GlyphIcon(Glyph.Check, Dim.iconSm, color)
        else Txt(number, style, color, maxLines = 1)
    }
}

/** A lab or chapter number as the catalogue prints it: two digits, "01". */
fun twoDigits(number: Int): String = number.toString().padStart(2, '0')
