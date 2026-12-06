package com.wanadolabs.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.AppConfig
import com.wanadolabs.BuildKonfig
import com.wanadolabs.data.isWeb
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.ui.components.ActionRow
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.FORM_PAGE_WIDTH
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.IconTile
import com.wanadolabs.ui.components.ListGroup
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.NavigationRow
import com.wanadolabs.ui.components.SwitchRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.mascot.PuffPortrait
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.account_sign_in
import wanadolabs.shared.generated.resources.pref_label_components
import wanadolabs.shared.generated.resources.settings_about_body
import wanadolabs.shared.generated.resources.settings_about_title
import wanadolabs.shared.generated.resources.settings_contact
import wanadolabs.shared.generated.resources.settings_contact_detail
import wanadolabs.shared.generated.resources.settings_group_accessibility
import wanadolabs.shared.generated.resources.settings_group_account
import wanadolabs.shared.generated.resources.settings_group_bench
import wanadolabs.shared.generated.resources.settings_group_guidance
import wanadolabs.shared.generated.resources.settings_group_start_over
import wanadolabs.shared.generated.resources.settings_haptics
import wanadolabs.shared.generated.resources.settings_haptics_detail
import wanadolabs.shared.generated.resources.settings_label_components_detail
import wanadolabs.shared.generated.resources.settings_licences
import wanadolabs.shared.generated.resources.settings_privacy
import wanadolabs.shared.generated.resources.settings_puff
import wanadolabs.shared.generated.resources.settings_puff_detail
import wanadolabs.shared.generated.resources.settings_reduce_motion
import wanadolabs.shared.generated.resources.settings_reduce_motion_detail
import wanadolabs.shared.generated.resources.settings_reset
import wanadolabs.shared.generated.resources.settings_reset_body
import wanadolabs.shared.generated.resources.settings_reset_cancel
import wanadolabs.shared.generated.resources.settings_reset_confirm
import wanadolabs.shared.generated.resources.settings_reset_detail
import wanadolabs.shared.generated.resources.settings_reset_failed
import wanadolabs.shared.generated.resources.settings_reset_keeps
import wanadolabs.shared.generated.resources.settings_reset_title
import wanadolabs.shared.generated.resources.settings_sign_in_detail
import wanadolabs.shared.generated.resources.settings_sign_out
import wanadolabs.shared.generated.resources.settings_sign_out_body
import wanadolabs.shared.generated.resources.settings_sign_out_cancel
import wanadolabs.shared.generated.resources.settings_sign_out_title
import wanadolabs.shared.generated.resources.settings_title
import wanadolabs.shared.generated.resources.settings_version
import wanadolabs.shared.generated.resources.settings_walkthroughs
import wanadolabs.shared.generated.resources.settings_walkthroughs_detail

/**
 * Settings: the learner shapes Puff-Puff's coaching, the bench and motion here, rather than in lab
 * chrome, signs in or out, and can reset WanadoLabs, after which [onReset] starts them afresh.
 * About links to the privacy policy, contact and the open-source licences ([onLicences]).
 */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onReset: () -> Unit,
    onSignIn: () -> Unit,
    onLicences: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // The about card is the rail on a desktop and on a phone held sideways, so the switches keep
    // the main column.
    val aboutInRail = LocalExpanded.current || LocalSideways.current
    WorkshopPage(
        maxWidth = FORM_PAGE_WIDTH,
        header = { WorkshopHeader(stringResource(Res.string.settings_title), onBack) },
        aside =
            if (aboutInRail)
                ({
                    AboutCard()
                    AboutLinks(onLicences)
                })
            else null,
    ) {
        ListGroup(stringResource(Res.string.settings_group_guidance)) {
            SwitchRow(
                stringResource(Res.string.settings_puff),
                state.puffPuffOn,
                viewModel::togglePuffPuff,
                detail = stringResource(Res.string.settings_puff_detail),
                leading = {
                    IconTile(null, Ink.brand) { PuffPortrait(Modifier.size(PUFF_IN_TILE)) }
                },
            )
            HairlineDivider()
            SwitchRow(
                stringResource(Res.string.settings_walkthroughs),
                state.walkthroughsOn,
                viewModel::toggleWalkthroughs,
                detail = stringResource(Res.string.settings_walkthroughs_detail),
                enabled = state.puffPuffOn,
                leading = { IconTile(Glyph.Sparkle, Ink.glowDark) },
            )
        }
        ListGroup(stringResource(Res.string.settings_group_bench)) {
            SwitchRow(
                stringResource(Res.string.pref_label_components),
                state.namesOn,
                viewModel::toggleNames,
                detail = stringResource(Res.string.settings_label_components_detail),
                leading = { IconTile(Glyph.Tag, Ink.electricDark) },
            )
            // A browser has nothing to vibrate, so the switch only appears on phones.
            if (!isWeb) {
                HairlineDivider()
                SwitchRow(
                    stringResource(Res.string.settings_haptics),
                    state.hapticsOn,
                    viewModel::toggleHaptics,
                    detail = stringResource(Res.string.settings_haptics_detail),
                    leading = { IconTile(Glyph.Vibrate, Ink.mintDark) },
                )
            }
        }
        ListGroup(stringResource(Res.string.settings_group_accessibility)) {
            SwitchRow(
                stringResource(Res.string.settings_reduce_motion),
                state.reduceMotion,
                viewModel::toggleReduceMotion,
                detail = stringResource(Res.string.settings_reduce_motion_detail),
                leading = { IconTile(Glyph.Motion, Ink.ink2) },
            )
        }
        val email = state.signedInAs
        if (email != null) SocialSettings(email, viewModel::askToSignOut, onDeleted = onBack)
        else if (AppConfig.accountsEnabled) SignInGroup(onSignIn)
        StartOverGroup(viewModel::askToReset)
        if (!aboutInRail) {
            AboutCard()
            AboutLinks(onLicences)
        }
    }
    if (state.confirmingReset) {
        ResetDialog(state.resetFailed, viewModel::cancelReset) { viewModel.reset(onReset) }
    }
    if (state.confirmingSignOut) SignOutDialog(viewModel::cancelSignOut, viewModel::signOut)
}

