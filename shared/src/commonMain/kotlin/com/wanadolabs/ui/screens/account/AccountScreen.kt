package com.wanadolabs.ui.screens.account

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.wanadolabs.AppConfig
import com.wanadolabs.data.model.Account
import com.wanadolabs.navigation.ProfileMode
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalTopLevel
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.ProgressStats
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.screens.account.components.ProfileLinks
import com.wanadolabs.ui.screens.account.components.PuffAvatar
import com.wanadolabs.ui.screens.account.components.ScientificIdentity
import com.wanadolabs.ui.screens.account.components.SignInForm
import com.wanadolabs.ui.screens.account.components.WarmTextInput
import com.wanadolabs.ui.screens.account.components.WorkshopsProgress
import com.wanadolabs.ui.screens.home.withConfirmed
import com.wanadolabs.ui.screens.library.CreatorSummaryCard
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.account_card_body
import wanadolabs.shared.generated.resources.account_card_title
import wanadolabs.shared.generated.resources.account_create
import wanadolabs.shared.generated.resources.account_default_name
import wanadolabs.shared.generated.resources.account_guest_detail
import wanadolabs.shared.generated.resources.account_guest_name
import wanadolabs.shared.generated.resources.account_sign_in
import wanadolabs.shared.generated.resources.account_title
import wanadolabs.shared.generated.resources.account_title_profile
import wanadolabs.shared.generated.resources.settings_title

/**
 * The profile page, reached from the avatar on Home. Signed out, it offers an account (optional: it
 * only exists so labs made in Lab Studio follow a person to every device) and shows the progress
 * kept on this device. Signed in, it shows who you are, your progress and your labs, and leads to
 * Activity and, for a moderator, Moderation. Settings live behind the gear at the top right.
 */
@Composable
fun AccountScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    mode: ProfileMode,
    onOpenLab: (String) -> Unit,
    onRanks: () -> Unit,
    onActivity: () -> Unit,
    onModeration: () -> Unit,
    viewModel: AccountViewModel = koinViewModel(),
    identityModel: IdentityViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        viewModel.refresh()
        viewModel.checkAccount()
    }
    val account = state.account
    val identity by identityModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(account?.uid) { identityModel.refresh() }
    val progress = state.progress
    val confirmed = identity.progression
    val summary = progress.withConfirmed(confirmed)
    val journey = summary.journey
    var form by
        remember(account) {
            mutableStateOf(
                if (account == null && mode != ProfileMode.SET_UP) mode else ProfileMode.OVERVIEW
            )
        }
    // Opened to set up a profile (from Challenges or Leagues): the form opens once the server has
    // confirmed there is no profile, and the request is used up either way, also across going back.
    var setupAsked by rememberSaveable { mutableStateOf(mode == ProfileMode.SET_UP) }
    LaunchedEffect(identity.profileChecked, identity.profile) {
        if (identity.profileChecked && identity.profile != null) setupAsked = false
    }
    val setupWanted =
        setupAsked && account != null && identity.profileChecked && identity.profile == null
    val wide = LocalExpanded.current
    // The overview (who you are and your progress) shows unless a form has the page.
    val overview = account != null || form == ProfileMode.OVERVIEW
    // A form is a step inside this page, even when the page was opened on it (Home's Sign in).
    // Every back (the header's button, the system's back and swipe, Escape on the web) returns to
    // the overview first, and only the next one leaves the page.
    val closeForm = { form = ProfileMode.OVERVIEW }
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = !overview,
        onBackCompleted = closeForm,
    )
    // Desktop and a phone held sideways: progress sits in the rail.
    val rail = wide && account != null
    // The overview and a form are two pages in one place: each starts at its own top. Sharing one
    // scroll position left a form opened from far down the overview (a phone held sideways) with
    // its header and mode switch above the screen.
    key(overview) {
        WorkshopPage(
            maxWidth =
                if (!overview) AUTH_WIDTH else if (wide) PROFILE_WIDTH_WIDE else PROFILE_WIDTH,
            centerContent = true,
            header = {
                CompositionLocalProvider(
                    LocalTopLevel provides (overview && LocalTopLevel.current)
                ) {
                    WorkshopHeader(
                        stringResource(
                            if (overview) Res.string.account_title_profile
                            else Res.string.account_title
                        ),
                        if (overview) onBack else closeForm,
                    ) {
                        if (overview)
                            CircleButton(
                                stringResource(Res.string.settings_title),
                                Glyph.Settings,
                                onOpenSettings,
                                fill = Ink.surfaceMuted,
                                outlined = true,
                            )
                    }
                }
            },
            aside =
                if (rail && overview)
                    ({
                        ProgressStats(
                            journey,
                            progress.totalLabs,
                            summary.confirmedXp,
                            summary.pendingXp,
                        )
                        WorkshopsProgress(state.workshops, journey)
                    })
                else null,
        ) {
            if (overview) {
                if (account == null) WhoYouAre(null)
                else
                    ScientificIdentity(
                        account,
                        identity,
                        identityModel,
                        onRanks,
                        setupDue = state.profileSetupDue || setupWanted,
                        onSetupShown = {
                            viewModel.profileSetupShown()
                            setupAsked = false
                        },
                    )
                if (account == null && AppConfig.accountsEnabled)
                    AccountForms(form, state, viewModel) { form = it }
                if (!rail) {
                    ProgressStats(
                        journey,
                        progress.totalLabs,
                        summary.confirmedXp,
                        summary.pendingXp,
                    )
                    WorkshopsProgress(state.workshops, journey)
                }
            }
            when {
                // The same tiles as Home: a made lab is a lab, and here it opens like one.
                account != null ->
                    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        identity.contributions?.let { CreatorSummaryCard(it) }
                        ProfileLinks(onActivity, onModeration)
                    }
                !overview && AppConfig.accountsEnabled ->
                    AccountForms(form, state, viewModel) { form = it }
            }
        }
    }
}

