package com.wanadolabs.ui.screens.leagues

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.league.League
import com.wanadolabs.data.league.LeagueRole
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.LabCompletion
import com.wanadolabs.ui.components.LearnerAction
import com.wanadolabs.ui.components.LearnerMenu
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.Pill
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SegmentedSwitch
import com.wanadolabs.ui.components.ShareLinkDialog
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.StandingRow
import com.wanadolabs.ui.components.Tone
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.clockLabel
import com.wanadolabs.ui.screens.challenges.ChallengeForm
import com.wanadolabs.ui.screens.challenges.ChallengeFormKind
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Clock
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.league_personal_finished
import wanadolabs.shared.generated.resources.league_round_results_final
import wanadolabs.shared.generated.resources.league_round_results_live
import wanadolabs.shared.generated.resources.social_cancel
import wanadolabs.shared.generated.resources.social_challenge_named
import wanadolabs.shared.generated.resources.social_completed
import wanadolabs.shared.generated.resources.social_create_challenge
import wanadolabs.shared.generated.resources.social_league_link
import wanadolabs.shared.generated.resources.social_leagues
import wanadolabs.shared.generated.resources.social_leave
import wanadolabs.shared.generated.resources.social_leave_league
import wanadolabs.shared.generated.resources.social_leave_league_note
import wanadolabs.shared.generated.resources.social_members
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_no_results
import wanadolabs.shared.generated.resources.social_no_round
import wanadolabs.shared.generated.resources.social_no_round_member
import wanadolabs.shared.generated.resources.social_open_round
import wanadolabs.shared.generated.resources.social_owner
import wanadolabs.shared.generated.resources.social_play_round
import wanadolabs.shared.generated.resources.social_points
import wanadolabs.shared.generated.resources.social_round
import wanadolabs.shared.generated.resources.social_round_closed
import wanadolabs.shared.generated.resources.social_round_generating
import wanadolabs.shared.generated.resources.social_round_standings
import wanadolabs.shared.generated.resources.social_standings
import wanadolabs.shared.generated.resources.social_stars_count
import wanadolabs.shared.generated.resources.social_stars_time

/** Which standings a league page shows. */
private enum class LeagueBoard {
    /** The whole league, by league points. */
    LEAGUE,

    /** The current round, by labs finished and stars. */
    ROUND,
}

/**
 * One league: its card (with an invitation link for the owner), the current round, the league's or
 * the round's standings, and leaving. A member can challenge another member from the standings.
 */
@Composable
fun LeagueScreen(
    id: String,
    onBack: () -> Unit,
    onPlay: (String, String) -> Unit,
    onChallenge: (String) -> Unit,
    onLeft: () -> Unit,
    model: LeagueViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    var openingRound by remember { mutableStateOf(false) }
    var opponent by remember { mutableStateOf<String?>(null) }
    var leaving by remember { mutableStateOf(false) }
    var board by rememberSaveable { mutableStateOf(LeagueBoard.LEAGUE) }
    LaunchedEffect(id) {
        model.open(id)
        model.watch(id)
    }
    val opened = state.league
    WorkshopPage(
        header = { WorkshopHeader(stringResource(Res.string.social_leagues), onBack) },
        aside =
            opened?.let { league ->
                {
                    LeagueCard(league, state, model)
                    RoundCard(league, state, model, onPlay) { openingRound = true }
                }
            },
        asideFirstWhenStacked = true,
    ) {
        SocialProblem(state.problem, state.loading) { model.open(id) }
        if (state.league == null) return@WorkshopPage
        SegmentedSwitch(
            LeagueBoard.entries,
            board,
            {
                stringResource(
                    when (it) {
                        LeagueBoard.LEAGUE -> Res.string.social_standings
                        LeagueBoard.ROUND -> Res.string.social_round_standings
                    }
                )
            },
            { board = it },
            Modifier.fillMaxWidth(),
        )
        when (board) {
            LeagueBoard.LEAGUE -> LeagueStandings(id, state, model) { opponent = it }
            LeagueBoard.ROUND -> RoundStandings(id, state, model)
        }
        LinkButton(
            stringResource(Res.string.social_leave),
            { leaving = true },
            color = Ink.brandDark,
        )
    }
    if (openingRound)
        ChallengeForm(
            stringResource(Res.string.social_open_round),
            state.loading,
            { openingRound = false },
            ChallengeFormKind.LEAGUE_ROUND,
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
        WorkshopDialog(stringResource(Res.string.social_leave_league), { leaving = false }) {
            Txt(stringResource(Res.string.social_leave_league_note), Type.body, Ink.ink2)
            DialogActions(
                stringResource(Res.string.social_leave),
                {
                    leaving = false
                    model.leave(id, onLeft)
                },
                stringResource(Res.string.social_cancel),
                { leaving = false },
                destructive = true,
            )
        }
    state.link?.let { ShareLinkDialog(it, onClose = model::clearLink) }
}

@Composable
private fun LeagueCard(
    league: League,
    state: LeagueUiState,
    model: LeagueViewModel,
) {
    PaddedCard(tint = Ink.mintLight) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            LeagueEmblemMark(league.details.emblem, LEAGUE_ART)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(league.details.name, Type.displayLg)
                Txt(
                    pluralStringResource(
                        Res.plurals.social_members,
                        league.memberCount,
                        league.memberCount,
                    ),
                    Type.caption,
                    Ink.ink2,
                )
            }
        }
        if (league.details.description.isNotBlank()) Txt(league.details.description, Type.body)
        if (model.uid == league.ownerId && !league.isFull)
            QuietButton(
                stringResource(Res.string.social_league_link),
                { model.invite(league) },
                Modifier.fillMaxWidth(),
                enabled = !state.loading,
            )
    }
}

