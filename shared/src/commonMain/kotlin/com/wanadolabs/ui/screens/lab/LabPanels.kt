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
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopSwitch
import com.wanadolabs.ui.theme.Dim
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
        WorkshopCard(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp).widthIn(max = 416.dp).fillMaxWidth()
                .graphicsLayer { alpha = amount.value; translationY = (1f - amount.value) * 10.dp.toPx() }
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                Row(
                    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Txt(title, Type.displayLg, modifier = Modifier.semantics { heading() })
                        if (subtitle.isNotBlank()) Txt(subtitle, Type.caption, Ink.ink2)
                    }
                    CircleButton("Close", Glyph.Close, close, fill = Ink.canvasWarm, size = Dim.touch)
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
            OptionSwitch("Puff-Puff", "Show your guide on the bench", vm.puffPuffOn, vm::togglePuffPuffForLab)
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
        OptionAction("Keep building", onClick = cancel)
        PushButton(
            if (restarting) "Restart lab" else "Leave lab", confirm,
            fill = Ink.brandDark, edge = Ink.ink, textColor = Ink.paper
        )
    }
}

@Composable
private fun OptionsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Txt(title, Type.caption, Ink.forest, Modifier.padding(start = 3.dp).semantics { heading() })
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Ink.canvasWarm), content = content)
    }
}

@Composable
private fun OptionSwitch(title: String, detail: String, on: Boolean, toggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp).toggleable(on, role = Role.Switch, onValueChange = { toggle() })
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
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
        Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val color = if (danger) Ink.brandDark else Ink.ink
        Txt(title, Type.bodyStrong, color, Modifier.weight(1f))
        Txt("›", Type.title, color)
    }
}

@Composable
private fun OptionDivider() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(1.dp).background(Ink.line.copy(alpha = .60f)))
}
