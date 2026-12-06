package com.wanadolabs.ui.screens.account.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.wanadolabs.navigation.ProfileMode
import com.wanadolabs.ui.components.InputKind
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.screens.account.AccountUiState
import com.wanadolabs.ui.screens.account.MIN_PASSWORD_LENGTH
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.PageSlide
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.tweenOver
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.account_busy
import wanadolabs.shared.generated.resources.account_create
import wanadolabs.shared.generated.resources.account_email
import wanadolabs.shared.generated.resources.account_email_hint
import wanadolabs.shared.generated.resources.account_forgot
import wanadolabs.shared.generated.resources.account_name
import wanadolabs.shared.generated.resources.account_name_hint
import wanadolabs.shared.generated.resources.account_password
import wanadolabs.shared.generated.resources.account_password_hint
import wanadolabs.shared.generated.resources.account_password_new_hint
import wanadolabs.shared.generated.resources.account_password_short
import wanadolabs.shared.generated.resources.account_sign_in
import wanadolabs.shared.generated.resources.account_sign_in_lead
import wanadolabs.shared.generated.resources.account_sign_up_lead
import wanadolabs.shared.generated.resources.account_welcome_back

/**
 * Creating an account or signing in. The mode switch heads the card and stays put; switching turns
 * only what is beneath it, the way navigation turns a page, towards the side of the tab that was
 * chosen. The card keeps its frame and eases to the new form's height. What is typed stays in the
 * form on screen (the other form starts empty); the result comes back in [state]. Once the person
 * is signed in the profile page replaces the card by itself.
 */
@Composable
fun SignInForm(
    form: ProfileMode,
    state: AccountUiState,
    onSubmit: (form: ProfileMode, name: String, email: String, password: String) -> Unit,
    onForgotPassword: (email: String) -> Unit,
    onClearMessage: () -> Unit,
    onSwitch: (ProfileMode) -> Unit,
) {
    // A bare card, so the turning form is clipped at the card's own edge, not at its padding.
    WorkshopCard(Modifier.fillMaxWidth()) {
        AccountModeSwitch(
            form,
            Modifier.fillMaxWidth().padding(start = Space.card, top = Space.card, end = Space.card),
        ) {
            onSwitch(it)
            onClearMessage()
        }
        AnimatedContent(
            targetState = form,
            transitionSpec = {
                if (Motion.reduced)
                    (EnterTransition.None togetherWith ExitTransition.None).using(
                        SizeTransform { _, _ -> snap() }
                    )
                else
                    PageSlide.transform(forward = targetState.isRightOf(initialState))
                        .fadingWhatLeaves()
                        .using(SizeTransform { _, _ -> tweenOver(PageSlide.DURATION) })
            },
            label = "account-form",
        ) { shown ->
            FormFields(shown, state, onSubmit, onForgotPassword, onClearMessage)
        }
    }
}

/**
 * The page slide with the leaving form also fading out. Inside the card the two forms overlap as
 * they pass, so the one going fades rather than sliding on in full beside the one arriving.
 */
private fun ContentTransform.fadingWhatLeaves() =
    ContentTransform(
        targetContentEnter,
        initialContentExit + fadeOut(tweenOver(PageSlide.DURATION)),
        targetContentZIndex,
    )

