package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.screens.lab.CoachPrompt
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

@Composable
internal fun CoachOverlay(
    prompt: CoachPrompt,
    hasMore: Boolean,
    advance: () -> Unit,
    skip: () -> Unit,
) {
    LabPanel(prompt.title, close = skip) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Mascot(prompt.pose, 64.dp)
            Txt(prompt.text, Type.body, Ink.ink2, Modifier.weight(1f))
        }
        // A single tip has one button; "Skip" only appears when more tips would follow.
        DialogActions(
            prompt.action,
            advance,
            secondary = if (hasMore) "Skip" else null,
            onSecondary = skip,
        )
    }
}
