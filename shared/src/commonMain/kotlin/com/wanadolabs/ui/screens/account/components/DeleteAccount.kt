package com.wanadolabs.ui.screens.account.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.ui.components.DestructiveButton
import com.wanadolabs.ui.components.InputKind
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.screens.account.DeletionViewModel
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_cancel
import wanadolabs.shared.generated.resources.social_delete_account
import wanadolabs.shared.generated.resources.social_delete_account_note
import wanadolabs.shared.generated.resources.social_delete_password
import wanadolabs.shared.generated.resources.social_deleting
import wanadolabs.shared.generated.resources.social_deletion_finish
import wanadolabs.shared.generated.resources.social_deletion_incomplete
import wanadolabs.shared.generated.resources.social_sign_out_instead

/**
 * Deleting the account: what goes, the learner's password to confirm it, and the destructive
 * button. [onDeleted] runs once it is gone; [onClose] keeps the account.
 */
@Composable
fun DeleteAccountDialog(
    onDeleted: () -> Unit,
    onClose: () -> Unit,
    model: DeletionViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val close = {
        if (!state.busy) {
            model.dismissProblem()
            onClose()
        }
    }
    PasswordConfirmation(
        title = stringResource(Res.string.social_delete_account),
        note = stringResource(Res.string.social_delete_account_note),
        confirm = stringResource(Res.string.social_delete_account),
        dismiss = stringResource(Res.string.social_cancel),
        model = model,
        onConfirm = { model.delete(it, onDeleted) },
        onDismiss = close,
    )
}

/**
 * At launch, or after signing in: if this learner's account deletion stopped part way, asks them to
 * finish it (with their password) or to sign out. It shows nothing otherwise.
 */
@Composable
fun UnfinishedDeletion(model: DeletionViewModel = koinViewModel()) {
    val state by model.state.collectAsStateWithLifecycle()
    if (!state.unfinished) return
    PasswordConfirmation(
        title = stringResource(Res.string.social_delete_account),
        note = stringResource(Res.string.social_deletion_incomplete),
        confirm = stringResource(Res.string.social_deletion_finish),
        dismiss = stringResource(Res.string.social_sign_out_instead),
        model = model,
        onConfirm = { model.delete(it) {} },
        onDismiss = { if (!state.busy) model.signOut() },
    )
}

@Composable
private fun PasswordConfirmation(
    title: String,
    note: String,
    confirm: String,
    dismiss: String,
    model: DeletionViewModel,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    WorkshopDialog(title, onDismiss) {
        Txt(note, Type.body, Ink.ink2)
        TextInput(
            stringResource(Res.string.social_delete_password),
            password,
            { password = it },
            Modifier.fillMaxWidth(),
            kind = InputKind.Password,
            enabled = !state.busy,
        )
        state.problem?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
        if (state.busy) {
            Txt(stringResource(Res.string.social_deleting), Type.caption, Ink.ink2)
            return@WorkshopDialog
        }
        DestructiveButton(
            confirm,
            { onConfirm(password) },
            Modifier.fillMaxWidth(),
            enabled = password.isNotBlank(),
        )
        QuietButton(dismiss, onDismiss, Modifier.fillMaxWidth())
    }
}
