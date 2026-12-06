package com.wanadolabs.ui.screens.challenges

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.challenge.Attempt
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.challenge.Challenge
import com.wanadolabs.data.challenge.ChallengeKind
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LabCompletion
import com.wanadolabs.ui.components.LearnerSafetyLink
import com.wanadolabs.ui.components.NumberBadge
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.ShareLinkDialog
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.StandingRow
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.components.words
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Clock
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_challenge_link
import wanadolabs.shared.generated.resources.social_challenge_unavailable
import wanadolabs.shared.generated.resources.social_challenges
import wanadolabs.shared.generated.resources.social_community_lab
import wanadolabs.shared.generated.resources.social_completed
import wanadolabs.shared.generated.resources.social_continue
import wanadolabs.shared.generated.resources.social_friendly_results
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_no_results
import wanadolabs.shared.generated.resources.social_play
import wanadolabs.shared.generated.resources.social_rematch
import wanadolabs.shared.generated.resources.social_standings
import wanadolabs.shared.generated.resources.social_stars_count

/**
 * One challenge: what it is, the learner's progress and their next step (play, invite, rematch),
 * its labs in order, and the standings.
 */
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
        header = { WorkshopHeader(stringResource(Res.string.social_challenges), onBack) }
    ) {
        SocialProblem(state.problem, state.loading) { model.open(id) }
        val challenge = state.challenge
        if (challenge == null) {
            if (!state.loading && state.problem == null)
                Txt(stringResource(Res.string.social_challenge_unavailable), Type.body)
            return@WorkshopPage
        }
        ChallengeSummary(challenge, state, model, onPlay, onRematch)
        ChallengeLabs(challenge, state.attempt, model)
        ChallengeStandings(challenge, state, model)
    }
    state.link?.let { ShareLinkDialog(it, model::clearLink) }
}

@Composable
private fun ChallengeSummary(
    challenge: Challenge,
    state: ChallengesUiState,
    model: ChallengesViewModel,
    onPlay: (String) -> Unit,
    onRematch: (String) -> Unit,
) {
    val words = challenge.words()
    val attempt = state.attempt
    val live = challenge.isLive(Clock.System.now())
    PaddedCard(tint = Ink.brandLight) {
        WorkshopArt(Illustration.Challenge, Modifier.size(CHALLENGE_ART))
        Txt(words.title.resolve(), Type.displayLg)
        Txt(words.description.resolve(), Type.body, Ink.ink2)
        Txt(words.kindNote.resolve(), Type.captionStrong, Ink.brandDark)
        if (attempt != null) LabCompletion(attempt.completedLabs, challenge.labCount)
        val playing =
            attempt?.state.let { it != AttemptState.FINISHED && it != AttemptState.WITHDRAWN }
        if (attempt != null && live && playing)
            PushButton(
                stringResource(
                    if (attempt.completedLabs > 0) Res.string.social_continue
                    else Res.string.social_play
                ),
                { onPlay(challenge.id) },
                Modifier.fillMaxWidth(),
            )
        if (model.uid == challenge.creatorId && live && !challenge.isFull)
            QuietButton(
                stringResource(Res.string.social_challenge_link),
                { model.invite(challenge) },
                Modifier.fillMaxWidth(),
                enabled = !state.loading,
            )
        if (attempt?.state == AttemptState.FINISHED && challenge.kind == ChallengeKind.RANKED)
            QuietButton(
                stringResource(Res.string.social_rematch),
                { model.rematch(challenge.id, onRematch) },
                Modifier.fillMaxWidth(),
                enabled = !state.loading,
            )
    }
}

/** The challenge's labs in order, with the stars of each one the learner finished. */
@Composable
private fun ChallengeLabs(
    challenge: Challenge,
    attempt: Attempt?,
    model: ChallengesViewModel,
) {
    WorkshopCard(Modifier.fillMaxWidth()) {
        challenge.sequence.labs.forEachIndexed { index, lab ->
            if (index > 0) HairlineDivider()
            Row(
                Modifier.fillMaxWidth()
                    .heightIn(min = LAB_ROW)
                    .padding(horizontal = Space.md, vertical = Space.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                NumberBadge((index + 1).toString())
                Txt(
                    model.labTitle(lab.id) ?: stringResource(Res.string.social_community_lab),
                    Type.bodyStrong,
                    modifier = Modifier.weight(1f),
                )
                if (attempt != null && index < attempt.completedLabs)
                    StarRow(attempt.stars.getOrNull(index) ?: 0)
            }
        }
    }
}

@Composable
private fun ChallengeStandings(
    challenge: Challenge,
    state: ChallengesUiState,
    model: ChallengesViewModel,
) {
    val ranked = challenge.kind == ChallengeKind.RANKED
    Txt(
        stringResource(
            if (ranked) Res.string.social_standings else Res.string.social_friendly_results
        ),
        Type.title,
    )
    if (state.standings.isEmpty()) {
        Txt(stringResource(Res.string.social_no_results), Type.caption)
        return
    }
    WorkshopCard(Modifier.fillMaxWidth()) {
        state.standings.forEachIndexed { index, standing ->
            if (index > 0) HairlineDivider()
            val result = standing.attempt
            val learner = state.learners[result.uid]
            val own = result.uid == model.uid
            StandingRow(
                place = standing.place.takeIf { ranked },
                learner = learner,
                detail =
                    stringResource(
                        Res.string.social_completed,
                        result.completedLabs,
                        challenge.labCount,
                    ),
                score =
                    pluralStringResource(
                        Res.plurals.social_stars_count,
                        result.totalStars,
                        result.totalStars,
                    ),
                own = own,
            ) {
                if (!own && learner != null)
                    LearnerSafetyLink(result.uid) { model.open(challenge.id) }
            }
        }
    }
    if (state.nextStanding != null)
        QuietButton(
            stringResource(Res.string.social_more),
            { model.moreStandings(challenge.id) },
            enabled = !state.loading,
        )
}

/** A lab row's least height, as a chapter's lab rows. */
private val LAB_ROW = 48.dp
