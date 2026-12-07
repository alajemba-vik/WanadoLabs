package com.wanadolabs.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

/**
 * The primary button: a tactile face over a darker lower edge that shrinks when pressed. Use it for
 * the one main action on a screen or dialog; a destructive one is a [DestructiveButton]. Everything
 * else is a [QuietButton].
 *
 * On a phone held upright ([LocalCompact]) buttons fill the width of their card. Two side by side
 * share it with `Modifier.weight(1f)`. Pass `fillOnCompact = false` only where full width would
 * break the layout, such as controls floating over the bench.
 */
@Composable
fun PushButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Color = Ink.apricot,
    edge: Color = Ink.apricotDark,
    textColor: Color = Ink.ink,
    enabled: Boolean = true,
    fillOnCompact: Boolean = true,
    trailing: Glyph? = null,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val down = if (pressed && enabled) Border.buttonPress else 0.dp
    val ink = if (enabled) textColor else Ink.muted
    val shape = RoundedCornerShape(Dim.radiusMd)
    Box(
        modifier
            .compactFill(fillOnCompact)
            .width(IntrinsicSize.Max)
            .clip(shape)
            .background(if (enabled) edge else Ink.line)
    ) {
        Box(
            Modifier.fillMaxWidth()
                .padding(bottom = Border.buttonEdge)
                .offset(y = down)
                .heightIn(min = BUTTON_FACE)
                .clip(shape)
                .background(if (enabled) fill else Ink.line)
                .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = Space.lg, vertical = Space.sm),
            contentAlignment = Alignment.Center,
        ) {
            if (trailing == null)
                Txt(
                    text,
                    Type.button,
                    ink,
                    align = TextAlign.Center,
                )
            else
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    Txt(
                        text,
                        Type.button,
                        ink,
                        Modifier.weight(1f),
                    )
                    GlyphIcon(trailing, Dim.icon, ink)
                }
        }
    }
}

private val BUTTON_FACE = Dim.touch + 2.dp

/**
 * The [PushButton] for an action that destroys something and can't be undone, such as a reset:
 * `badDark` over the darker `ink` edge, with light text.
 */
@Composable
fun DestructiveButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    PushButton(
        text,
        onClick,
        modifier,
        fill = Ink.badDark,
        edge = Ink.ink,
        textColor = Ink.surface,
        enabled = enabled,
    )
}

@Composable
private fun Modifier.compactFill(enabled: Boolean): Modifier =
    if (enabled && LocalCompact.current) fillMaxWidth() else this

/**
 * A [PushButton] that keeps a comfortable minimum width beside a short label ("Start", "Go"), for a
 * card's one main action.
 */
@Composable
fun WorkshopAction(
    label: String,
    action: () -> Unit,
    modifier: Modifier = Modifier,
    fillOnCompact: Boolean = true,
) {
    PushButton(
        label,
        action,
        modifier.widthIn(min = ACTION_MIN_WIDTH),
        fillOnCompact = fillOnCompact,
    )
}

private val ACTION_MIN_WIDTH = 116.dp

/**
 * The secondary button: flat, outlined, no lower edge, so it never competes with the [PushButton]
 * beside it. Use it for "cancel", "keep going", "sign in" next to "create account", and similar. It
 * takes the same height as a PushButton so the two line up in a row.
 */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    fillOnCompact: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(Dim.radiusMd)
    Box(
        modifier
            .compactFill(fillOnCompact)
            .width(IntrinsicSize.Max)
            .heightIn(min = BUTTON_FACE + Border.buttonEdge)
            .clip(shape)
            .background(if (pressed && enabled) Ink.canvasWarm else Ink.surface)
            .border(Border.outline, if (enabled) Ink.quietLine else Ink.line, shape)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.lg, vertical = Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, Type.button, if (enabled) Ink.brand else Ink.muted, align = TextAlign.Center)
    }
}

/**
 * A round icon button. [outlined] gives it the quiet hairline edge used for page-level buttons
 * (back, profile) that sit on the paper rather than on a card.
 */
@Composable
fun CircleButton(
    label: String,
    glyph: Glyph,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fill: Color = Ink.paper,
    color: Color = Ink.ink,
    size: Dp = Dim.iconButton,
    outlined: Boolean = false,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(fill)
            .then(
                if (outlined) Modifier.border(Border.hairline, Ink.line, CircleShape) else Modifier
            )
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size * GLYPH_SHARE)) { drawGlyph(glyph, color, hole = fill) }
    }
}

/** How much of a [CircleButton] its glyph fills. */
private const val GLYPH_SHARE = .46f

/** The close cross in the corner of a card or panel. [label] says what it closes. */
@Composable
fun CloseButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .size(Dim.touch)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(Glyph.Close, CLOSE_GLYPH, Ink.muted)
    }
}

private val CLOSE_GLYPH = 18.dp

/**
 * A text-only action: "Skip", "Cancel", "Forgot your password?". It keeps a full touch target and a
 * button role although it draws only its words. Use it for tertiary actions beside a card's
 * buttons, never for the main one. A [trailing] glyph follows the words, such as [Glyph.External]
 * for a link that opens outside the app.
 */
@Composable
fun LinkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Ink.brand,
    style: TextStyle = Type.bodyStrong,
    trailing: Glyph? = null,
    leading: Glyph? = null,
) {
    Row(
        modifier
            .heightIn(min = Dim.touch)
            .clip(RoundedCornerShape(Dim.radiusSm))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        leading?.let { GlyphIcon(it, INLINE_GLYPH, color) }
        Txt(text, style, color)
        trailing?.let { GlyphIcon(it, INLINE_GLYPH, color) }
    }
}

/** A choice among a few (a workshop, a provider, a model): a pill that is filled when chosen. */
@Composable
fun Chip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(CircleShape)
            .background(if (selected) Ink.ink else Color.Transparent)
            .then(
                if (selected) Modifier else Modifier.border(Border.outline, Ink.line, CircleShape)
            )
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Space.md, vertical = Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        Txt(text, Type.caption, if (selected) Ink.paper else Ink.ink)
    }
}
