package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_keep_working
import wanadolabs.shared.generated.resources.studio_leave
import wanadolabs.shared.generated.resources.studio_leave_body
import wanadolabs.shared.generated.resources.studio_leave_title

/**
 * Lets the page around Lab Studio (the sidebar, the floating navigation) leave it through Studio,
 * which asks first when the lab on screen has unsaved changes. Until Studio is on screen, leaving
 * goes ahead at once.
 */
@Stable
class StudioLeaveGuard {
    /** Studio's question, set while it is on screen: it runs the leave it is given, or asks. */
    internal var ask: ((() -> Unit) -> Unit)? = null

    /** Runs [go], which leaves Lab Studio, once the person agrees if there is unsaved work. */
    fun leave(go: () -> Unit) {
        val asking = ask
        if (asking == null) go() else asking(go)
    }
}

/**
 * Asks before leaving Lab Studio with an unsaved lab. Leaving loses nothing yet (the lab waits in
 * Studio while the app is open), but closing or reloading the page would, so it says so.
 */
@Composable
internal fun LeaveDialog(onStay: () -> Unit, onLeave: () -> Unit) {
    WorkshopDialog(stringResource(Res.string.studio_leave_title), onStay) {
        Txt(stringResource(Res.string.studio_leave_body), Type.body, Ink.ink2)
        DialogActions(
            primary = stringResource(Res.string.studio_keep_working),
            onPrimary = onStay,
            secondary = stringResource(Res.string.studio_leave),
            onSecondary = onLeave,
        )
    }
}
