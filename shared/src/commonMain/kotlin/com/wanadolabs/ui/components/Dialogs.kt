package com.wanadolabs.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.action_close

/** Dialogs and sheets: phone width everywhere except a desktop window, where they get room. */
val DIALOG_WIDTH = 416.dp
val DIALOG_WIDTH_EXPANDED = 560.dp

/** How far a card rises as it fades in. */
private val RISE = 10.dp

/**
 * Goes from 0 to 1 once, when the caller first appears, over [durationMillis]. Starts at 1 when
 * motion is reduced. Pair it with [Modifier.rise].
 */
@Composable
fun rememberEntrance(durationMillis: Int): State<Float> {
    var entered by remember { mutableStateOf(Motion.reduced) }
    LaunchedEffect(Unit) { entered = true }
    return animateFloatAsState(if (entered) 1f else 0f, Motion.tween(durationMillis))
}

/** Fades in and rises into place as [progress] goes from 0 to 1. */
fun Modifier.rise(progress: State<Float>, distance: Dp = RISE): Modifier = graphicsLayer {
    alpha = progress.value
    translationY = (1f - progress.value) * distance.toPx()
}

/**
 * The app's dialog: a warm sheet with a title, an optional subtitle and a close button, holding
 * white grouped lists or text and [DialogActions]. It scrolls when the window is short.
 */
@Composable
fun WorkshopDialog(
    title: String,
    onClose: () -> Unit,
    subtitle: String = "",
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val windowHeight =
            with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
                .let { if (it > 0.dp) it - Space.md * 2 else Dp.Infinity }
        val entrance = rememberEntrance(ENTER_MILLIS)
        WorkshopCard(
            Modifier.padding(horizontal = Space.screen, vertical = Space.md)
                .widthIn(max = if (LocalExpanded.current) DIALOG_WIDTH_EXPANDED else DIALOG_WIDTH)
                .fillMaxWidth()
                // A dialog can be measured with no height limit while the device rotates, and a
                // vertical scroller inside it then crashes on iOS. Cap it at the window's height.
                .heightIn(max = windowHeight)
                .rise(entrance),
            tint = Ink.paper,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(Space.card),
                verticalArrangement = Arrangement.spacedBy(Space.lg),
            ) {
                CardHeader(title, subtitle, onClose)
                content()
            }
        }
    }
}

private const val ENTER_MILLIS = 180

/** A card's title row: the title, an optional subtitle, and the close button at the end. */
@Composable
fun CardHeader(
    title: String,
    subtitle: String = "",
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
    closeLabel: String = stringResource(Res.string.action_close),
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.inline),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Txt(title, Type.title, modifier = Modifier.semantics { heading() })
            if (subtitle.isNotBlank()) Txt(subtitle, Type.caption, Ink.ink2)
        }
        onClose?.let { CloseButton(closeLabel, it) }
    }
}

/**
 * The buttons of every dialog, laid out one way everywhere. On a phone held upright they fill the
 * dialog and stack, the main action on top. Anywhere wider they share one row, equal widths, the
 * main action on the right. Labels are a word or two: the dialog's text explains, the buttons only
 * act.
 */
@Composable
fun DialogActions(
    primary: String,
    onPrimary: () -> Unit,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    destructive: Boolean = false,
) {
    @Composable
    fun Primary(modifier: Modifier) =
        if (destructive)
            PushButton(
                primary,
                onPrimary,
                modifier,
                fill = Ink.brandDark,
                edge = Ink.ink,
                textColor = Ink.paper,
            )
        else PushButton(primary, onPrimary, modifier)
    if (LocalCompact.current || secondary == null) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Primary(Modifier.fillMaxWidth())
            if (secondary != null) QuietButton(secondary, onSecondary, Modifier.fillMaxWidth())
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            QuietButton(secondary, onSecondary, Modifier.weight(1f))
            Primary(Modifier.weight(1f))
        }
    }
}
