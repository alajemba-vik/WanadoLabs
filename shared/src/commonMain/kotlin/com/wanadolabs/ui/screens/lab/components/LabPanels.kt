package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopSwitch
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

internal enum class LabPrompt {
    Restart,
    Leave,
}

/**
 * The buttons of every lab dialog, laid out one way everywhere. On a phone held upright they fill
 * the panel and stack, the main action on top. Anywhere wider they share one row, equal widths, the
 * main action on the right. Labels are a word or two: the dialog's text explains, the buttons only
 * act.
 */
@Composable
internal fun DialogActions(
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

/** Lab panels: phone width everywhere except a desktop window, where they get room to breathe. */
internal val PANEL_WIDTH = 416.dp
internal val PANEL_WIDTH_EXPANDED = 560.dp

@Composable
internal fun LabPanel(
    title: String,
    subtitle: String = "",
    close: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val still = Motion.reduced
        val windowHeight =
            with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
                .let { if (it > 0.dp) it - Space.md * 2 else Dp.Infinity }
        var entered by remember { mutableStateOf(still) }
        LaunchedEffect(Unit) { entered = true }
        val amount =
            animateFloatAsState(if (entered || still) 1f else 0f, tween(if (still) 0 else 180))
        // A warm sheet holding white grouped lists, like a grouped table: the groups read as cards
        // on it.
        WorkshopCard(
            // A phone-sized panel looks lost in a desktop window: give it a desktop width there.
            Modifier.padding(horizontal = Space.screen, vertical = Space.md)
                .widthIn(max = if (LocalExpanded.current) PANEL_WIDTH_EXPANDED else PANEL_WIDTH)
                .fillMaxWidth()
                // A dialog can be measured with no height limit while the device rotates, and a
                // vertical
                // scroller inside it then crashes on iOS. Cap it at the window's height.
                .heightIn(max = windowHeight)
                .graphicsLayer {
                    alpha = amount.value
                    translationY = (1f - amount.value) * 10.dp.toPx()
                },
            tint = Ink.paper,
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(Space.card),
                verticalArrangement = Arrangement.spacedBy(Space.lg),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.inline),
                ) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(Space.xxs),
                    ) {
                        Txt(title, Type.title, modifier = Modifier.semantics { heading() })
                        if (subtitle.isNotBlank()) Txt(subtitle, Type.caption, Ink.ink2)
                    }
                    CircleButton("Close", Glyph.Close, close, fill = Ink.surface, size = Dim.touch)
                }
                content()
            }
        }
    }
}

@Composable
internal fun LabOptions(
    vm: LabSession,
    focusMode: Boolean,
    onFocusChange: (Boolean) -> Unit,
    close: () -> Unit,
    onSessionAction: (LabPrompt) -> Unit,
) {
    LabPanel("Lab options", close = close) {
        OptionsSection("Display") {
            OptionSwitch("Focus mode", focusMode) { onFocusChange(!focusMode) }
            OptionDivider()
            OptionSwitch("Label components", vm.namesOn, vm::toggleNames)
            OptionDivider()
            // Resizing is a deliberate, occasional job, so it has its own mode rather than handles
            // on every panel.
            OptionAction("Arrange workspace", Glyph.Frame) {
                vm.arranging = true
                close()
            }
            // Puts the guide, the reading and the organiser back in their places. The experiment is
            // not touched.
            if (vm.layoutMoved) {
                OptionDivider()
                OptionAction("Reset workspace layout", Glyph.Restart) {
                    vm.resetLayout()
                    close()
                }
            }
        }
        OptionsSection("Camera") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                CameraControl("Zoom in", Glyph.ZoomIn, Modifier.weight(1f)) {
                    vm.zoomIn()
                    close()
                }
                CameraControl("Zoom out", Glyph.ZoomOut, Modifier.weight(1f)) {
                    vm.zoomOut()
                    close()
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                CameraControl("Fit bench", Glyph.Expand, Modifier.weight(1f)) {
                    vm.showOverview()
                    close()
                }
                CameraControl("Current step", Glyph.Frame, Modifier.weight(1f)) {
                    vm.focusTask()
                    close()
                }
            }
        }
        OptionsSection("This lab") {
            // Leaving is the back button's job, which every lab screen shows; the menu only acts on
            // the lab itself.
            OptionAction("Restart lab", Glyph.Restart) { onSessionAction(LabPrompt.Restart) }
        }
    }
}

@Composable
internal fun LabConfirmation(prompt: LabPrompt, cancel: () -> Unit, confirm: () -> Unit) {
    val restarting = prompt == LabPrompt.Restart
    LabPanel(title = if (restarting) "Restart this lab?" else "Leave this lab?", close = cancel) {
        Txt(
            if (restarting)
                "The bench resets to the first step. Any stars you already earned are kept."
            else
                "Your current build on the bench will be lost. Any stars you already earned are kept.",
            Type.body,
            Ink.ink2,
        )
        // The safe choice is the main button; the one that throws work away is the quiet one, so a
        // hurried
        // tap keeps the build.
        DialogActions(
            primary = "Keep building",
            onPrimary = cancel,
            secondary = if (restarting) "Restart" else "Leave",
            onSecondary = confirm,
        )
    }
}

@Composable
private fun OptionsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Txt(
            title,
            Type.caption,
            Ink.forest,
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

@Composable
private fun OptionSwitch(title: String, on: Boolean, toggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = Dim.row)
            .toggleable(on, role = Role.Switch, onValueChange = { toggle() })
            .padding(horizontal = Space.rowH, vertical = Space.rowV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.inline),
    ) {
        Column(Modifier.weight(1f)) {
            Txt(title, Type.bodyStrong)
        }
        WorkshopSwitch(on)
    }
}

@Composable
private fun OptionAction(
    title: String,
    glyph: Glyph,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = Dim.row)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.rowH, vertical = Space.rowV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(
            Modifier.size(30.dp)
                .clip(RoundedCornerShape(Dim.radiusSm))
                .background(if (danger) Ink.brandLight else Ink.canvasWarm),
            contentAlignment = Alignment.Center,
        ) {
            com.wanadolabs.ui.components.GlyphIcon(
                glyph,
                15.dp,
                if (danger) Ink.brandDark else Ink.forest,
            )
        }
        Txt(title, Type.bodyStrong, if (danger) Ink.brandDark else Ink.ink, Modifier.weight(1f))
    }
}

@Composable
private fun OptionDivider() {
    Box(
        Modifier.fillMaxWidth()
            .padding(start = Space.rowH)
            .height(Border.hairline)
            .background(Ink.line.copy(alpha = .60f))
    )
}

@Composable
private fun CameraControl(title: String, glyph: Glyph, modifier: Modifier, action: () -> Unit) {
    Column(
        modifier
            .heightIn(min = Dim.row)
            .clip(RoundedCornerShape(Dim.radiusSm))
            .clickable(role = Role.Button, onClick = action)
            .padding(Space.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        com.wanadolabs.ui.components.GlyphIcon(glyph, 20.dp, Ink.brand)
        Txt(title, Type.caption, Ink.ink, align = androidx.compose.ui.text.style.TextAlign.Center)
    }
}