/**
 * Signed out: the offer of an account, or one of its two forms. Choosing a form swaps the whole
 * page at once: the overview above leaves in that same frame, so animating the card as well only
 * showed the old offer jumping to the top before the form arrived.
 */
@Composable
private fun AccountForms(
    form: ProfileMode,
    state: AccountUiState,
    viewModel: AccountViewModel,
    onForm: (ProfileMode) -> Unit,
) {
    if (form == ProfileMode.OVERVIEW) AccountOffer(onForm)
    else
        SignInForm(
            form,
            state,
            onSubmit = viewModel::submit,
            onForgotPassword = viewModel::sendPasswordReset,
            onClearMessage = viewModel::clearFormMessage,
            onSwitch = onForm,
        )
}

/** Profile is narrower than a form page: one card wide. */
private val PROFILE_WIDTH = 600.dp
private val PROFILE_WIDTH_WIDE = 640.dp
private val AUTH_WIDTH = 480.dp

/** The person's puff, name and email; or, signed out, a word about where progress is kept. */
@Composable
private fun WhoYouAre(account: Account?) {
    PaddedCard(tint = Ink.surfaceMuted) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.inline),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PuffAvatar(account?.name?.ifBlank { account.email }, AVATAR, seed = account?.uid)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(
                    if (account == null) stringResource(Res.string.account_guest_name)
                    else account.name.ifBlank { stringResource(Res.string.account_default_name) },
                    Type.displayLg,
                )
                Txt(
                    account?.email ?: stringResource(Res.string.account_guest_detail),
                    Type.body,
                    Ink.ink2,
                )
            }
        }
    }
}

/** The avatar's own size on the profile card. */
private val AVATAR = 74.dp
private val ACCOUNT_ACTION_WIDTH = 340.dp

/** Signed out: what an account is for, and the two ways in. */
@Composable
private fun AccountOffer(onChoose: (ProfileMode) -> Unit) {
    PaddedCard {
        Txt(stringResource(Res.string.account_card_title), Type.title)
        Txt(stringResource(Res.string.account_card_body), Type.body, Ink.ink2)
        // Full width, so a short label like "Sign in" doesn't make a stubby button.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val sideBySide = maxWidth >= ACCOUNT_ACTION_WIDTH * LocalDensity.current.fontScale
            if (sideBySide)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    QuietButton(
                        stringResource(Res.string.account_sign_in),
                        { onChoose(ProfileMode.SIGN_IN) },
                        Modifier.weight(1f),
                    )
                    WorkshopAction(
                        stringResource(Res.string.account_create),
                        { onChoose(ProfileMode.SIGN_UP) },
                        Modifier.weight(1f),
                    )
                }
            else
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    WorkshopAction(
                        stringResource(Res.string.account_create),
                        { onChoose(ProfileMode.SIGN_UP) },
                        Modifier.fillMaxWidth(),
                    )
                    QuietButton(
                        stringResource(Res.string.account_sign_in),
                        { onChoose(ProfileMode.SIGN_IN) },
                        Modifier.fillMaxWidth(),
                    )
                }
            WarmTextInput()
        }
    }
}
