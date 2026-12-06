package com.wanadolabs.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Duration.Companion.milliseconds

/*
 * Grouped lists, like a settings table: a titled group of rows on one rounded surface, the rows
 * separated by hairlines. Settings and the lab's options panel are built from these, so a switch
 * or an action looks and behaves the same wherever it appears.
 */

/** A titled group of rows on one rounded surface. Separate its rows with [HairlineDivider]. */
@Composable
fun ListGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Txt(
            title.uppercase(),
            Type.caption,
            Ink.muted,
            Modifier.padding(start = Space.xs).semantics { heading() },
        )
        Column(
            Modifier.fillMaxWidth()
                .clip(shape)
                .background(Ink.surface)
                .border(Border.hairline, Ink.line, shape),
            content = content,
        )
    }
}

/** A hairline between rows or sections, inset from the start by [start]. */
@Composable
fun HairlineDivider(modifier: Modifier = Modifier, start: Dp = Space.rowH) {
    Box(
        modifier
            .fillMaxWidth()
            .padding(start = start)
            .height(Border.hairline)
            .background(Ink.divider)
    )
}

/**
 * A small rounded tile tinted with [accent], holding a glyph (or any small [content]). It marks
 * what a row is about.
 */
@Composable
fun IconTile(
    glyph: Glyph?,
    accent: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = { glyph?.let { GlyphIcon(it, Dim.iconSm, accent) } },
) {
    Box(
        modifier
            .size(Dim.iconTile)
            .clip(RoundedCornerShape(Dim.radiusSm))
            .background(accent.copy(alpha = TILE_TINT)),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private const val TILE_TINT = .14f

/** A row that turns something on or off. Screen readers hear a switch and its state. */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String = "",
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    ListRow(
        modifier
            .then(if (enabled) Modifier else Modifier.alpha(DISABLED_ALPHA))
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = { onToggle() },
            ),
        leading,
    ) {
        RowText(title, detail)
        WorkshopSwitch(checked && enabled)
    }
}

/**
 * An action in a group: the whole row is the button, its [title] in [color] over an optional
 * [detail]. Actions get no chevron.
 */
@Composable
fun ActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String = "",
    color: Color = Ink.ink,
    leading: (@Composable () -> Unit)? = null,
) {
    ListRow(modifier.clickable(role = Role.Button, onClick = onClick), leading) {
        RowText(title, detail, color)
    }
}

/**
 * A row that opens another screen: the whole row is the button, with a chevron at the end. Use it
 * inside a [ListGroup] or a card's list of rows.
 */
@Composable
fun NavigationRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    detail: String = "",
    leading: (@Composable () -> Unit)? = null,
) {
    ListRow(modifier.clickable(role = Role.Button, onClick = onClick), leading) {
        RowText(title, detail)
        GlyphIcon(Glyph.ChevronRight, Dim.iconSm, Ink.muted)
    }
}

/**
 * A row of a [ListGroup] or a card's rows, at least [Dim.row] tall and padded like every row:
 * [leading] marks it, [content] fills the rest. [SwitchRow], [ActionRow] and [NavigationRow] are
 * built on it; use it directly only for a row that is none of those.
 */
@Composable
fun ListRow(
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Dim.row)
            .padding(horizontal = Space.rowH, vertical = Space.rowV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.inline),
    ) {
        leading?.invoke()
        content()
    }
}

@Composable
private fun RowScope.RowText(
    title: String,
    detail: String,
    titleColor: Color = Ink.ink,
) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Txt(title, Type.bodyStrong, titleColor)
        // Never cut a description short; the row grows to fit it.
        if (detail.isNotBlank()) Txt(detail, Type.caption, Ink.muted)
    }
}

private const val DISABLED_ALPHA = .45f

/**
 * The app's on-off switch, drawn only: the parent row supplies the switch role and handles input
 * (see [SwitchRow]).
 */
@Composable
fun WorkshopSwitch(checked: Boolean) {
    val thumb by animateDpAsState(if (checked) SWITCH_TRAVEL else 0.dp, Motion.tween(SWITCH_SLIDE))
    val track by
        animateColorAsState(if (checked) Ink.brand else Ink.line, Motion.tween(SWITCH_SLIDE))
    Box(
        Modifier.size(SWITCH_WIDTH, SWITCH_HEIGHT).clip(CircleShape).background(track),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = thumb)
                .padding(Space.xs)
                .size(SWITCH_THUMB)
                .clip(CircleShape)
                .background(Ink.surface)
        )
    }
}

private val SWITCH_WIDTH = 46.dp
private val SWITCH_HEIGHT = 28.dp
private val SWITCH_THUMB = 20.dp

/** How far the thumb moves: the track's width less the thumb and its padding on both sides. */
private val SWITCH_TRAVEL = SWITCH_WIDTH - SWITCH_THUMB - Space.xs * 2
private val SWITCH_SLIDE = 150.milliseconds
