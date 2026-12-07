package com.wanadolabs.ui.screens.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.RankArt
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.WorkshopProgress
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_current_rank
import wanadolabs.shared.generated.resources.social_next_rank_in
import wanadolabs.shared.generated.resources.social_rank_list
import wanadolabs.shared.generated.resources.social_rank_xp
import wanadolabs.shared.generated.resources.social_top_rank
import wanadolabs.shared.generated.resources.social_your_xp

/** Every rank, its insignia and the XP it starts at, with the learner's own marked. */
@Composable
fun RanksScreen(onBack: () -> Unit, model: IdentityViewModel = koinViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.refresh() }
    val xp = state.progression?.xp ?: state.profile?.xp
    WorkshopPage(
        header = { WorkshopHeader(stringResource(Res.string.social_rank_list), onBack) },
        aside = xp?.let { current -> { YourRank(current) } },
        asideFirstWhenStacked = true,
    ) {
        SocialProblem(state.problem, state.busy, model::refresh)
        WorkshopCard(Modifier.fillMaxWidth()) {
            Rank.entries.forEachIndexed { index, rank ->
                if (index > 0) HairlineDivider()
                RankRow(rank, xp)
            }
        }
    }
}

/** The learner's XP, their rank, and how far the next rank is, with a bar for the way there. */
@Composable
private fun YourRank(xp: Int) {
    val rank = Rank.of(xp)
    val next = rank.next
    PaddedCard(tint = Ink.brandLight) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RankArt(rank, Modifier.size(RANK_SIZE))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(stringResource(rank.label()), Type.displayLg)
                Txt(stringResource(Res.string.social_your_xp, xp), Type.number, Ink.brandDark)
            }
        }
        if (next == null) {
            Txt(stringResource(Res.string.social_top_rank), Type.caption, Ink.ink2)
        } else {
            WorkshopProgress(
                (xp - rank.minXp).toFloat() / (next.minXp - rank.minXp),
                Modifier.fillMaxWidth(),
            )
            Txt(
                stringResource(
                    Res.string.social_next_rank_in,
                    next.minXp - xp,
                    stringResource(next.label()),
                ),
                Type.caption,
                Ink.ink2,
            )
        }
    }
}

/** One rank: its insignia, name and threshold; the learner's current rank is tinted. */
@Composable
private fun RankRow(rank: Rank, xp: Int?) {
    val current = xp != null && Rank.of(xp) == rank
    Row(
        Modifier.fillMaxWidth()
            .background(if (current) Ink.selectedFill else Ink.surface)
            .padding(horizontal = Space.rowH, vertical = Space.rowV),
        horizontalArrangement = Arrangement.spacedBy(Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RankArt(rank, Modifier.size(RANK_SIZE))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Txt(stringResource(rank.label()), Type.title)
            Txt(stringResource(Res.string.social_rank_xp, rank.minXp), Type.caption, Ink.ink2)
        }
        if (current)
            Txt(stringResource(Res.string.social_current_rank), Type.captionStrong, Ink.brand)
        else if (xp != null && xp >= rank.minXp) GlyphIcon(Glyph.Check, color = Ink.mintDark)
    }
}

private val RANK_SIZE = 70.dp
