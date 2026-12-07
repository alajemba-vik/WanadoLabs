package com.wanadolabs.ui.screens.challenges

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import com.wanadolabs.data.challenge.Attempt
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.challenge.Challenge
import com.wanadolabs.data.challenge.ChallengeKind
import com.wanadolabs.data.challenge.ChallengeState
import com.wanadolabs.data.challenge.ChallengeStatus
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.EmptyState
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LabCompletion
import com.wanadolabs.ui.components.LearnerMenu
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.NumberBadge
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.Pill
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.ShareLinkDialog
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.StandingRow
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Tone
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.clockLabel
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.components.words
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Clock
import kotlin.time.Instant
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.challenge_awaiting_participants
import wanadolabs.shared.generated.resources.challenge_empty_results_note
import wanadolabs.shared.generated.resources.challenge_empty_results_title
import wanadolabs.shared.generated.resources.challenge_experiments
import wanadolabs.shared.generated.resources.challenge_personal_finished
import wanadolabs.shared.generated.resources.challenge_results_expired
import wanadolabs.shared.generated.resources.challenge_results_final
import wanadolabs.shared.generated.resources.challenge_results_live
import wanadolabs.shared.generated.resources.social_cancel_challenge
import wanadolabs.shared.generated.resources.social_cancel_challenge_note
import wanadolabs.shared.generated.resources.social_challenge_cancelled
import wanadolabs.shared.generated.resources.social_challenge_left
import wanadolabs.shared.generated.resources.social_challenge_link
import wanadolabs.shared.generated.resources.social_challenge_unavailable
import wanadolabs.shared.generated.resources.social_challenges
import wanadolabs.shared.generated.resources.social_community_lab
import wanadolabs.shared.generated.resources.social_completed
import wanadolabs.shared.generated.resources.social_continue
import wanadolabs.shared.generated.resources.social_friendly_results
import wanadolabs.shared.generated.resources.social_keep_challenge
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_play
import wanadolabs.shared.generated.resources.social_rematch
import wanadolabs.shared.generated.resources.social_stars_count
import wanadolabs.shared.generated.resources.social_stars_time
import wanadolabs.shared.generated.resources.social_withdraw
import wanadolabs.shared.generated.resources.social_withdraw_note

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
    val opened = state.challenge
    WorkshopPage(
        header = { WorkshopHeader(stringResource(Res.string.social_challenges), onBack) },
        aside =
            opened?.let { challenge ->
                { ChallengeSummary(challenge, state, model, onPlay, onRematch) }
            },
        asideFirstWhenStacked = true,
    ) {
        SocialProblem(state.problem, state.loading) { model.open(id) }
        val challenge = state.challenge
        if (challenge == null) {
            if (!state.loading && state.problem == null)
                Txt(stringResource(Res.string.social_challenge_unavailable), Type.body)
            return@WorkshopPage
        }
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Txt(stringResource(Res.string.challenge_experiments), Type.title)
            ChallengeLabs(challenge, state.attempt, model)
        }
        ChallengeStandings(challenge, state, model)
    }
    state.link?.let { ShareLinkDialog(it, onClose = model::clearLink) }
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
    val now = Clock.System.now()
    val phase = challenge.state(now)
    val live = challenge.isLive(now)
    val finished = attempt?.state == AttemptState.FINISHED
    PaddedCard(tint = if (finished) Ink.goodLight else Ink.brandLight) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            WorkshopArt(Illustration.Challenge, Modifier.size(CHALLENGE_ART))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(words.title.resolve(), Type.displayLg)
                Txt(words.kindNote.resolve(), Type.captionStrong, Ink.brandDark)
            }
        }
        when (phase) {
            ChallengeState.COMPLETED ->
                Pill(stringResource(Res.string.challenge_results_final), tone = Tone.Good)
            ChallengeState.EXPIRED -> Pill(stringResource(Res.string.challenge_results_expired))
            ChallengeState.AWAITING_PARTICIPANTS ->
                Pill(stringResource(Res.string.challenge_awaiting_participants))
            ChallengeState.ACTIVE -> Pill(stringResource(Res.string.challenge_results_live))
            ChallengeState.CANCELLED -> Unit
        }
        if (finished)
            Txt(stringResource(Res.string.challenge_personal_finished), Type.title, Ink.mintDark)
        Txt(words.description.resolve(), Type.body, Ink.ink2)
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
        LeaveOrCancel(challenge, attempt, model)
    }
}