/** One form beneath the mode switch: its title, lead, fields, message and submit button. */
@Composable
private fun FormFields(
    form: ProfileMode,
    state: AccountUiState,
    onSubmit: (form: ProfileMode, name: String, email: String, password: String) -> Unit,
    onForgotPassword: (email: String) -> Unit,
    onClearMessage: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val signUp = form == ProfileMode.SIGN_UP
    val busy = state.formBusy
    val good = state.formMessage?.isGood == true

    Column(
        Modifier.fillMaxWidth().padding(Space.card),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Txt(
            stringResource(
                if (signUp) Res.string.account_create else Res.string.account_welcome_back
            ),
            Type.displayLg,
        )
        Txt(
            stringResource(
                if (signUp) Res.string.account_sign_up_lead else Res.string.account_sign_in_lead
            ),
            Type.caption,
            Ink.ink2,
        )
        if (signUp)
            TextInput(
                stringResource(Res.string.account_name),
                name,
                { name = it },
                Modifier.fillMaxWidth(),
                placeholder = stringResource(Res.string.account_name_hint),
            )
        TextInput(
            stringResource(Res.string.account_email),
            email,
            {
                email = it
                if (!good) onClearMessage()
            },
            Modifier.fillMaxWidth(),
            kind = InputKind.Email,
            placeholder = stringResource(Res.string.account_email_hint),
        )
        TextInput(
            stringResource(Res.string.account_password),
            password,
            { password = it },
            Modifier.fillMaxWidth(),
            kind = InputKind.Password,
            placeholder =
                if (signUp)
                    stringResource(Res.string.account_password_new_hint, MIN_PASSWORD_LENGTH)
                else stringResource(Res.string.account_password_hint),
            error =
                if (signUp && password.isNotEmpty() && password.length < MIN_PASSWORD_LENGTH)
                    stringResource(Res.string.account_password_short, MIN_PASSWORD_LENGTH)
                else null,
        )
        if (!signUp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                LinkButton(
                    stringResource(Res.string.account_forgot),
                    { onForgotPassword(email) },
                    color = Ink.electricDark,
                    style = Type.caption,
                )
            }
        state.formMessage?.let { message ->
            Txt(message.text.resolve(), Type.caption, if (good) Ink.mintDark else Ink.bad)
        }
        PushButton(
            stringResource(
                when {
                    busy -> Res.string.account_busy
                    signUp -> Res.string.account_create
                    else -> Res.string.account_sign_in
                }
            ),
            { onSubmit(form, name, email, password) },
            Modifier.fillMaxWidth(),
            enabled = !busy,
        )
    }
}

/** A mode switch, not a second pair of competing primary buttons. */
@Composable
private fun AccountModeSwitch(
    form: ProfileMode,
    modifier: Modifier = Modifier,
    onSwitch: (ProfileMode) -> Unit,
) {
    val segment = RoundedCornerShape(Dim.radiusSm)
    Row(
        modifier
            .clip(RoundedCornerShape(Dim.radiusMd))
            .background(Ink.canvasWarm)
            .padding(Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        FORM_TABS.forEach { (mode, label) ->
            val active = mode == form
            Box(
                Modifier.weight(1f)
                    .clip(segment)
                    .background(if (active) Ink.surface else Ink.canvasWarm)
                    .then(
                        if (active) Modifier.border(Border.hairline, Ink.line, segment)
                        else Modifier
                    )
                    .selectable(active, role = Role.Tab) { onSwitch(mode) }
                    .padding(vertical = Space.sm),
                contentAlignment = Alignment.Center,
            ) {
                Txt(
                    stringResource(label),
                    if (active) Type.bodyStrong else Type.caption,
                    if (active) Ink.brand else INACTIVE,
                )
            }
        }
    }
}

/** The mode switch's tabs, left to right. */
private val FORM_TABS =
    listOf(
        ProfileMode.SIGN_UP to Res.string.account_create,
        ProfileMode.SIGN_IN to Res.string.account_sign_in,
    )

/**
 * Whether this form's tab sits to the right of [other]'s in the mode switch, so a change of form
 * can move the same way the switch did. Both must be forms: the overview has no tab.
 */
private fun ProfileMode.isRightOf(other: ProfileMode): Boolean = tabIndex(this) > tabIndex(other)

private fun tabIndex(form: ProfileMode): Int =
    FORM_TABS.indexOfFirst { (mode, _) -> mode == form }
        .also { require(it >= 0) { "$form has no tab" } }

/** The unchosen mode's label: quieter than any caption, still readable. */
private val INACTIVE = Ink.muted.copy(alpha = .65f)
