package com.wanadolabs.ui.screens.leagues

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import com.wanadolabs.data.league.LeagueEmblem
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink

/** A league's own emblem, distinct from the collectible scientific rank family. */
@Composable
fun LeagueEmblemMark(emblem: LeagueEmblem, size: Dp, modifier: Modifier = Modifier) {
    val glyph =
        when (emblem) {
            LeagueEmblem.ATOM -> Glyph.Atom
            LeagueEmblem.BOLT -> Glyph.Bolt
            LeagueEmblem.FLASK -> Glyph.Flask
            LeagueEmblem.GEAR -> Glyph.Settings
            LeagueEmblem.MAGNET -> Glyph.Magnet
            LeagueEmblem.CHIP -> Glyph.Chip
            LeagueEmblem.ROCKET -> Glyph.Rocket
            LeagueEmblem.PRISM -> Glyph.Prism
        }
    val shape = RoundedCornerShape(Dim.radiusMd)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(Ink.mintLight)
            .border(Border.outline, Ink.mint, shape),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, size * .55f, Ink.mintDark)
    }
}
