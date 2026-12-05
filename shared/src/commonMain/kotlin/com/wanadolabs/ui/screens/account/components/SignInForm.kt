package com.wanadolabs.ui.screens.account.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.InputKind
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.screens.account.AccountUiState
import com.wanadolabs.ui.screens.account.AccountViewModel
import com.wanadolabs.ui.screens.account.MIN_PASSWORD
import com.wanadolabs.ui.screens.account.ProfileMode
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.account_busy
import wanadolabs.shared.generated.resources.account_cancel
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
 * Creating an account or signing in. What is typed stays here; the result comes from the ViewModel.
 */
@Composable
fun SignInForm(
    signUp: Boolean,
    state: AccountUiState,
    viewModel: AccountViewModel,
    onSwitch: (ProfileMode) -> Unit,
    onClose: () -> Unit,
    onDone: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val busy = state.formBusy
    val good = state.formMessageIsGood
    // Signing in replaces the form with the profile.
    LaunchedEffect(state.account) { if (state.account != null) onDone() }

    PaddedCard {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Txt(
                stringResource(
                    if (signUp) Res.string.account_create else Res.string.account_welcome_back
                ),
                Type.displayLg,
                modifier = Modifier.weight(1f),
            )
            LinkButton(
                stringResource(Res.string.account_cancel),
                onClose,
                color = Ink.ink2,
                style = Type.caption,
            )
        }
        Txt(
            stringResource(
                if (signUp) Res.string.account_sign_up_lead else Res.string.account_sign_in_lead
            ),
            Type.caption,
            Ink.ink2,
        )
        AccountModeSwitch(signUp, Modifier.fillMaxWidth()) {
            onSwitch(it)
            viewModel.clearFormMessage()
        }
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
                if (!good) viewModel.clearFormMessage()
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
                if (signUp) stringResource(Res.string.account_password_new_hint, MIN_PASSWORD)
                else stringResource(Res.string.account_password_hint),
            error =
                if (signUp && password.isNotEmpty() && password.length < MIN_PASSWORD)
                    stringResource(Res.string.account_password_short, MIN_PASSWORD)
                else null,
        )
        if (!signUp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                LinkButton(
                    stringResource(Res.string.account_forgot),
                    { viewModel.sendPasswordReset(email) },
                    color = Ink.electricDark,
                    style = Type.caption,
                )
            }
        state.formMessage?.let {
            Txt(it.resolve(), Type.caption, if (good) Ink.mintDark else Ink.bad)
        }
        PushButton(
            stringResource(
                when {
                    busy -> Res.string.account_busy
                    signUp -> Res.string.account_create
                    else -> Res.string.account_sign_in
                }
            ),
            { viewModel.submit(signUp, name, email, password) },
            Modifier.fillMaxWidth(),
            enabled = !busy,
        )
    }
}

/** A mode switch, not a second pair of competing primary buttons. */
@Composable
private fun AccountModeSwitch(
    signUp: Boolean,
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
        listOf(
                ProfileMode.SIGN_UP to Res.string.account_create,
                ProfileMode.SIGN_IN to Res.string.account_sign_in,
            )
            .forEach { (mode, label) ->
                val active = (mode == ProfileMode.SIGN_UP) == signUp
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

private val INACTIVE = Ink.muted.copy(alpha = .65f)

/**
 * The first text field a session shows is slow to build on iOS: the text-input machinery loads
 * then, and tapping Sign in froze the page for a moment while it did. One invisible, disabled field
 * built just after the page appears does that work early, so the form opens straight away.
 */
@Composable
fun WarmTextInput() {
    var warm by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos {}
        warm = true
    }
    if (warm)
        Box(Modifier.size(1.dp).alpha(0f).clearAndSetSemantics {}) {
            BasicTextField("", {}, enabled = false, textStyle = Type.body)
        }
}
