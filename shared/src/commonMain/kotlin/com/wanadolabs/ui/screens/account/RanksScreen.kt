package com.wanadolabs.ui.screens.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

/** One insignia per rank, with the backend policy as the source of thresholds. */
@Composable
fun RanksScreen(onBack: () -> Unit, model: IdentityViewModel = koinViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.refresh() }
    val xp = state.progression?.xp ?: state.profile?.xp
    WorkshopPage(header = { WorkshopHeader(stringResource(Res.string.social_rank_list), onBack) }) {
        SocialProblem(state.problem, state.busy, model::refresh)
        Rank.entries.forEach { rank ->
            val current = xp != null && Rank.of(xp) == rank
            PaddedCard(tint = if (current) Ink.brandLight else Ink.surface) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RankArt(rank, Modifier.size(RANK_SIZE))
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        Txt(stringResource(rank.label()), Type.title)
                        Txt(
                            stringResource(Res.string.social_rank_xp, rank.minXp),
                            Type.caption,
                            Ink.ink2,
                        )
                    }
                    if (current)
                        Txt(
                            stringResource(Res.string.social_current_rank),
                            Type.captionStrong,
                            Ink.brand,
                        )
                    else if (xp != null && xp >= rank.minXp)
                        GlyphIcon(Glyph.Check, color = Ink.mintDark)
                }
            }
        }
    }
}

private val RANK_SIZE = 70.dp
