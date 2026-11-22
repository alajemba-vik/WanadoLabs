package com.wanadolabs.ui.screens.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.WorkshopSwitch
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Border

/** A real settings home lets learners shape the coaching instead of hiding preferences in lab chrome. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val progress = AppModule.progress
    var puffPuffOn by remember { mutableStateOf(progress.puffPuffOn) }
    var walkthroughsOn by remember { mutableStateOf(progress.walkthroughsOn) }
    var hapticsOn by remember { mutableStateOf(progress.hapticsOn) }
    var namesOn by remember { mutableStateOf(progress.namesOn) }
    val reduceMotion = Motion.reduced
    WorkshopPage(maxWidth = 680.dp) {
        WorkshopHeader("Settings", onBack)
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Txt("Guidance", Type.title)
            SettingRow("Show Puff-Puff", "Puff-Puff appears during labs and explains what is happening.", puffPuffOn) {
                puffPuffOn = !puffPuffOn; progress.puffPuffOn = puffPuffOn
            }
            SettingRow("Show new controls", "Puff-Puff introduces a control the first time it appears.", walkthroughsOn, enabled = puffPuffOn) {
                walkthroughsOn = !walkthroughsOn; progress.walkthroughsOn = walkthroughsOn
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Txt("Lab bench", Type.title)
            SettingRow("Show part names", "Each part on the bench shows its name, like \"LED\" or \"Resistor\".", namesOn) {
                namesOn = !namesOn; progress.namesOn = namesOn
            }
            SettingRow("Touch feedback", "Use a subtle tap response when a part snaps into place.", hapticsOn) {
                hapticsOn = !hapticsOn; progress.hapticsOn = hapticsOn
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Txt("Accessibility", Type.title)
            SettingRow("Reduce motion", "Use still poses and simpler screen transitions.", reduceMotion) {
                Motion.reduce(!reduceMotion)
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, detail: String, checked: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(if (enabled) Ink.surface else Ink.canvasWarm).border(Border.hairline, Ink.line, shape)
            // A real switch to screen readers: its role and on/off state are announced, not just its text.
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = { onClick() }).padding(Space.lg),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Txt(title, Type.bodyStrong, if (enabled) Ink.ink else Ink.muted)
            // Never cut a description short; the card grows to fit it.
            Txt(detail, Type.caption, Ink.muted)
        }
        WorkshopSwitch(checked && enabled)
    }
}
