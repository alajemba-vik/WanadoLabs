package com.wanadolabs.ui.screens.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.PushButton
import androidx.compose.foundation.border
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopSwitch
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Type

internal enum class LabPrompt { Restart, Leave }

@Composable
internal fun LabPanel(title: String, subtitle: String = "", close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val still = Motion.reduced
        var entered by remember { mutableStateOf(still) }
        LaunchedEffect(Unit) { entered = true }
        val amount = animateFloatAsState(if (entered || still) 1f else 0f, tween(if (still) 0 else 180))
        // A warm sheet holding white grouped lists, like a grouped table: the groups read as cards on it.
        WorkshopCard(
            Modifier.padding(horizontal = Space.screen, vertical = Space.md).widthIn(max = 416.dp).fillMaxWidth()
                .graphicsLayer { alpha = amount.value; translationY = (1f - amount.value) * 10.dp.toPx() },
            tint = Ink.canvasWarm
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(Space.card), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.inline)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                        Txt(title, Type.displayLg, modifier = Modifier.semantics { heading() })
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
    vm: LabViewModel,
    focusMode: Boolean,
    onFocusChange: (Boolean) -> Unit,
    close: () -> Unit,
    onSessionAction: (LabPrompt) -> Unit
) {
    LabPanel("Lab options", vm.lab.title, close = close) {
        OptionsSection("Display") {
            OptionSwitch("Focus mode", "Show more of the bench", focusMode) { onFocusChange(!focusMode) }
            OptionDivider()
            OptionSwitch("Puff-Puff", "Show your lab guide on the bench", vm.puffPuffOn, vm::togglePuffPuffForLab)
            OptionDivider()
            OptionSwitch("Part names", "Label components", vm.namesOn, vm::toggleNames)
        }
        OptionsSection("Camera") {
            OptionAction("Show whole bench") { vm.showOverview(); close() }
            OptionDivider()
            OptionAction("Zoom to current step") { vm.focusTask(); close() }
        }
        OptionsSection("This lab") {
            OptionAction("Restart lab") { onSessionAction(LabPrompt.Restart) }
            OptionDivider()
            OptionAction("Leave lab", danger = true) { onSessionAction(LabPrompt.Leave) }
        }
    }
}

@Composable
internal fun LabConfirmation(prompt: LabPrompt, cancel: () -> Unit, confirm: () -> Unit) {
    val restarting = prompt == LabPrompt.Restart
    LabPanel(title = if (restarting) "Restart this lab?" else "Leave this lab?", close = cancel) {
        Txt(
            if (restarting) "The bench resets to the first step. Any stars you already earned are kept."
            else "Your current build on the bench will be lost. Any stars you already earned are kept.",
            Type.body, Ink.ink2
        )
        // Two real buttons: a quiet one that closes the prompt, and a solid destructive one.
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            PushButton(
                if (restarting) "Restart lab" else "Leave lab", confirm, Modifier.fillMaxWidth(),
                fill = Ink.brandDark, edge = Ink.ink, textColor = Ink.paper
            )
            QuietButton("Keep building", cancel, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun OptionsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Txt(title, Type.caption, Ink.forest, Modifier.padding(start = Space.xs).semantics { heading() })
        Column(Modifier.fillMaxWidth().clip(shape).background(Ink.surface).border(Border.hairline, Ink.line, shape), content = content)
    }
}

@Composable
private fun OptionSwitch(title: String, detail: String, on: Boolean, toggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dim.row).toggleable(on, role = Role.Switch, onValueChange = { toggle() })
            .padding(horizontal = Space.rowH, vertical = Space.rowV),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.inline)
    ) {
        Column(Modifier.weight(1f)) {
            Txt(title, Type.bodyStrong)
            Txt(detail, Type.caption, Ink.ink2)
        }
        WorkshopSwitch(on)
    }
}

@Composable
private fun OptionAction(title: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = Dim.row).clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.rowH, vertical = Space.rowV),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // An action, not a link to another screen, so no chevron.
        Txt(title, Type.bodyStrong, if (danger) Ink.brandDark else Ink.ink, Modifier.weight(1f))
    }
}

@Composable
private fun OptionDivider() {
    Box(Modifier.fillMaxWidth().padding(start = Space.rowH).height(Border.hairline).background(Ink.line.copy(alpha = .60f)))
}
