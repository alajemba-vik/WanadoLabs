package com.wanadolabs.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.tile_state_collapsed
import wanadolabs.shared.generated.resources.tile_state_expanded

/**
 * The row that opens and closes an accordion: [content] on the left, a chevron on the right that
 * turns over when open. The whole row is the button; [actionLabel] says what pressing it does
 * ("Show labs"), and screen readers also hear whether it is open.
 */
@Composable
fun ExpandableHeader(
    expanded: Boolean,
    onToggle: () -> Unit,
    actionLabel: String,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val state =
        stringResource(
            if (expanded) Res.string.tile_state_expanded else Res.string.tile_state_collapsed
        )
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Dim.row)
            .semantics { stateDescription = state }
            .clickable(role = Role.Button, onClickLabel = actionLabel, onClick = onToggle)
            .padding(horizontal = Space.rowH, vertical = Space.rowV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.inline),
    ) {
        content()
        val turn by animateFloatAsState(if (expanded) 180f else 0f, Motion.tween(TURN))
        GlyphIcon(Glyph.ChevronDown, Dim.icon, Ink.brand, rotation = turn)
    }
}

private val TURN = 200.milliseconds
