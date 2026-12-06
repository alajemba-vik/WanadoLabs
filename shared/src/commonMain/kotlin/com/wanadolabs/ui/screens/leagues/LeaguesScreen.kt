package com.wanadolabs.ui.screens.leagues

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
import com.wanadolabs.data.league.*
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

/** Private leagues only; creating one starts with its actual owner as the sole member. */
@Composable
fun LeaguesScreen(
    onBack: () -> Unit,
    onAccount: () -> Unit,
    onOpen: (String) -> Unit,
    model: LeagueViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (state.signedIn) model.refresh() }
    WorkshopPage(
        header = {
            WorkshopHeader(stringResource(Res.string.social_my_leagues), onBack)
        }
    ) {
        PaddedCard(tint = Ink.mintLight) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                WorkshopArt(Illustration.League, Modifier.size(LEAGUE_ART))
                Column(Modifier.weight(1f)) {
                    Txt(stringResource(Res.string.social_new_league), Type.displayLg)
                    Txt(
                        stringResource(Res.string.social_league_round_points),
                        Type.caption,
                        Ink.ink2,
                    )
                }
            }
            PushButton(
                stringResource(
                    if (!state.signedIn) Res.string.social_sign_in
                    else if (!state.hasIdentity) Res.string.social_identity
                    else Res.string.social_new_league
                ),
                { if (state.hasIdentity) creating = true else onAccount() },
                Modifier.fillMaxWidth(),
                enabled = !state.loading,
            )
        }
        SocialProblem(state.problem, state.loading) { model.refresh() }
        state.invitations.forEach { invitation ->
            PaddedCard(tint = Ink.brandLight) {
                Txt(stringResource(Res.string.social_invitation), Type.caption, Ink.brandDark)
                Txt(invitation.leagueName, Type.title)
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
        if (state.leagues.isEmpty() && !state.loading)
            Txt(stringResource(Res.string.social_no_leagues), Type.body, Ink.ink2)
        state.leagues.forEach { league ->
            PaddedCard(Modifier.clickable(role = Role.Button) { onOpen(league.id) }) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    LeagueEmblemMark(league.details.emblem, LEAGUE_ART)
                    Column(Modifier.weight(1f)) {
                        Txt(league.details.name, Type.title)
                        Txt(
                            stringResource(Res.string.social_members, league.memberCount),
                            Type.caption,
                            Ink.ink2,
                        )
                    }
                    GlyphIcon(Glyph.ChevronRight)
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
    if (creating)
        LeagueForm({ creating = false }) { details, limit ->
            creating = false
            model.create(details, limit, onOpen)
        }
}

@Composable
private fun LeagueForm(onClose: () -> Unit, create: (LeagueDetails, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var emblem by remember { mutableStateOf(LeagueEmblem.ATOM) }
    var limit by remember { mutableStateOf(8) }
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
        LeagueEmblem.entries.chunked(4).forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                group.forEach { option ->
                    Column(
                        Modifier.weight(1f).clickable(role = Role.RadioButton) { emblem = option },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        LeagueEmblemMark(option, com.wanadolabs.ui.theme.Dim.iconButton)
                        Txt(stringResource(option.label()), Type.navLabel, Ink.ink2)
                        if (emblem == option) GlyphIcon(Glyph.Check, color = Ink.mintDark)
                    }
                }
            }
        }
        Txt(stringResource(emblem.label()), Type.caption, Ink.brand)
        Txt(stringResource(Res.string.social_players), Type.bodyStrong)
        SegmentedSwitch(
            listOf(4, 8, 16, LeaguePolicy.MEMBER_LIMIT.last),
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

internal val LEAGUE_ART = 68.dp
