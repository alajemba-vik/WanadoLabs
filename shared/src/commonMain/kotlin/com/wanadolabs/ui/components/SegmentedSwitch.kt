package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

/**
 * A switch between a few modes or views of one place, such as Profile's two account forms or Lab
 * Studio's conversation and preview on a phone: tabs on one warm track, not a row of competing
 * buttons. Every option gets an equal share of the width; [label] names each one.
 */
@Composable
fun <T> SegmentedSwitch(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val segment = RoundedCornerShape(Dim.radiusSm)
    Row(
        modifier
            .clip(RoundedCornerShape(Dim.radiusMd))
            .background(Ink.canvasWarm)
            .padding(Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        options.forEach { option ->
            val active = option == selected
            Box(
                Modifier.weight(1f)
                    .heightIn(min = Dim.touch)
                    .clip(segment)
                    .background(if (active) Ink.surface else Ink.canvasWarm)
                    .then(
                        if (active) Modifier.border(Border.hairline, Ink.line, segment)
                        else Modifier
                    )
                    .selectable(active, role = Role.Tab) { onSelect(option) }
                    .padding(vertical = Space.sm),
                contentAlignment = Alignment.Center,
            ) {
                Txt(
                    label(option),
                    if (active) Type.bodyStrong else Type.caption,
                    if (active) Ink.brand else INACTIVE,
                )
            }
        }
    }
}

/** The words of an option that isn't selected: quieter than any caption. */
private val INACTIVE = Ink.muted.copy(alpha = .65f)
