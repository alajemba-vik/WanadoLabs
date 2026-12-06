package com.wanadolabs.ui.screens.community

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.community.CommunityLabCard
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.illustration
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_by
import wanadolabs.shared.generated.resources.social_former

/** A compact discovery card; the complete description is never squeezed into this list. */
@Composable
fun CommunityCard(
    card: CommunityLabCard,
    author: LearnerSummary?,
    active: Boolean = false,
    onOpen: () -> Unit,
) {
    val shape = RoundedCornerShape(Dim.radiusCard)
    PaddedCard(
        Modifier.clickable(role = Role.Button, onClick = onOpen)
            .semantics { selected = active }
            .then(
                if (active) Modifier.border(Border.outline, Ink.selectedLine, shape) else Modifier
            ),
        tint = if (active) Ink.selectedFill else Ink.surface,
        padding = Space.md,
        spacing = Space.sm,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WorkshopArt(card.artwork.illustration(), Modifier.size(CARD_ART))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(card.title, Type.bodyStrong)
                Txt(
                    stringResource(
                        Res.string.social_by,
                        author?.displayName ?: stringResource(Res.string.social_former),
                    ),
                    Type.caption,
                    Ink.ink2,
                )
            }
        }
        if (card.summary.isNotBlank()) Txt(card.summary, Type.body, Ink.ink2, maxLines = 2)
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphIcon(Glyph.Heart, Dim.iconSm, Ink.muted)
            Txt(card.stats.likes.toString(), Type.caption, Ink.ink2)
            GlyphIcon(Glyph.Bookmark, Dim.iconSm, Ink.muted)
            Txt(card.stats.saves.toString(), Type.caption, Ink.ink2)
        }
    }
}

private val CARD_ART = 60.dp
