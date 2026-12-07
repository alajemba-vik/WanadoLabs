package com.wanadolabs.ui.screens.leagues

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.AppConfig
import com.wanadolabs.data.league.League
import com.wanadolabs.data.league.LeagueDetails
import com.wanadolabs.data.league.LeagueEmblem
import com.wanadolabs.data.league.LeaguePolicy
import com.wanadolabs.ui.components.EmptyState
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.InvitationAnswer
import com.wanadolabs.ui.components.ListGroup
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.NavigationRow
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SegmentedSwitch
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.screens.ParticipationStep
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.league_empty_title
import wanadolabs.shared.generated.resources.league_hero_title
import wanadolabs.shared.generated.resources.social_emblem_atom
import wanadolabs.shared.generated.resources.social_emblem_bolt
import wanadolabs.shared.generated.resources.social_emblem_chip
import wanadolabs.shared.generated.resources.social_emblem_flask
import wanadolabs.shared.generated.resources.social_emblem_gear
import wanadolabs.shared.generated.resources.social_emblem_magnet
import wanadolabs.shared.generated.resources.social_emblem_prism
import wanadolabs.shared.generated.resources.social_emblem_rocket
import wanadolabs.shared.generated.resources.social_invitation
import wanadolabs.shared.generated.resources.social_league_create
import wanadolabs.shared.generated.resources.social_league_description
import wanadolabs.shared.generated.resources.social_league_emblem
import wanadolabs.shared.generated.resources.social_league_name
import wanadolabs.shared.generated.resources.social_league_round_points
import wanadolabs.shared.generated.resources.social_leagues
import wanadolabs.shared.generated.resources.social_members
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_my_leagues
import wanadolabs.shared.generated.resources.social_new_league
import wanadolabs.shared.generated.resources.social_no_leagues
import wanadolabs.shared.generated.resources.social_players

/**
 * My leagues: private leagues the learner belongs to, invitations waiting, and starting a league
 * (its creator is its owner and first member). On a desktop the "Start a league" card sits in the
 * rail.
 */
@Composable
fun LeaguesScreen(
    onBack: () -> Unit,
    onAccount: () -> Unit,
    onOpen: (String) -> Unit,
    model: LeagueViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        model.refresh()
        model.watchLeagues()
    }
    WorkshopPage(
        header = { WorkshopHeader(stringResource(Res.string.social_my_leagues), onBack) },
        aside =
            if (state.leagues.isNotEmpty())
                ({ NewLeagueCard(state, onAccount) { creating = true } })
            else null,
        centerContent = state.leagues.isEmpty(),
    ) {
        SocialProblem(state.problem, state.loading) { model.refresh() }
        if (state.leagues.isEmpty()) NewLeagueCard(state, onAccount) { creating = true }
        if (AppConfig.ACTIVITY_CENTRE)
            state.invitations.forEach { invitation ->
                PaddedCard(tint = Ink.brandLight) {
                    Txt(stringResource(Res.string.social_invitation), Type.caption, Ink.brandDark)
                    Txt(invitation.leagueName, Type.title)
                    InvitationAnswer(
                        onAccept = { model.accept(invitation.id, onOpen) },
                        onDecline = { model.decline(invitation.id) },
                        enabled = !state.loading,
                    )
                }
            }
        if (state.step == ParticipationStep.READY) LeagueList(state, model, onOpen)
    }
    if (creating)
        LeagueForm({ creating = false }) { details, limit ->
            creating = false
            model.create(details, limit, onOpen)
        }
}

@Composable
private fun NewLeagueCard(
    state: LeagueUiState,
    onAccount: () -> Unit,
    onCreate: () -> Unit,
) {
    PaddedCard(tint = Ink.mintLight) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            WorkshopArt(Illustration.League, Modifier.size(LEAGUE_ART))
            Column(Modifier.weight(1f)) {
                Txt(stringResource(Res.string.league_hero_title), Type.title)
                Txt(
                    stringResource(Res.string.social_league_round_points),
                    Type.caption,
                    Ink.ink2,
                )
            }
        }
        PushButton(
            stringResource(state.step.action ?: Res.string.social_new_league),
            { if (state.step == ParticipationStep.READY) onCreate() else onAccount() },
            Modifier.fillMaxWidth(),
            enabled = !state.loading && state.step != ParticipationStep.CHECKING,
        )
    }
}

@Composable
private fun LeagueList(
    state: LeagueUiState,
    model: LeagueViewModel,
    onOpen: (String) -> Unit,
) {
    if (state.leagues.isEmpty()) {
        if (!state.loading && state.problem == null && state.invitations.isEmpty())
            EmptyState(
                art = null,
                text = stringResource(Res.string.social_no_leagues),
                title = stringResource(Res.string.league_empty_title),
            )
        return
    }
    ListGroup(stringResource(Res.string.social_leagues)) {
        state.leagues.forEachIndexed { index, league ->
            if (index > 0) HairlineDivider()
            NavigationRow(
                league.details.name,
                { onOpen(league.id) },
                detail =
                    pluralStringResource(
                        Res.plurals.social_members,
                        league.memberCount,
                        league.memberCount,
                    ),
                leading = { LeagueEmblemMark(league.details.emblem, Dim.iconButton) },
            )
        }
    }
    if (state.next != null)
        QuietButton(
            stringResource(Res.string.social_more),
            { model.refresh(append = true) },
            enabled = !state.loading,
        )
}