/** Signed out: the way to an account, which Settings would otherwise not mention at all. */
@Composable
private fun SignInGroup(onSignIn: () -> Unit) {
    ListGroup(stringResource(Res.string.settings_group_account)) {
        NavigationRow(
            stringResource(Res.string.account_sign_in),
            onSignIn,
            detail = stringResource(Res.string.settings_sign_in_detail),
            leading = { IconTile(Glyph.Profile, Ink.brand) },
        )
    }
}

/** Signing out is asked first, like the other account actions. */
@Composable
private fun SignOutDialog(cancel: () -> Unit, signOut: () -> Unit) {
    WorkshopDialog(stringResource(Res.string.settings_sign_out_title), onClose = cancel) {
        Txt(stringResource(Res.string.settings_sign_out_body), Type.body, Ink.ink)
        DialogActions(
            primary = stringResource(Res.string.settings_sign_out),
            onPrimary = signOut,
            secondary = stringResource(Res.string.settings_sign_out_cancel),
            onSecondary = cancel,
        )
    }
}

/** Resetting can't be undone: an action row (no chevron) in the destructive colour, `badDark`. */
@Composable
private fun StartOverGroup(askToReset: () -> Unit) {
    ListGroup(stringResource(Res.string.settings_group_start_over)) {
        ActionRow(
            stringResource(Res.string.settings_reset),
            askToReset,
            detail = stringResource(Res.string.settings_reset_detail),
            color = Ink.badDark,
            leading = { IconTile(Glyph.Restart, Ink.badDark) },
        )
    }
}

/**
 * Says what a reset clears and what it keeps before anything is lost. A failed reset is said in the
 * dialog, which stays open.
 */
@Composable
private fun ResetDialog(
    failed: Boolean,
    cancel: () -> Unit,
    reset: () -> Unit,
) {
    WorkshopDialog(stringResource(Res.string.settings_reset_title), onClose = cancel) {
        Txt(stringResource(Res.string.settings_reset_body), Type.body, Ink.ink)
        Txt(stringResource(Res.string.settings_reset_keeps), Type.body, Ink.ink)
        if (failed) Txt(stringResource(Res.string.settings_reset_failed), Type.caption, Ink.bad)
        DialogActions(
            primary = stringResource(Res.string.settings_reset_confirm),
            onPrimary = reset,
            secondary = stringResource(Res.string.settings_reset_cancel),
            onSecondary = cancel,
            destructive = true,
        )
    }
}

/** What the app is, and which version this is. */
@Composable
private fun AboutCard() {
    WorkshopCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(Space.card), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                PuffPortrait(Modifier.size(ABOUT_PUFF))
                Txt(stringResource(Res.string.settings_about_title), Type.bodyStrong)
            }
            Txt(stringResource(Res.string.settings_about_body), Type.caption, Ink.ink2)
            Txt(
                stringResource(
                    Res.string.settings_version,
                    BuildKonfig.APP_VERSION,
                    BuildKonfig.APP_BUILD,
                ),
                Type.caption,
                Ink.muted,
            )
        }
    }
}

/** The privacy policy, a way to write to us, and the open-source licences. */
@Composable
private fun AboutLinks(onLicences: () -> Unit) {
    val uris = LocalUriHandler.current
    ListGroup(stringResource(Res.string.settings_about_title)) {
        NavigationRow(
            stringResource(Res.string.settings_privacy),
            { uris.openUri(PRIVACY_POLICY) },
            leading = { IconTile(Glyph.Eye, Ink.brand) },
        )
        HairlineDivider()
        ActionRow(
            stringResource(Res.string.settings_contact),
            { uris.openUri(CONTACT) },
            detail = stringResource(Res.string.settings_contact_detail),
            leading = { IconTile(Glyph.External, Ink.brand) },
        )
        HairlineDivider()
        NavigationRow(
            stringResource(Res.string.settings_licences),
            onLicences,
            leading = { IconTile(Glyph.Tag, Ink.brand) },
        )
    }
}

/** The privacy policy, on the app's own site. */
private const val PRIVACY_POLICY = ShareLink.SITE + "/privacy.html"

/** Where questions and feedback go: the same address as the privacy policy's. */
private const val CONTACT = "mailto:alaje.vik@gmail.com"

/**
 * Puff-Puff in an icon tile: a little smaller than the tile, so the tile's edge shows round him.
 */
private val PUFF_IN_TILE = Dim.iconTile - 5.dp

/** Puff-Puff beside the about card's title. */
private val ABOUT_PUFF = 36.dp
