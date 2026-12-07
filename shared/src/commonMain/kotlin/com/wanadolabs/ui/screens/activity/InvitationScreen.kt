package com.wanadolabs.ui.screens.activity

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.activity.ActivityResource
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LearnerName
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.challengeWords
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.components.words
import com.wanadolabs.ui.screens.ParticipationStep
import com.wanadolabs.ui.screens.leagues.LeagueEmblemMark
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_invitation
import wanadolabs.shared.generated.resources.social_invited_by
import wanadolabs.shared.generated.resources.social_join
import wanadolabs.shared.generated.resources.social_league_invitation_note
import wanadolabs.shared.generated.resources.social_members
import wanadolabs.shared.generated.resources.social_players_joined
import wanadolabs.shared.generated.resources.social_you_blocked_inviter

/**
 * An invitation link's page: what the challenge or league is, and one button for the reader's next
 * step (sign in, set up a profile, or join). The preview is read again each time the page comes
 * back, so returning from sign-in shows the next step.
 */
@Composable
fun InvitationScreen(
    link: ShareLink,
    onBack: () -> Unit,
    onAccount: () -> Unit,
    navigate: (ActivityResource) -> Unit,
    model: InvitationViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(link) { model.preview(link) }
    LaunchedEffect(state.alreadyIn) { state.alreadyIn?.let(navigate) }
    WorkshopPage(
        maxWidth = 640.dp,
        centerContent = true,
        header = { WorkshopHeader(stringResource(Res.string.social_invitation), onBack) },
    ) {
        SocialProblem(state.problem, state.loading) { model.preview(link) }
        val preview = state.preview ?: return@WorkshopPage
        PaddedCard(tint = Ink.brandLight) {
            when (preview) {
                is InvitationPreview.Challenge -> {
                    val invite = preview.invite.preview
                    val words =
                        challengeWords(
                            invite.theme,
                            invite.kind,
                            invite.labCount,
                            invite.difficulty,
                        )
                    WorkshopArt(Illustration.Challenge, Modifier.size(INVITATION_ART))
                    Txt(words.title.resolve(), Type.displayLg)
                    Txt(words.description.resolve(), Type.body, Ink.ink2)
                    Txt(words.kindNote.resolve(), Type.captionStrong, Ink.brandDark)
                }
                is InvitationPreview.League -> {
                    LeagueEmblemMark(preview.invite.emblem, INVITATION_ART)
                    Txt(preview.invite.leagueName, Type.displayLg)
                    preview.invite.memberCount?.let { count ->
                        Txt(
                            pluralStringResource(Res.plurals.social_members, count, count),
                            Type.caption,
                            Ink.ink2,
                        )
                    }
                    if (preview.invite.description.isNotBlank())
                        Txt(preview.invite.description, Type.body)
                    Txt(stringResource(Res.string.social_league_invitation_note), Type.body)
                }
            }
            state.inviter?.let { inviter ->
                // One line: the inviter's avatar beside "Ama invited you.", not their name twice.
                LearnerName(
                    inviter,
                    name = stringResource(Res.string.social_invited_by, inviter.displayName),
                )
            }
            state.players?.let { (joined, places) ->
                Txt(
                    stringResource(Res.string.social_players_joined, joined, places),
                    Type.caption,
                    Ink.ink2,
                )
            }
            if (state.blockedInviter)
                Txt(
                    stringResource(
                        Res.string.social_you_blocked_inviter,
                        state.inviter?.displayName.orEmpty(),
                    ),
                    Type.body,
                    Ink.bad,
                )
            PushButton(
                stringResource(state.step.action ?: Res.string.social_join),
                {
                    if (state.step == ParticipationStep.READY) model.accept(navigate)
                    else onAccount()
                },
                Modifier.fillMaxWidth(),
                enabled =
                    !state.loading &&
                        !state.blockedInviter &&
                        state.step != ParticipationStep.CHECKING,
            )
        }
    }
}

private val INVITATION_ART = 112.dp
