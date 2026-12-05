package com.wanadolabs.ui.screens.account

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.wanadolabs.AppConfig
import com.wanadolabs.data.model.Account
import com.wanadolabs.navigation.ProfileMode
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.MyLabsSection
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.ProgressStats
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.screens.account.components.PuffAvatar
import com.wanadolabs.ui.screens.account.components.SignInForm
import com.wanadolabs.ui.screens.account.components.WarmTextInput
import com.wanadolabs.ui.screens.account.components.WorkshopsProgress
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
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
 * kept on this device. Signed in, it shows who you are, your progress and your labs. Settings live
 * behind the gear at the top right.
 */
@Composable
fun AccountScreen(
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    mode: ProfileMode,
    onOpenLab: (String) -> Unit,
    viewModel: AccountViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }
    val account = state.account
    val progress = state.progress
    var form by
        remember(account) { mutableStateOf(if (account == null) mode else ProfileMode.OVERVIEW) }
    val wide = LocalExpanded.current
    // The overview (who you are and your progress) shows unless a form has the page.
    val overview = account != null || form == ProfileMode.OVERVIEW
    // Desktop and a phone held sideways: progress sits in the rail. On the desktop Settings is in
    // the sidebar.
    val rail = wide || LocalSideways.current
    WorkshopPage(
        maxWidth = if (wide) PROFILE_WIDTH_WIDE else PROFILE_WIDTH,
        header = {
            WorkshopHeader(
                stringResource(
                    if (overview) Res.string.account_title_profile else Res.string.account_title
                ),
                onBack,
            ) {
                if (!wide && overview)
                    CircleButton(
                        stringResource(Res.string.settings_title),
                        Glyph.Settings,
                        onOpenSettings,
                        fill = Ink.surfaceMuted,
                        outlined = true,
                    )
            }
        },
        aside =
            if (rail && overview) ({ ProgressStats(progress.journey, progress.totalLabs) })
            else null,
    ) {
        if (overview) {
            WhoYouAre(account)
            if (!rail) ProgressStats(progress.journey, progress.totalLabs)
            if (progress.journey.labsDone > 0) WorkshopsProgress(state.workshops, progress.journey)
        }
        when {
            // The same tiles as Home: a made lab is a lab, and here it opens like one.
            account != null ->
                MyLabsSection(
                    state.myLabs,
                    progress.stars,
                    onOpenLab,
                    Modifier.padding(top = Space.sm),
                )
            AppConfig.accountsEnabled -> AccountForms(form, state, viewModel) { form = it }
        }
    }
}

/**
 * Signed out: the offer of an account, or one of its two forms. They occupy the same place in the
 * page, and a short lift and settle makes the change feel like opening a panel, rather than
 * abruptly replacing a box.
 */
@Composable
private fun AccountForms(
    form: ProfileMode,
    state: AccountUiState,
    viewModel: AccountViewModel,
    onForm: (ProfileMode) -> Unit,
) {
    AnimatedContent(
        targetState = form,
        transitionSpec = {
            // A short, fixed resize. The default spring on the card's height trailed on for most
            // of a second.
            if (Motion.reduced)
                (EnterTransition.None togetherWith ExitTransition.None).using(
                    SizeTransform { _, _ -> snap() }
                )
            else
                ((fadeIn(millisTween(FORM_FADE_IN, delay = FORM_FADE_IN_DELAY)) +
                        scaleIn(
                            millisTween(FORM_RESIZE),
                            initialScale = FORM_START_SCALE,
                        )) togetherWith fadeOut(millisTween(FORM_FADE_OUT)))
                    .using(SizeTransform(clip = false) { _, _ -> millisTween(FORM_RESIZE) })
        },
        label = "account-form",
    ) { shown ->
        if (shown == ProfileMode.OVERVIEW) AccountOffer(onForm)
        else
            SignInForm(
                shown,
                state,
                onSubmit = viewModel::submit,
                onForgotPassword = viewModel::sendPasswordReset,
                onClearMessage = viewModel::clearFormMessage,
                onSwitch = onForm,
                onClose = { onForm(ProfileMode.OVERVIEW) },
            )
    }
}

private val FORM_FADE_IN = 140.milliseconds
private val FORM_FADE_IN_DELAY = 60.milliseconds
private val FORM_FADE_OUT = 90.milliseconds
private val FORM_RESIZE = 200.milliseconds
private const val FORM_START_SCALE = .98f

/** Compose's tween, which counts in whole milliseconds. */
private fun <T> millisTween(duration: Duration, delay: Duration = Duration.ZERO) =
    tween<T>(duration.inWholeMilliseconds.toInt(), delayMillis = delay.inWholeMilliseconds.toInt())

/** Profile is narrower than a form page: one card wide. */
private val PROFILE_WIDTH = 600.dp
private val PROFILE_WIDTH_WIDE = 640.dp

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

/** Signed out: what an account is for, and the two ways in. */
@Composable
private fun AccountOffer(onChoose: (ProfileMode) -> Unit) {
    PaddedCard {
        Txt(stringResource(Res.string.account_card_title), Type.title)
        Txt(stringResource(Res.string.account_card_body), Type.body, Ink.ink2)
        // Full width, so a short label like "Sign in" doesn't make a stubby button.
        Box {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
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
