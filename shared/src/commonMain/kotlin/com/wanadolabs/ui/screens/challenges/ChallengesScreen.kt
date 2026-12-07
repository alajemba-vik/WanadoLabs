package com.wanadolabs.ui.screens.challenges

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.AppConfig
import com.wanadolabs.data.challenge.Challenge
import com.wanadolabs.data.challenge.ChallengeInvitation
import com.wanadolabs.ui.components.ChallengeWords
import com.wanadolabs.ui.components.EmptyState
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.InvitationAnswer
import com.wanadolabs.ui.components.ListGroup
import com.wanadolabs.ui.components.NavigationRow
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.challengeWords
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.components.words
import com.wanadolabs.ui.screens.ParticipationStep
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.challenge_hero_title
import wanadolabs.shared.generated.resources.challenge_rematch_title
import wanadolabs.shared.generated.resources.social_challenge_rules
import wanadolabs.shared.generated.resources.social_challenges
import wanadolabs.shared.generated.resources.social_completed
import wanadolabs.shared.generated.resources.social_create_challenge
import wanadolabs.shared.generated.resources.social_invitation
import wanadolabs.shared.generated.resources.social_invited_by
import wanadolabs.shared.generated.resources.social_league_round_points
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_my_challenges
import wanadolabs.shared.generated.resources.social_my_leagues
import wanadolabs.shared.generated.resources.social_no_challenges
import wanadolabs.shared.generated.resources.social_no_challenges_title

/**
 * Challenges: start one, answer invitations, and open past and running challenges. Official
 * workshops stay free to play without any of this. Leagues are one step away. On a desktop the
 * "Challenge friends" card sits in the rail.
 */
@Composable
fun ChallengesScreen(
    onBack: () -> Unit,
    onAccount: () -> Unit,
    onOpen: (String) -> Unit,
    onLeagues: () -> Unit,
    model: ChallengesViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { model.history() }
    val cards: @Composable ColumnScope.() -> Unit = {
        CreateChallengeCard(state, onAccount) { creating = true }
        WorkshopCard(tint = Ink.mintLight) {
            NavigationRow(
                stringResource(Res.string.social_my_leagues),
                onLeagues,
                detail = stringResource(Res.string.social_league_round_points),
                leading = { WorkshopArt(Illustration.League, Modifier.size(LEAGUES_LINK_ART)) },
            )
        }
    }
    // Signed out there is no history and no invitation, so the cards are the whole page: one
    // column, not an empty main column beside a rail.
    val mainEmpty =
        state.step != ParticipationStep.READY &&
            (!AppConfig.ACTIVITY_CENTRE || state.invitations.isEmpty()) &&
            state.problem == null
    WorkshopPage(
        header = { WorkshopHeader(stringResource(Res.string.social_challenges), onBack) },
        aside = if (mainEmpty) null else cards,
        asideFirstWhenStacked = state.history.isEmpty(),
        centerContent = mainEmpty,
    ) {
        if (mainEmpty) cards()
        SocialProblem(state.problem, state.loading) { model.history() }
        if (AppConfig.ACTIVITY_CENTRE)
            state.invitations.forEach { invitation ->
                ChallengeInvitationCard(invitation, state, model, onOpen)
            }
        if (state.step == ParticipationStep.READY) ChallengeHistory(state, model, onOpen)
    }
    if (creating)
        ChallengeForm(
            stringResource(Res.string.social_create_challenge),
            state.loading,
            { creating = false },
        ) {
            creating = false
            model.create(it, onOpen)
        }
}

@Composable
private fun CreateChallengeCard(
    state: ChallengesUiState,
    onAccount: () -> Unit,
    onCreate: () -> Unit,
) {
    PaddedCard(tint = Ink.canvasWarm) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            WorkshopArt(Illustration.Challenge, Modifier.size(CHALLENGE_ART))
            Column(Modifier.weight(1f)) {
                Txt(stringResource(Res.string.challenge_hero_title), Type.title)
                Txt(stringResource(Res.string.social_challenge_rules), Type.caption, Ink.ink2)
            }
        }
        PushButton(
            stringResource(state.step.action ?: Res.string.social_create_challenge),
            { if (state.step == ParticipationStep.READY) onCreate() else onAccount() },
            Modifier.fillMaxWidth(),
            enabled = !state.loading && state.step != ParticipationStep.CHECKING,
        )
    }
}

@Composable
private fun ChallengeInvitationCard(
    invitation: ChallengeInvitation,
    state: ChallengesUiState,
    model: ChallengesViewModel,
    onOpen: (String) -> Unit,
) {
    val preview = invitation.preview
    val words = challengeWords(preview.theme, preview.kind, preview.labCount, preview.difficulty)
    PaddedCard(tint = Ink.mintLight) {
        Txt(stringResource(Res.string.social_invitation), Type.captionStrong, Ink.mintDark)
        Txt(words.title.resolve(), Type.title)
        Txt(words.summary.resolve(), Type.caption, Ink.ink2)
        state.learners[invitation.inviterId]?.let { inviter ->
            Txt(
                stringResource(Res.string.social_invited_by, inviter.displayName),
                Type.caption,
                Ink.ink2,
            )
        }
        InvitationAnswer(
            onAccept = { model.accept(invitation.id, onOpen) },
            onDecline = { model.decline(invitation.id) },
            enabled = !state.loading,
        )
    }
}

/** The learner's challenges as one group of rows, each opening its challenge. */
@Composable
private fun ChallengeHistory(
    state: ChallengesUiState,
    model: ChallengesViewModel,
    onOpen: (String) -> Unit,
) {
    if (state.history.isEmpty()) {
        if (!state.loading && state.problem == null && state.invitations.isEmpty()) NoChallenges()
        return
    }
    ListGroup(stringResource(Res.string.social_my_challenges)) {
        state.history.forEachIndexed { index, entry ->
            if (index > 0) HairlineDivider()
            val challenge = entry.challenge
            val words = challenge.words()
            NavigationRow(
                words.title.resolve(),
                { onOpen(challenge.id) },
                detail =
                    stringResource(
                        Res.string.social_completed,
                        entry.attempt.completedLabs,
                        challenge.labCount,
                    ),
            )
        }
    }
    if (state.next != null)
        QuietButton(
            stringResource(Res.string.social_more),
            { model.history(append = true) },
            enabled = !state.loading,
        )
}

/** No challenges yet: what one is, and where to start it. */
@Composable
private fun NoChallenges() {
    EmptyState(
        art = null,
        text = stringResource(Res.string.social_no_challenges),
        title = stringResource(Res.string.social_no_challenges_title),
    )
}

internal val CHALLENGE_ART = 86.dp
private val LEAGUES_LINK_ART = 52.dp

/** A challenge's words; a rematch's title says so ("Science Gauntlet · rematch"). */
internal fun Challenge.words(): ChallengeWords {
    val words = challengeWords(theme, kind, labCount, sequence.difficulty)
    if (rematchOf == null) return words
    return ChallengeWords(
        title = UiText.Resource(Res.string.challenge_rematch_title, words.title),
        mission = words.mission,
        summary = words.summary,
        description = words.description,
        kindNote = words.kindNote,
    )
}
