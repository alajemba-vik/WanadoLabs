package com.wanadolabs.ui.screens.account.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.wanadolabs.data.model.AccountEnding
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.account_ended_deleted_body
import wanadolabs.shared.generated.resources.account_ended_deleted_title
import wanadolabs.shared.generated.resources.account_ended_elsewhere_body
import wanadolabs.shared.generated.resources.account_ended_elsewhere_title
import wanadolabs.shared.generated.resources.account_ended_ok

/**
 * Checks, at launch and at each sign-in, that the signed-in account still exists: one deleted on
 * another device (or turned off) is signed out here. When the app signs someone out like that, or
 * they delete their account on this device, a short notice says so.
 */
@Composable
fun AccountCheck(auth: AuthRepository = koinInject()) {
    val uid = auth.account?.uid
    LaunchedEffect(uid) { if (uid != null) auth.verify() }
    val ending = auth.ending ?: return
    val deletedHere = ending == AccountEnding.DELETED_HERE
    WorkshopDialog(
        stringResource(
            if (deletedHere) Res.string.account_ended_deleted_title
            else Res.string.account_ended_elsewhere_title
        ),
        onClose = auth::dismissEnding,
    ) {
        Txt(
            stringResource(
                if (deletedHere) Res.string.account_ended_deleted_body
                else Res.string.account_ended_elsewhere_body
            ),
            Type.body,
            Ink.ink,
        )
        DialogActions(stringResource(Res.string.account_ended_ok), auth::dismissEnding)
    }
}
