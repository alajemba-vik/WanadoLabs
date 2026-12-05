package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.screens.lab.CoachPrompt
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource

/** One of Puff-Puff's coaching tips, as a dialog with a single button that dismisses it. */
@Composable
internal fun CoachOverlay(prompt: CoachPrompt, onDismiss: () -> Unit) {
    WorkshopDialog(stringResource(prompt.title), onClose = onDismiss) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Mascot(prompt.pose, COACH_PUFF)
            Txt(stringResource(prompt.text), Type.body, Ink.ink2, Modifier.weight(1f))
        }
        DialogActions(stringResource(prompt.action), onDismiss)
    }
}

private val COACH_PUFF = 64.dp
