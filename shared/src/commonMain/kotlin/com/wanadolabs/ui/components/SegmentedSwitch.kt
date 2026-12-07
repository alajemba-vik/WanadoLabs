package com.wanadolabs.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Duration.Companion.milliseconds

/**
 * One warm track for related views. Equal slots keep their labels and dimensions stable while the
 * paper-coloured selection moves. The apricot is part of the shared WanadoLabs visual language.
 */
@Composable
fun <T> SegmentedSwitch(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    val selectedIndex = options.indexOf(selected)
    val position by
        animateFloatAsState(
            selectedIndex.coerceAtLeast(0).toFloat(),
            Motion.tween(SELECTION_SLIDE),
        )
    Box(
        modifier.clip(CircleShape).background(Ink.surfaceMuted).padding(Space.xs),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val slot = size.width / options.size
            if (selectedIndex >= 0)
                drawRoundRect(
                    Ink.brandLight,
                    topLeft = Offset(slot * position, 0f),
                    size = Size(slot, size.height),
                    cornerRadius = CornerRadius(size.height / 2),
                )
        }
        Row(
            Modifier.fillMaxWidth().selectableGroup(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                val active = option == selected
                Box(
                    Modifier.weight(1f)
                        .heightIn(min = Dim.touch)
                        .clip(CircleShape)
                        .selectable(active, role = Role.Tab) { onSelect(option) }
                        .padding(horizontal = Space.xs, vertical = Space.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    Txt(
                        label(option),
                        Type.captionStrong,
                        if (active) Ink.brand else Ink.ink2,
                        align = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private val SELECTION_SLIDE = 220.milliseconds
