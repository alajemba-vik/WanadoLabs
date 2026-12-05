package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.action_skip

@Composable
internal fun CoachOverlay(
    prompt: CoachPrompt,
    hasMore: Boolean,
    advance: () -> Unit,
    skip: () -> Unit,
) {
    WorkshopDialog(stringResource(prompt.title), onClose = skip) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Mascot(prompt.pose, COACH_PUFF)
            Txt(stringResource(prompt.text), Type.body, Ink.ink2, Modifier.weight(1f))
        }
        // A single tip has one button; "Skip" only appears when more tips would follow.
        DialogActions(
            stringResource(prompt.action),
            advance,
            secondary = if (hasMore) stringResource(Res.string.action_skip) else null,
            onSecondary = skip,
        )
    }
}

private val COACH_PUFF = 64.dp