/** The current round: progress and Play while it is open; the owner opens the next one. */
@Composable
private fun RoundCard(
    league: League,
    state: LeagueUiState,
    model: LeagueViewModel,
    onPlay: (String, String) -> Unit,
    onOpenRound: () -> Unit,
) {
    val round = state.round
    val open = round?.isOpenAt(Clock.System.now()) == true
    val finished = state.attempt?.state == AttemptState.FINISHED
    PaddedCard(tint = if (finished) Ink.goodLight else Ink.surface) {
        val owner = model.uid == league.ownerId
        if (round == null) {
            Txt(stringResource(Res.string.social_no_round), Type.body, Ink.ink2)
            // Only the owner starts rounds: a member learns why there is nothing to press.
            if (!owner)
                Txt(stringResource(Res.string.social_no_round_member), Type.caption, Ink.ink2)
        } else {
            Txt(stringResource(Res.string.social_round, round.number), Type.title)
            Pill(
                stringResource(
                    if (open) Res.string.league_round_results_live
                    else Res.string.league_round_results_final
                ),
                tone = if (open) Tone.Quiet else Tone.Good,
            )
            if (finished)
                Txt(stringResource(Res.string.league_personal_finished), Type.title, Ink.mintDark)
            LabCompletion(state.attempt?.completedLabs ?: 0, round.sequence.labs.size)
            // Any member may play an open round, whenever they joined the league.
            val playable = state.attempt?.state != AttemptState.FINISHED
            if (open && playable)
                PushButton(
                    stringResource(Res.string.social_play_round),
                    { onPlay(league.id, round.id) },
                    Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                )
            if (!open) Txt(stringResource(Res.string.social_round_closed), Type.caption, Ink.ink2)
        }
        if (owner && !open)
            PushButton(
                stringResource(
                    if (state.openingRound) Res.string.social_round_generating
                    else Res.string.social_open_round
                ),
                onOpenRound,
                Modifier.fillMaxWidth(),
                enabled = !state.loading,
            )
    }
}

@Composable
private fun LeagueStandings(
    id: String,
    state: LeagueUiState,
    model: LeagueViewModel,
    onChallenge: (String) -> Unit,
) {
    if (state.standings.isEmpty()) {
        if (!state.loading && state.problem == null)
            Txt(stringResource(Res.string.social_no_results), Type.body, Ink.ink2)
        return
    }
    val places = state.standings.map { it.place }
    // Before anyone scores, every member would share first place: places show once there is a lead.
    val ranked = state.standings.any { it.entry.points > 0 }
    WorkshopCard(Modifier.fillMaxWidth()) {
        state.standings.forEachIndexed { index, standing ->
            if (index > 0) HairlineDivider()
            val member = standing.entry
            val learner = state.learners[member.uid]
            val own = member.uid == model.uid
            StandingRow(
                place = places[index].takeIf { ranked },
                learner = learner,
                detail =
                    if (member.role == LeagueRole.OWNER) stringResource(Res.string.social_owner)
                    else null,
                score =
                    pluralStringResource(Res.plurals.social_points, member.points, member.points),
                own = own,
                menu =
                    learner
                        ?.takeIf { !own }
                        ?.let { other ->
                            {
                                LearnerMenu(
                                    member.uid,
                                    other.displayName,
                                    { model.open(id) },
                                    listOf(
                                        LearnerAction(
                                            stringResource(
                                                Res.string.social_challenge_named,
                                                other.displayName,
                                            )
                                        ) {
                                            onChallenge(member.uid)
                                        }
                                    ),
                                )
                            }
                        },
            )
        }
    }
    if (state.nextStanding != null)
        QuietButton(
            stringResource(Res.string.social_more),
            { model.moreStandings(id) },
            enabled = !state.loading,
        )
}

@Composable
private fun RoundStandings(
    id: String,
    state: LeagueUiState,
    model: LeagueViewModel,
) {
    val round = state.round
    if (round == null || state.roundStandings.isEmpty()) {
        if (!state.loading && state.problem == null)
            Txt(stringResource(Res.string.social_no_results), Type.body, Ink.ink2)
        return
    }
    val places = state.roundStandings.map { it.place }
    // Before anyone finishes a lab, every entrant would share first place.
    val ranked = state.roundStandings.any { it.entry.completedLabs > 0 }
    WorkshopCard(Modifier.fillMaxWidth()) {
        state.roundStandings.forEachIndexed { index, standing ->
            if (index > 0) HairlineDivider()
            val attempt = standing.entry
            val stars =
                pluralStringResource(
                    Res.plurals.social_stars_count,
                    attempt.totalStars,
                    attempt.totalStars,
                )
            StandingRow(
                place = places[index].takeIf { ranked },
                learner = state.learners[attempt.uid],
                detail =
                    stringResource(
                        Res.string.social_completed,
                        attempt.completedLabs,
                        round.sequence.labs.size,
                    ),
                score =
                    attempt.time?.let {
                        stringResource(Res.string.social_stars_time, stars, it.clockLabel())
                    } ?: stars,
                own = attempt.uid == model.uid,
            )
        }
    }
    if (state.nextRoundStanding != null)
        QuietButton(
            stringResource(Res.string.social_more),
            { model.moreRound(id, round.id) },
            enabled = !state.loading,
        )
}
