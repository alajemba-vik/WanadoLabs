package com.wanadolabs.ui.screens.challenges

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.challenge.*
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

/** The competition hub is distinct from official workshops, which remain freely accessible. */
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
    LaunchedEffect(Unit) { if (state.signedIn) model.history() }
    WorkshopPage(
        header = {
            WorkshopHeader(stringResource(Res.string.social_challenges), onBack)
        }
    ) {
        PaddedCard(tint = Ink.canvasWarm) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                WorkshopArt(Illustration.Challenge, Modifier.size(CHALLENGE_ART))
                Column(Modifier.weight(1f)) {
                    Txt(stringResource(Res.string.social_create_challenge), Type.displayLg)
                    Txt(stringResource(Res.string.social_challenge_rules), Type.caption, Ink.ink2)
                }
            }
            PushButton(
                stringResource(
                    if (!state.signedIn) Res.string.social_sign_in
                    else if (!state.hasIdentity) Res.string.social_identity
                    else Res.string.social_create_challenge
                ),
                { if (state.hasIdentity) creating = true else onAccount() },
                Modifier.fillMaxWidth(),
                enabled = !state.loading,
            )
        }
        QuietButton(
            stringResource(Res.string.social_my_leagues),
            onLeagues,
            Modifier.fillMaxWidth(),
        )
        SocialProblem(state.problem, state.loading) { model.history() }
        state.invitations.forEach { invitation ->
            val words =
                challengeWords(
                    invitation.preview.theme,
                    invitation.preview.kind,
                    invitation.preview.labCount,
                    invitation.preview.difficulty,
                )
            PaddedCard(tint = Ink.mintLight) {
                Txt(stringResource(Res.string.social_invitation), Type.captionStrong, Ink.mintDark)
                Txt(words.title.resolve(), Type.title)
                Txt(words.summary.resolve(), Type.caption, Ink.ink2)
                PushButton(
                    stringResource(Res.string.social_accept),
                    { model.accept(invitation.id, onOpen) },
                    enabled = !state.loading,
                )
                QuietButton(
                    stringResource(Res.string.social_decline),
                    { model.decline(invitation.id) },
                    enabled = !state.loading,
                )
            }
        }
        Txt(stringResource(Res.string.social_my_challenges), Type.title)
        if (state.history.isEmpty() && !state.loading)
            Txt(stringResource(Res.string.social_no_challenges), Type.body, Ink.ink2)
        state.history.forEach { entry ->
            val challenge = entry.challenge
            val words = challenge.words()
            PaddedCard(Modifier.clickable(role = Role.Button) { onOpen(challenge.id) }) {
                Txt(words.title.resolve(), Type.title)
                Txt(words.summary.resolve(), Type.caption, Ink.ink2)
                LabCompletion(entry.attempt.completedLabs, challenge.labCount)
            }
        }
        if (state.next != null)
            QuietButton(
                stringResource(Res.string.social_more),
                { model.history(true) },
                enabled = !state.loading,
            )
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

/** A single challenge, including all pinned lab positions and the authoritative standings. */
@Composable
fun ChallengeScreen(
    id: String,
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    onRematch: (String) -> Unit,
    model: ChallengesViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(id) { model.open(id) }
    WorkshopPage(
        header = {
            WorkshopHeader(stringResource(Res.string.social_challenges), onBack)
        }
    ) {
        SocialProblem(state.problem, state.loading) { model.open(id) }
        val challenge = state.challenge
        if (challenge == null) {
            if (!state.loading && state.problem == null)
                Txt(stringResource(Res.string.social_challenge_unavailable), Type.body)
            return@WorkshopPage
        }
        val words = challenge.words()
        val attempt = state.attempt
        val now = Clock.System.now()
        PaddedCard(tint = Ink.brandLight) {
            WorkshopArt(Illustration.Challenge, Modifier.size(CHALLENGE_ART))
            Txt(words.title.resolve(), Type.displayLg)
            Txt(words.description.resolve(), Type.body, Ink.ink2)
            Txt(words.kindNote.resolve(), Type.captionStrong, Ink.brandDark)
            if (attempt != null) LabCompletion(attempt.completedLabs, challenge.labCount)
            if (
                attempt != null &&
                    challenge.isLive(now) &&
                    attempt.state != AttemptState.FINISHED &&
                    attempt.state != AttemptState.WITHDRAWN
            )
                PushButton(
                    stringResource(
                        if (attempt.completedLabs > 0) Res.string.social_continue
                        else Res.string.social_play
                    ),
                    { onPlay(id) },
                    Modifier.fillMaxWidth(),
                )
            if (model.uid == challenge.creatorId && challenge.isLive(now) && !challenge.isFull)
                QuietButton(
                    stringResource(Res.string.social_challenge_link),
                    { model.invite(challenge) },
                    Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                )
            if (attempt?.state == AttemptState.FINISHED && challenge.kind == ChallengeKind.RANKED)
                QuietButton(
                    stringResource(Res.string.social_rematch),
                    { model.rematch(id, onRematch) },
                    Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                )
        }
        challenge.sequence.labs.forEachIndexed { index, lab ->
            PaddedCard(padding = Space.md) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    NumberBadge((index + 1).toString())
                    Txt(
                        model.labTitle(lab.id) ?: stringResource(Res.string.social_open_lab),
                        Type.bodyStrong,
                        modifier = Modifier.weight(1f),
                    )
                    if (index < (attempt?.completedLabs ?: 0))
                        StarRow(attempt?.stars?.getOrNull(index) ?: 0)
                }
            }
        }
        Txt(
            stringResource(
                if (challenge.kind == ChallengeKind.RANKED) Res.string.social_standings
                else Res.string.social_friendly_results
            ),
            Type.title,
        )
        if (state.standings.isEmpty())
            Txt(stringResource(Res.string.social_no_results), Type.caption)
        state.standings.forEach { standing ->
            val result = standing.attempt
            PaddedCard(tint = if (result.uid == model.uid) Ink.selectedFill else Ink.surface) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    if (challenge.kind == ChallengeKind.RANKED)
                        Txt(standing.place.toString(), Type.number)
                    Column(Modifier.weight(1f)) {
                        LearnerName(state.learners[result.uid])
                        Txt(
                            stringResource(
                                Res.string.social_completed,
                                result.completedLabs,
                                challenge.labCount,
                            ),
                            Type.caption,
                            Ink.ink2,
                        )
                    }
                    Txt(
                        stringResource(Res.string.social_stars_count, result.totalStars),
                        Type.captionStrong,
                    )
                }
                if (result.uid != model.uid && state.learners[result.uid] != null)
                    LearnerSafetyLink(result.uid) { model.open(id) }
            }
        }
        if (state.nextStanding != null)
            QuietButton(
                stringResource(Res.string.social_more),
                { model.moreStandings(id) },
                enabled = !state.loading,
            )
    }
    state.link?.let { ShareLinkDialog(it, model::clearLink) }
}

private val CHALLENGE_ART = 86.dp

private fun Challenge.words() = challengeWords(theme, kind, labCount, sequence.difficulty)
