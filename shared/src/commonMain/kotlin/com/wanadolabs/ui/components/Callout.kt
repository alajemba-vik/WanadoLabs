package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

/**
 * A tinted box inside a card that sets one piece of news apart from the text around it: feedback on
 * an answer, a hint, an idea to try, the lab's takeaway. Its [tone] says what kind of news it is;
 * an optional [label] names it and a [glyph] can lead it. Screen readers hear it as one item.
 */
@Composable
fun Callout(
    body: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    tone: Tone = Tone.Warm,
    glyph: Glyph? = null,
    style: TextStyle = Type.caption,
) {
    val shape = RoundedCornerShape(Dim.radiusSm)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tone.fill)
            .border(Border.hairline, tone.edge, shape)
            .padding(Space.sm)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        glyph?.let { GlyphIcon(it, Dim.iconSm, tone.ink) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            label?.let { Eyebrow(it, color = tone.ink) }
            Txt(body, style, tone.ink)
        }
    }
}
