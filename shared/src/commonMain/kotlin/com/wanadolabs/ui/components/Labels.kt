package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

/**
 * The small capitals above a title: "NEXT LAB", "CHAPTER 2", "YOUR LAB". It names what follows; it
 * is never the only label of anything.
 */
@Composable
fun Eyebrow(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Ink.muted,
) {
    Txt(text.uppercase(), Type.label, color, modifier)
}

/** The tones a [Pill] or [Callout] can take. Each has one fill, one ink and one edge. */
enum class Tone(val fill: Color, val ink: Color, val edge: Color) {
    /** Done, passed, correct. */
    Good(Ink.goodLight, Ink.mintDark, Ink.mintDark.copy(alpha = TONE_EDGE)),
    /**
     * Not right: a wrong answer or a fault on the bench, in the error colour, with dark text for
     * contrast. Plum stays the brand and selection colour.
     */
    Bad(Ink.badLight, Ink.ink, Ink.bad.copy(alpha = TONE_EDGE)),
    /** Tips, things to try, and the reward. */
    Warm(Ink.canvasWarm, Ink.ink, Ink.line),
    /** Neutral facts. */
    Quiet(Ink.surfaceMuted, Ink.ink2, Ink.line),
}

/** A small rounded label: a status ("Tested"), a count, or a tag. Not a button. */
@Composable
fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Quiet,
    trailing: Glyph? = null,
    outlined: Boolean = false,
) {
    Row(
        modifier
            .clip(CircleShape)
            .background(tone.fill)
            .then(
                if (outlined) Modifier.border(Border.hairline, tone.edge, CircleShape) else Modifier
            )
            .padding(horizontal = Space.sm, vertical = Space.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Txt(text, Type.label, tone.ink)
        trailing?.let { GlyphIcon(it, INLINE_GLYPH, Ink.glowDark) }
    }
}

/** How strong a tinted tone's edge is against its fill. */
private const val TONE_EDGE = .45f
