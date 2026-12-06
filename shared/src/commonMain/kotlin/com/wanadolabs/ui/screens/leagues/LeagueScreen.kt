package com.wanadolabs.ui.screens.leagues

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.screens.challenges.ChallengeForm
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

/** A league round and cumulative standings show confirmed scientific results, not a local mock. */
@Composable
fun LeagueScreen(
    id: String,
    onBack: () -> Unit,
    onPlay: (String, String) -> Unit,
    onChallenge: (String) -> Unit,
    model: LeagueViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    var openingRound by remember { mutableStateOf(false) }
    var opponent by remember { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var roundBoard by remember { mutableStateOf(false) }
    LaunchedEffect(id) { model.open(id) }
    WorkshopPage(
        header = {
            WorkshopHeader(stringResource(Res.string.social_leagues), onBack)
        }
    ) {
        SocialProblem(state.problem, state.loading) { model.open(id) }
        val league = state.league ?: return@WorkshopPage
        val owner = model.uid == league.ownerId
        val round = state.round
        val open = round?.isOpenAt(Clock.System.now()) == true
        PaddedCard(tint = Ink.mintLight) {
            LeagueEmblemMark(league.details.emblem, LEAGUE_ART)
            Txt(league.details.name, Type.displayLg)
            Txt(
                stringResource(Res.string.social_members, league.memberCount),
                Type.caption,
                Ink.ink2,
            )
            if (league.details.description.isNotBlank()) Txt(league.details.description, Type.body)
            if (owner && !league.isFull)
                QuietButton(
                    stringResource(Res.string.social_league_link),
                    { model.invite(league) },
                    Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                )
        }
        PaddedCard(tint = Ink.canvasWarm) {
            Txt(
                if (round == null) stringResource(Res.string.social_no_round)
                else stringResource(Res.string.social_round, round.number),
                Type.title,
            )
            if (round != null) {
                LabCompletion(state.attempt?.completedLabs ?: 0, round.sequence.labs.size)
                if (
                    open &&
                        model.uid in round.eligible &&
                        state.attempt?.state != AttemptState.FINISHED
                )
                    PushButton(
                        stringResource(Res.string.social_play_round),
                        { onPlay(id, round.id) },
                        Modifier.fillMaxWidth(),
                        enabled = !state.loading,
                    )
                if (!open)
                    Txt(stringResource(Res.string.social_round_closed), Type.caption, Ink.ink2)
            }
            if (owner && !open)
                PushButton(
                    stringResource(Res.string.social_open_round),
                    { openingRound = true },
                    Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                )
        }
        SegmentedSwitch(
            listOf(false, true),
            roundBoard,
            {
                stringResource(
                    if (it) Res.string.social_round_standings else Res.string.social_standings
                )
            },
            { roundBoard = it },
            Modifier.fillMaxWidth(),
        )
        if (!roundBoard) {
            state.standings.forEach { standing ->
                val member = standing.entry
                PaddedCard(tint = if (member.uid == model.uid) Ink.selectedFill else Ink.surface) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.md),
                    ) {
                        Txt(standing.place.toString(), Type.number)
                        Column(Modifier.weight(1f)) {
                            LearnerName(state.learners[member.uid])
                            Txt(
                                stringResource(Res.string.social_points, member.points),
                                Type.caption,
                                Ink.ink2,
                            )
                        }
                        if (member.role == com.wanadolabs.data.league.LeagueRole.OWNER)
                            Txt(stringResource(Res.string.social_owner), Type.caption)
                    }
                    if (member.uid != model.uid && state.learners[member.uid] != null) {
                        LinkButton(
                            stringResource(Res.string.social_create_challenge),
                            { opponent = member.uid },
                            style = Type.captionStrong,
                        )
                        LearnerSafetyLink(member.uid) { model.open(id) }
                    }
                }
            }
            if (state.nextStanding != null)
                QuietButton(
                    stringResource(Res.string.social_more),
                    { model.moreStandings(id) },
                    enabled = !state.loading,
                )
        } else {
            if (state.roundStandings.isEmpty())
                Txt(stringResource(Res.string.social_no_results), Type.body, Ink.ink2)
            state.roundStandings.forEach { standing ->
                PaddedCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.md),
                    ) {
                        Txt(standing.place.toString(), Type.number)
                        Column(Modifier.weight(1f)) {
                            LearnerName(state.learners[standing.entry.uid])
                            Txt(
                                stringResource(
                                    Res.string.social_completed,
                                    standing.entry.completedLabs,
                                    round?.sequence?.labs?.size ?: 0,
                                ),
                                Type.caption,
                                Ink.ink2,
                            )
                        }
                        Txt(
                            stringResource(
                                Res.string.social_stars_count,
                                standing.entry.totalStars,
                            ),
                            Type.captionStrong,
                        )
                    }
                }
            }
            if (state.nextRoundStanding != null && round != null)
                QuietButton(
                    stringResource(Res.string.social_more),
                    { model.moreRound(id, round.id) },
                    enabled = !state.loading,
                )
        }
        LinkButton(stringResource(Res.string.social_leave), { leaving = true }, color = Ink.bad)
    }
    if (openingRound)
        ChallengeForm(
            stringResource(Res.string.social_open_round),
            state.loading,
            { openingRound = false },
        ) {
            openingRound = false
            model.openRound(id, it)
        }
    opponent?.let { member ->
        ChallengeForm(
            stringResource(Res.string.social_create_challenge),
            state.loading,
            { opponent = null },
        ) {
            opponent = null
            model.challengeMember(id, member, it, onChallenge)
        }
    }
    if (leaving)
        WorkshopDialog(stringResource(Res.string.social_leave), { leaving = false }) {
            DialogActions(
                stringResource(Res.string.social_leave),
                {
                    leaving = false
                    model.leave(id, onBack)
                },
                stringResource(Res.string.social_cancel),
                { leaving = false },
                destructive = true,
            )
        }
    state.link?.let { ShareLinkDialog(it, model::clearLink) }
}
