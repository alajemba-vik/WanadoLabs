package com.wanadolabs.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_day_streak
import wanadolabs.shared.generated.resources.social_stars
import wanadolabs.shared.generated.resources.social_sync_pending
import wanadolabs.shared.generated.resources.social_xp
import wanadolabs.shared.generated.resources.tile_journey
import wanadolabs.shared.generated.resources.tile_journey_count
import wanadolabs.shared.generated.resources.tile_labs_completed
import wanadolabs.shared.generated.resources.tile_progress_first
import wanadolabs.shared.generated.resources.tile_progress_title

/**
 * Progress kept on this device: labs done, XP, stars and streak. Shared by Profile and Home's
 * desktop rail.
 */
@Composable
fun ProgressStats(
    progress: LabProgress,
    totalLabs: Int,
    confirmedXp: Int? = null,
    pendingXp: Int = 0,
) {
    val xp = confirmedXp ?: progress.xp
    // Tiles of zeros read as a report card before anything has happened. Until the first lab is
    // done, show what's ahead instead.
    if (progress.labsDone == 0 && xp == 0) return FirstStars()
    PaddedCard(tint = Ink.brandLight) {
        Txt(stringResource(Res.string.tile_journey), Type.caption, Ink.brandDark)
        Txt(
            stringResource(Res.string.tile_journey_count, progress.labsDone, totalLabs),
            Type.displayXl,
        )
        Txt(stringResource(Res.string.tile_labs_completed), Type.body, Ink.ink2)
        WorkshopProgress(
            progress.labsDone.toFloat() / totalLabs.coerceAtLeast(1),
            Modifier.fillMaxWidth(),
        )
        HairlineDivider()
        Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Stat(xp, stringResource(Res.string.social_xp), Glyph.Bolt)
            Stat(progress.totalStars, stringResource(Res.string.social_stars), Glyph.Star)
            Stat(progress.streak, stringResource(Res.string.social_day_streak), Glyph.Flame)
        }
        if (pendingXp > 0)
            Txt(
                stringResource(Res.string.social_sync_pending, pendingXp),
                Type.caption,
                Ink.ink2,
            )
    }
}

@Composable
private fun RowScope.Stat(value: Int, label: String, glyph: Glyph) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        GlyphIcon(glyph, color = Ink.brand)
        Txt(value.toString(), Type.number)
        Txt(label, Type.caption, Ink.ink2)
    }
}

/** Before the first lab: the badge still to earn, and no stars yet. */
@Composable
private fun FirstStars() {
    PaddedCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.inline),
        ) {
            WorkshopArt(Illustration.Badge, Modifier.size(BADGE))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt(stringResource(Res.string.tile_progress_title), Type.bodyStrong)
                Txt(stringResource(Res.string.tile_progress_first), Type.caption, Ink.ink2)
            }
            Pill("0", tone = Tone.Warm, trailing = Glyph.Star, outlined = true)
        }
    }
}

private val BADGE = 56.dp
