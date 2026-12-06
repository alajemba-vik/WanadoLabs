package com.wanadolabs.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.ui.components.ActionRow
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.IconTile
import com.wanadolabs.ui.components.LearnerName
import com.wanadolabs.ui.components.ListGroup
import com.wanadolabs.ui.components.ListRow
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.NavigationRow
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.SwitchRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.screens.account.components.DeleteAccountDialog
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.moderation_title
import wanadolabs.shared.generated.resources.settings_group_account
import wanadolabs.shared.generated.resources.settings_sign_out
import wanadolabs.shared.generated.resources.settings_signed_in_as
import wanadolabs.shared.generated.resources.social_achievement_updates
import wanadolabs.shared.generated.resources.social_blocked
import wanadolabs.shared.generated.resources.social_competition_updates
import wanadolabs.shared.generated.resources.social_delete_account
import wanadolabs.shared.generated.resources.social_invitation_updates
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_no_blocked
import wanadolabs.shared.generated.resources.social_preferences
import wanadolabs.shared.generated.resources.social_publication_updates
import wanadolabs.shared.generated.resources.social_rematch_invites
import wanadolabs.shared.generated.resources.social_rematch_invites_detail
import wanadolabs.shared.generated.resources.social_unblock

/**
 * The signed-in learner's part of Settings: activity and rematch preferences, blocked learners, and
 * the account group: signing out of [email], Moderation for a moderator (on phones; a desktop has
 * it in the sidebar), and deleting the account. Signing out changes where saved labs live, so it
 * sits with the account rather than beside the profile summary.
 */
@Composable
fun SocialSettings(
    email: String,
    onSignOut: () -> Unit,
    onDeleted: () -> Unit,
    onModeration: () -> Unit,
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
    }
    SocialProblem(state.problem, state.busy, model::refresh)
    BlockedGroup(state, model)
    ListGroup(stringResource(Res.string.settings_group_account)) {
        ActionRow(
            stringResource(Res.string.settings_sign_out),
            onSignOut,
            detail = stringResource(Res.string.settings_signed_in_as, email),
            color = Ink.brandDark,
            leading = { IconTile(Glyph.SignOut, Ink.brandDark) },
        )
        HairlineDivider()
        if (state.moderator && !LocalExpanded.current) {
            NavigationRow(
                stringResource(Res.string.moderation_title),
                onModeration,
                leading = { IconTile(Glyph.Check, Ink.brand) },
            )
            HairlineDivider()
        }
        ActionRow(
            stringResource(Res.string.social_delete_account),
            { deleting = true },
            color = Ink.brandDark,
            leading = { IconTile(Glyph.Close, Ink.brandDark) },
        )
    }
    if (deleting)
        DeleteAccountDialog(
            onDeleted = {
                deleting = false
                onDeleted()
            },
            onClose = { deleting = false },
        )
}

@Composable
private fun BlockedGroup(state: SocialSettingsState, model: SocialSettingsViewModel) {
    ListGroup(stringResource(Res.string.social_blocked)) {
        if (state.blocked.isEmpty())
            ListRow { Txt(stringResource(Res.string.social_no_blocked), Type.caption, Ink.ink2) }
        state.blocked.forEachIndexed { index, learner ->
            if (index > 0) HairlineDivider()
            ListRow {
                LearnerName(state.names[learner.uid], Modifier.weight(1f))
                QuietButton(
                    stringResource(Res.string.social_unblock),
                    { model.unblock(learner.uid) },
                    enabled = !state.busy,
                    fillOnCompact = false,
                )
            }
        }
        if (state.next != null) {
            HairlineDivider()
            ActionRow(stringResource(Res.string.social_more), model::more)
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
                ActivityCategory.LEAGUE_OWNERSHIP,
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
