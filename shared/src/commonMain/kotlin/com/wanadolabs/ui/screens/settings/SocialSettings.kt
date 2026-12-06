package com.wanadolabs.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

/** The existing Settings page owns this account-specific group, including irreversible deletion. */
@Composable
fun SocialSettings(
    email: String,
    onDeleted: () -> Unit,
    model: SocialSettingsViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    var deleting by remember(email) { mutableStateOf(false) }
    LaunchedEffect(email) { model.refresh() }
    ListGroup(stringResource(Res.string.social_preferences)) {
        val prefs = state.preferences
        if (prefs != null) {
            SwitchRow(
                stringResource(Res.string.social_rematch_invites),
                prefs.allowRematchInvites,
                model::toggleRematch,
                detail = stringResource(Res.string.social_rematch_invites_detail),
                enabled = !state.busy,
                leading = { IconTile(Glyph.Trophy, Ink.brand) },
            )
            ActivityGroups.forEach { (label, categories) ->
                HairlineDivider()
                SwitchRow(
                    stringResource(label),
                    categories.none { it in prefs.mutedActivity },
                    { model.toggleCategories(categories) },
                    enabled = !state.busy,
                    leading = { IconTile(Glyph.Bell, Ink.brand) },
                )
            }
        }
        SocialProblem(state.problem, state.busy, model::refresh)
    }
    ListGroup(stringResource(Res.string.social_blocked)) {
        if (state.blocked.isEmpty())
            Txt(
                stringResource(Res.string.social_no_blocked),
                Type.caption,
                Ink.ink2,
            )
        state.blocked.forEach { learner ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                LearnerName(state.names[learner.uid], Modifier.weight(1f))
                QuietButton(
                    stringResource(Res.string.social_unblock),
                    { model.unblock(learner.uid) },
                    enabled = !state.busy,
                    fillOnCompact = false,
                )
            }
        }
        if (state.next != null)
            QuietButton(
                stringResource(Res.string.social_more),
                model::more,
                enabled = !state.busy,
            )
    }
    ListGroup(stringResource(Res.string.settings_group_account)) {
        ActionRow(
            stringResource(Res.string.social_delete_account),
            { deleting = true },
            color = Ink.bad,
            leading = { IconTile(Glyph.Close, Ink.bad) },
        )
        if (state.deleting)
            Txt(stringResource(Res.string.social_deletion_incomplete), Type.caption, Ink.bad)
    }
    if (deleting)
        DeleteAccountDialog(state, { deleting = false }) { password ->
            model.delete(password) {
                deleting = false
                onDeleted()
            }
        }
}

private val ActivityGroups: List<Pair<StringResource, Set<ActivityCategory>>> =
    listOf(
        Res.string.social_invitation_updates to
            setOf(
                ActivityCategory.CHALLENGE_INVITATION,
                ActivityCategory.LEAGUE_INVITATION,
            ),
        Res.string.social_competition_updates to
            setOf(
                ActivityCategory.CHALLENGE_ACCEPTED,
                ActivityCategory.CHALLENGE_DECLINED,
                ActivityCategory.CHALLENGE_COMPLETED,
                ActivityCategory.LEAGUE_MEMBER_JOINED,
                ActivityCategory.LEAGUE_ROUND_STARTED,
                ActivityCategory.LEAGUE_ROUND_COMPLETED,
            ),
        Res.string.social_publication_updates to
            setOf(
                ActivityCategory.PUBLICATION_APPROVED,
                ActivityCategory.PUBLICATION_REJECTED,
            ),
        Res.string.social_achievement_updates to
            setOf(
                ActivityCategory.RANK_PROMOTION,
                ActivityCategory.CREATOR_ACHIEVEMENT,
            ),
    )

@Composable
private fun DeleteAccountDialog(
    state: SocialSettingsState,
    onClose: () -> Unit,
    onDelete: (String) -> Unit,
) {
    var password by remember { mutableStateOf("") }
    WorkshopDialog(
        stringResource(Res.string.social_delete_account),
        { if (!state.busy) onClose() },
    ) {
        Txt(stringResource(Res.string.social_delete_account_note), Type.body, Ink.ink2)
        TextInput(
            stringResource(Res.string.social_delete_password),
            password,
            { password = it },
            Modifier.fillMaxWidth(),
            kind = InputKind.Password,
            enabled = !state.busy,
        )
        state.problem?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
        if (state.busy) Txt(stringResource(Res.string.social_loading), Type.caption)
        else
            DialogActions(
                primary = stringResource(Res.string.social_delete_account),
                onPrimary = { if (password.isNotBlank()) onDelete(password) },
                secondary = stringResource(Res.string.social_cancel),
                onSecondary = onClose,
                destructive = true,
            )
    }
}