@Composable
private fun LeagueForm(onClose: () -> Unit, create: (LeagueDetails, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var emblem by remember { mutableStateOf(LeagueEmblem.ATOM) }
    var limit by remember { mutableIntStateOf(LEAGUE_SIZES[1]) }
    WorkshopDialog(stringResource(Res.string.social_new_league), onClose) {
        TextInput(
            stringResource(Res.string.social_league_name),
            name,
            { name = it.take(LeaguePolicy.NAME_LENGTH.last) },
            Modifier.fillMaxWidth(),
        )
        TextInput(
            stringResource(Res.string.social_league_description),
            description,
            { description = it.take(LeaguePolicy.DESCRIPTION_MAX) },
            Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 5,
        )
        Txt(stringResource(Res.string.social_league_emblem), Type.bodyStrong)
        EmblemPicker(emblem) { emblem = it }
        Txt(stringResource(Res.string.social_players), Type.bodyStrong)
        SegmentedSwitch(
            LEAGUE_SIZES,
            limit,
            { it.toString() },
            { limit = it },
            Modifier.fillMaxWidth(),
        )
        PushButton(
            stringResource(Res.string.social_league_create),
            { create(LeagueDetails(name.trim(), description.trim(), emblem), limit) },
            Modifier.fillMaxWidth(),
            enabled =
                LeaguePolicy.isValidName(name.trim()) &&
                    LeaguePolicy.isValidDescription(description.trim()),
        )
    }
}

/**
 * The league emblems in rows of four, the chosen one ticked. On a phone held sideways, where the
 * dialog is short, they sit in one row when it fits.
 */
@Composable
private fun EmblemPicker(chosen: LeagueEmblem, choose: (LeagueEmblem) -> Unit) {
    val sideways = LocalSideways.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = maxOf(1f, LocalDensity.current.fontScale)
        val columns =
            when {
                sideways && maxWidth >= EMBLEM_ROW_MIN * scale -> LeagueEmblem.entries.size
                maxWidth >= EMBLEM_GRID_MIN * scale -> EMBLEMS_PER_ROW
                else -> 2
            }
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            LeagueEmblem.entries.chunked(columns).forEach { group ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    group.forEach { option ->
                        Column(
                            Modifier.weight(1f)
                                .clip(RoundedCornerShape(Dim.radiusSm))
                                .background(if (option == chosen) Ink.selectedFill else Ink.surface)
                                .selectable(
                                    option == chosen,
                                    role = Role.RadioButton,
                                ) {
                                    choose(option)
                                }
                                .padding(vertical = Space.sm),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            Box(Modifier.size(Dim.iconButton)) {
                                LeagueEmblemMark(option, Dim.iconButton)
                                if (option == chosen)
                                    Box(
                                        Modifier.align(Alignment.BottomEnd)
                                            .background(
                                                Ink.surface,
                                                RoundedCornerShape(Dim.radiusSm),
                                            )
                                    ) {
                                        GlyphIcon(Glyph.Check, Dim.iconSm, Ink.brand)
                                    }
                            }
                            Txt(
                                stringResource(option.label()),
                                Type.navLabel,
                                if (option == chosen) Ink.brandDark else Ink.ink2,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The name of a league emblem. */
internal fun LeagueEmblem.label() =
    when (this) {
        LeagueEmblem.ATOM -> Res.string.social_emblem_atom
        LeagueEmblem.BOLT -> Res.string.social_emblem_bolt
        LeagueEmblem.FLASK -> Res.string.social_emblem_flask
        LeagueEmblem.GEAR -> Res.string.social_emblem_gear
        LeagueEmblem.MAGNET -> Res.string.social_emblem_magnet
        LeagueEmblem.CHIP -> Res.string.social_emblem_chip
        LeagueEmblem.ROCKET -> Res.string.social_emblem_rocket
        LeagueEmblem.PRISM -> Res.string.social_emblem_prism
    }

/** The member limits offered for a new league, up to the policy's largest. */
private val LEAGUE_SIZES = listOf(4, 8, 16, LeaguePolicy.MEMBER_LIMIT.last)

private const val EMBLEMS_PER_ROW = 4
private val EMBLEM_GRID_MIN = 288.dp

/** The least width for all eight emblems in one row: room for each label. */
private val EMBLEM_ROW_MIN = 576.dp

internal val LEAGUE_ART = 68.dp
