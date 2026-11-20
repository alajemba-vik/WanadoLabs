package com.wanadolabs.ui.screens.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow

/** A real settings home lets learners shape the coaching instead of hiding preferences in lab chrome. */
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val progress = AppModule.progress
    var puffPuffOn by remember { mutableStateOf(progress.puffPuffOn) }
    var walkthroughsOn by remember { mutableStateOf(progress.walkthroughsOn) }
    var hapticsOn by remember { mutableStateOf(progress.hapticsOn) }
    var namesOn by remember { mutableStateOf(progress.namesOn) }
    val reduceMotion = com.wanadolabs.ui.theme.Motion.reduced
    Column(
        Modifier.fillMaxSize().background(Ink.canvas).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(Modifier.widthIn(max = 680.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircleButton("Back", Glyph.Back, onBack, fill = Ink.surfaceMuted, color = Ink.ink)
            Column(Modifier.weight(1f)) {
                Txt("SETTINGS", Type.label, Ink.brandDark)
                Txt("Make the workshop yours", Type.displayLg, Ink.ink)
            }
            Mascot(if (puffPuffOn) "calm" else "thinking", 54.dp)
        }
        Column(Modifier.widthIn(max = 680.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Txt("GUIDANCE", Type.label, Ink.muted)
            SettingRow("Show Puff-Puff", "Puff-Puff appears during labs and explains what is happening.", puffPuffOn) {
                puffPuffOn = !puffPuffOn; progress.puffPuffOn = puffPuffOn
            }
            SettingRow("Guided walkthroughs", "Puff-Puff introduces new controls the first time they appear.", walkthroughsOn, enabled = puffPuffOn) {
                walkthroughsOn = !walkthroughsOn; progress.walkthroughsOn = walkthroughsOn
            }
            Txt("WORKBENCH", Type.label, Ink.muted, Modifier.padding(top = 8.dp))
            SettingRow("Show part names", "Each part on the bench shows its name, like \"LED\" or \"Resistor\".", namesOn) {
                namesOn = !namesOn; progress.namesOn = namesOn
            }
            SettingRow("Touch feedback", "Use a subtle tap response when a part snaps into place.", hapticsOn) {
                hapticsOn = !hapticsOn; progress.hapticsOn = hapticsOn
            }
            Txt("COMFORT", Type.label, Ink.muted, Modifier.padding(top = 8.dp))
            SettingRow("Reduce motion", "Screens change without sliding, the map's sparks stop, and Puff-Puff holds still.", reduceMotion) {
                com.wanadolabs.ui.theme.Motion.reduce(!reduceMotion)
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, detail: String, checked: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    Row(
        Modifier.fillMaxWidth().raisedShadow(shape).clip(shape).background(if (enabled) Ink.surface else Ink.surfaceMuted)
            // A real switch to screen readers: its role and on/off state are announced, not just its text.
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = { onClick() }).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Txt(title, Type.bodyStrong, if (enabled) Ink.ink else Ink.muted)
            // Never cut a description short; the card grows to fit it.
            Txt(detail, Type.caption, Ink.muted)
        }
        // The switch slides and recolours rather than jumping.
        val on = checked && enabled
        val thumb by animateDpAsState(if (on) 18.dp else 0.dp, spring(dampingRatio = 0.7f, stiffness = 500f))
        val track by animateColorAsState(if (on) Ink.brand else Ink.surfaceLine)
        Box(Modifier.size(46.dp, 28.dp).clip(RoundedCornerShape(18.dp)).background(track), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.offset(x = thumb).padding(4.dp).size(20.dp).clip(RoundedCornerShape(50)).background(if (on) Ink.paper else Color.White))
        }
    }
}
