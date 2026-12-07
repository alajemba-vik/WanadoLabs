package com.wanadolabs.ui.screens.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.activity.ActivityAction
import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.data.activity.ActivityEntry
import com.wanadolabs.data.activity.ActivityResource
import com.wanadolabs.data.activity.ResourceKind
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.ui.components.CenteredState
import com.wanadolabs.ui.components.EmptyState
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.InvitationAnswer
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.LocalBottomBarSpace
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.RankArt
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopFixedPage
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.components.words
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.activity_challenge_accepted
import wanadolabs.shared.generated.resources.activity_challenge_completed
import wanadolabs.shared.generated.resources.activity_challenge_declined
import wanadolabs.shared.generated.resources.activity_challenge_invitation
import wanadolabs.shared.generated.resources.activity_empty_note
import wanadolabs.shared.generated.resources.activity_empty_title
import wanadolabs.shared.generated.resources.activity_guest_title
import wanadolabs.shared.generated.resources.activity_league_invitation
import wanadolabs.shared.generated.resources.activity_league_member_joined
import wanadolabs.shared.generated.resources.activity_league_ownership
import wanadolabs.shared.generated.resources.activity_league_round_completed
import wanadolabs.shared.generated.resources.activity_league_round_started
import wanadolabs.shared.generated.resources.activity_publication_approved
import wanadolabs.shared.generated.resources.activity_publication_rejected
import wanadolabs.shared.generated.resources.activity_rank_promotion
import wanadolabs.shared.generated.resources.social_activity
import wanadolabs.shared.generated.resources.social_activity_sign_in_note
import wanadolabs.shared.generated.resources.social_creator_achievement
import wanadolabs.shared.generated.resources.social_former
import wanadolabs.shared.generated.resources.social_mark_all
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_rank_list
import wanadolabs.shared.generated.resources.social_sign_in

/**
 * Activity: what happened around the learner (invitations, results, publication decisions, ranks),
 * newest first, on one card. Unread entries are tinted; an invitation is answered in its row.
 */
@Composable
fun ActivityScreen(
    onBack: () -> Unit,
    onAccount: () -> Unit,
    navigate: (ActivityResource) -> Unit,
    model: ActivityViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.refresh() }
    WorkshopFixedPage(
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
            // Signing in is the page's one action, so it is the primary button.
            CenteredState {
                ActivityEmpty(
                    stringResource(Res.string.activity_guest_title),
                    stringResource(Res.string.social_activity_sign_in_note),
                    onAccount,
                )
            }
            return@WorkshopFixedPage
        }
        if (state.entries.isEmpty()) {
            CenteredState {
                if (state.loading || state.problem != null)
                    SocialProblem(state.problem, state.loading) { model.refresh() }
                else {
                    if (state.next == null)
                        ActivityEmpty(
                            stringResource(Res.string.activity_empty_title),
                            stringResource(Res.string.activity_empty_note),
                        )
                    else
                        QuietButton(
                            stringResource(Res.string.social_more),
                            { model.refresh(append = true) },
                        )
                }
            }
            return@WorkshopFixedPage
        }
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = LocalBottomBarSpace.current + Space.lg),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            SocialProblem(state.problem, state.loading) { model.refresh() }
            WorkshopCard(Modifier.fillMaxWidth()) {
                state.entries.forEachIndexed { index, entry ->
                    if (index > 0) HairlineDivider()
                    ActivityRow(entry, state, model, navigate)
                }
            }
            if (state.next != null)
                QuietButton(
                    stringResource(Res.string.social_more),
                    { model.refresh(append = true) },
                    enabled = !state.loading,
                )
        }
    }
}

/** Activity uses its own bell, not a workshop reward badge or a discovery illustration. */
@Composable
private fun ActivityEmpty(
    title: String,
    note: String,
    onAccount: (() -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = Space.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.lg),
    ) {
        Box(
            Modifier.size(ACTIVITY_EMPTY_TILE).background(Ink.brandLight, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(Glyph.Bell, ACTIVITY_EMPTY_ICON, Ink.brand)
        }
        EmptyState(art = null, text = note, title = title) {
            if (onAccount != null) PushButton(stringResource(Res.string.social_sign_in), onAccount)
        }
    }
}

@Composable
private fun ActivityRow(
    entry: ActivityEntry,
    state: ActivityUiState,
    model: ActivityViewModel,
    navigate: (ActivityResource) -> Unit,
) {
    val actor =
        entry.actorId?.let { state.learners[it] }?.displayName
            ?: stringResource(Res.string.social_former)
    val asks = entry.category.asksForAnswer && entry.action == ActivityAction.PENDING
    Column(
        Modifier.fillMaxWidth()
            .background(if (entry.read) Ink.surface else Ink.selectedFill)
            .clickable(enabled = !asks && !state.loading, role = Role.Button) {
                model.open(entry, navigate)
            }
            .padding(horizontal = Space.rowH, vertical = Space.rowV),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            val rank = entry.promotedRank
            if (rank != null) RankArt(rank, Modifier.size(ACTIVITY_ART))
            else GlyphIcon(entry.glyph(), ACTIVITY_ART, Ink.brand)
            Txt(entry.words(actor), Type.bodyStrong, modifier = Modifier.weight(1f))
            if (!entry.read) Box(Modifier.size(UNREAD_DOT).background(Ink.brand, CircleShape))
        }
        if (asks)
            InvitationAnswer(
                onAccept = { model.answer(entry, ActivityAction.ACCEPTED, navigate) },
                onDecline = { model.answer(entry, ActivityAction.DECLINED, navigate) },
                enabled = !state.loading,
            )
    }
}

/** The rank a promotion entry announces; its detail is the rank's name. */
private val ActivityEntry.promotedRank: Rank?
    get() =
        if (category != ActivityCategory.RANK_PROMOTION) null
        else Rank.entries.firstOrNull { it.name == detail }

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
        ActivityCategory.LEAGUE_OWNERSHIP ->
            stringResource(Res.string.activity_league_ownership, actor)
        ActivityCategory.PUBLICATION_APPROVED ->
            stringResource(Res.string.activity_publication_approved)
        ActivityCategory.PUBLICATION_REJECTED ->
            stringResource(Res.string.activity_publication_rejected)
        ActivityCategory.RANK_PROMOTION ->
            stringResource(
                Res.string.activity_rank_promotion,
                stringResource(promotedRank?.label() ?: Res.string.social_rank_list),
            )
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

/** The dot that marks an unread entry. */
private val UNREAD_DOT = 8.dp

private val ACTIVITY_EMPTY_TILE = 88.dp
private val ACTIVITY_EMPTY_ICON = 38.dp