/** What ending one's part in the challenge means here: cancelling it or leaving it. */
internal enum class Ending(val label: StringResource, val note: StringResource) {
    CANCEL(Res.string.social_cancel_challenge, Res.string.social_cancel_challenge_note),
    WITHDRAW(Res.string.social_withdraw, Res.string.social_withdraw_note),
}

/**
 * The creator may cancel the challenge while nobody has finished; anyone still playing may leave
 * it. Each asks first. A cancelled or left challenge says so instead.
 */
@Composable
private fun LeaveOrCancel(
    challenge: Challenge,
    attempt: Attempt?,
    model: ChallengesViewModel,
) {
    val ended =
        when {
            challenge.status == ChallengeStatus.CANCELLED -> Res.string.social_challenge_cancelled
            attempt?.state == AttemptState.WITHDRAWN -> Res.string.social_challenge_left
            else -> null
        }
    if (ended != null) {
        Txt(stringResource(ended), Type.caption, Ink.ink2)
        return
    }
    val ending = endingFor(challenge, attempt, model.uid, Clock.System.now()) ?: return
    var asking by remember(challenge.id) { mutableStateOf(false) }
    LinkButton(
        stringResource(ending.label),
        { asking = true },
        color = Ink.brandDark,
        style = Type.captionStrong,
    )
    if (asking)
        WorkshopDialog(stringResource(ending.label), { asking = false }) {
            Txt(stringResource(ending.note), Type.body, Ink.ink2)
            DialogActions(
                stringResource(ending.label),
                {
                    asking = false
                    when (ending) {
                        Ending.CANCEL -> model.cancel(challenge.id)
                        Ending.WITHDRAW -> model.withdraw(challenge.id)
                    }
                },
                stringResource(Res.string.social_keep_challenge),
                { asking = false },
                destructive = true,
            )
        }
}

/**
 * Which ending learner [uid] is offered: none unless they have an attempt they are still playing in
 * a live challenge (a reader who only opened the link has nothing to leave); the creator cancels
 * while nobody has finished, everyone else leaves.
 */
internal fun endingFor(
    challenge: Challenge,
    attempt: Attempt?,
    uid: String?,
    now: Instant,
): Ending? {
    val state = attempt?.state ?: return null
    return when {
        state == AttemptState.FINISHED || state == AttemptState.WITHDRAWN -> null
        !challenge.isLive(now) -> null
        uid == challenge.creatorId && challenge.finishedCount == 0 -> Ending.CANCEL
        else -> Ending.WITHDRAW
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
    val resultsFinal =
        challenge.state(Clock.System.now()) in
            setOf(ChallengeState.COMPLETED, ChallengeState.EXPIRED)
    Txt(
        stringResource(
            if (resultsFinal) Res.string.challenge_results_final
            else if (ranked) Res.string.challenge_results_live
            else Res.string.social_friendly_results
        ),
        Type.title,
    )
    if (state.standings.isEmpty()) {
        if (!state.loading && state.problem == null)
            EmptyState(
                art = null,
                text = stringResource(Res.string.challenge_empty_results_note),
                title = stringResource(Res.string.challenge_empty_results_title),
                compact = true,
            )
        return
    }
    val places = state.standings.map { it.place }
    WorkshopCard(Modifier.fillMaxWidth()) {
        state.standings.forEachIndexed { index, standing ->
            if (index > 0) HairlineDivider()
            val result = standing.attempt
            val learner = state.learners[result.uid]
            val own = result.uid == model.uid
            val stars =
                pluralStringResource(
                    Res.plurals.social_stars_count,
                    result.totalStars,
                    result.totalStars,
                )
            StandingRow(
                place = places[index].takeIf { ranked },
                learner = learner,
                detail =
                    stringResource(
                        Res.string.social_completed,
                        result.completedLabs,
                        challenge.labCount,
                    ),
                score =
                    result.time?.let {
                        stringResource(Res.string.social_stars_time, stars, it.clockLabel())
                    } ?: stars,
                own = own,
                menu =
                    learner
                        ?.takeIf { !own }
                        ?.let { other ->
                            {
                                LearnerMenu(
                                    result.uid,
                                    other.displayName,
                                    onBlocked = { model.open(challenge.id) },
                                )
                            }
                        },
            )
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
