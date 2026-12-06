package com.wanadolabs.ui.screens.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.activity.*
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

/** A persistent in-app inbox, deliberately independent of native push delivery. */
@Composable
fun ActivityScreen(
    onBack: () -> Unit,
    onAccount: () -> Unit,
    navigate: (ActivityResource) -> Unit,
    model: ActivityViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (state.signedIn) model.refresh() }
    WorkshopPage(
        header = {
            WorkshopHeader(stringResource(Res.string.social_activity), onBack) {
                if (state.unread > 0)
                    LinkButton(
                        stringResource(Res.string.social_mark_all),
                        model::markAll,
                        style = Type.captionStrong,
                    )
            }
        }
    ) {
        if (!state.signedIn) {
            PushButton(stringResource(Res.string.social_sign_in), onAccount)
            return@WorkshopPage
        }
        SocialProblem(state.problem, state.loading) { model.refresh() }
        if (state.entries.isEmpty() && !state.loading && state.problem == null)
            Txt(stringResource(Res.string.social_no_activity), Type.body, Ink.ink2)
        state.entries.forEach { entry ->
            val actor =
                entry.actorId?.let { state.learners[it] }?.displayName
                    ?: stringResource(Res.string.social_former)
            val asks = entry.category.asksForAnswer && entry.action == ActivityAction.PENDING
            PaddedCard(tint = if (entry.read) Ink.surface else Ink.selectedFill) {
                Row(
                    Modifier.fillMaxWidth().clickable(
                        enabled = !asks && !state.loading,
                        role = Role.Button,
                    ) {
                        model.open(entry, navigate)
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    if (entry.category == ActivityCategory.RANK_PROMOTION) {
                        val rank = Rank.entries.firstOrNull { it.name == entry.detail }
                        if (rank != null) RankArt(rank, Modifier.size(ACTIVITY_ART))
                        else GlyphIcon(Glyph.Star, ACTIVITY_ART, Ink.brand)
                    } else GlyphIcon(entry.glyph(), ACTIVITY_ART, Ink.brand)
                    Column(Modifier.weight(1f)) {
                        Txt(entry.words(actor), Type.bodyStrong)
                    }
                    if (!entry.read) Box(Modifier.size(UNREAD).background(Ink.brand, CircleShape))
                }
                if (asks)
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                        QuietButton(
                            stringResource(Res.string.social_decline),
                            { model.answer(entry, ActivityAction.DECLINED, navigate) },
                            Modifier.weight(1f),
                            enabled = !state.loading,
                            fillOnCompact = false,
                        )
                        PushButton(
                            stringResource(Res.string.social_accept),
                            { model.answer(entry, ActivityAction.ACCEPTED, navigate) },
                            Modifier.weight(1f),
                            enabled = !state.loading,
                            fillOnCompact = false,
                        )
                    }
            }
        }
        if (state.next != null)
            QuietButton(
                stringResource(Res.string.social_more),
                { model.refresh(true) },
                enabled = !state.loading,
            )
    }
}

@Composable
private fun ActivityEntry.words(actor: String): String =
    when (category) {
        ActivityCategory.CHALLENGE_INVITATION ->
            stringResource(Res.string.activity_challenge_invitation, actor)
        ActivityCategory.CHALLENGE_ACCEPTED ->
            stringResource(Res.string.activity_challenge_accepted, actor)
        ActivityCategory.CHALLENGE_DECLINED ->
            stringResource(Res.string.activity_challenge_declined, actor)
        ActivityCategory.CHALLENGE_COMPLETED ->
            stringResource(Res.string.activity_challenge_completed, actor)
        ActivityCategory.LEAGUE_INVITATION ->
            stringResource(Res.string.activity_league_invitation, actor)
        ActivityCategory.LEAGUE_MEMBER_JOINED ->
            stringResource(Res.string.activity_league_member_joined, actor)
        ActivityCategory.LEAGUE_ROUND_STARTED ->
            stringResource(Res.string.activity_league_round_started, actor)
        ActivityCategory.LEAGUE_ROUND_COMPLETED ->
            stringResource(Res.string.activity_league_round_completed)
        ActivityCategory.PUBLICATION_APPROVED ->
            stringResource(Res.string.activity_publication_approved)
        ActivityCategory.PUBLICATION_REJECTED ->
            stringResource(Res.string.activity_publication_rejected)
        ActivityCategory.RANK_PROMOTION -> {
            val rank = Rank.entries.firstOrNull { it.name == detail }
            stringResource(
                Res.string.activity_rank_promotion,
                rank?.let { stringResource(it.label()) }
                    ?: stringResource(Res.string.social_rank_list),
            )
        }
        ActivityCategory.CREATOR_ACHIEVEMENT ->
            stringResource(Res.string.social_creator_achievement)
    }

private fun ActivityEntry.glyph() =
    when (resource.kind) {
        ResourceKind.CHALLENGE -> Glyph.Trophy
        ResourceKind.LEAGUE -> Glyph.Profile
        ResourceKind.COMMUNITY_LAB -> Glyph.Flask
        ResourceKind.PROFILE -> Glyph.Star
    }

private val ACTIVITY_ART = 36.dp
private val UNREAD = 8.dp
