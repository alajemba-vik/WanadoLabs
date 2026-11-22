package com.wanadolabs.ui.screens.onboarding

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopObject
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.PlatformBackHandler
import com.wanadolabs.ui.mascot.TappableMascot
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Type

@Composable
fun OnboardingScreen(onStartFirstLab: () -> Unit, onExploreWorkshop: () -> Unit) {
    var introduction by rememberSaveable { mutableStateOf(true) }
    // The second card is a step within this screen, not a screen of its own, so back returns to the first.
    PlatformBackHandler(enabled = !introduction) { introduction = true }
    WorkshopPage(maxWidth = 920.dp) {
        Row(
            Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!introduction) CircleButton("Back", Glyph.Back, { introduction = true }, fill = Ink.paper2)
            Txt("WanaDo Labs", Type.title, Ink.forest, Modifier.weight(1f))
            Txt("Go to workshop", Type.caption, Ink.forest,
                Modifier.clickable(role = Role.Button, onClick = onExploreWorkshop).padding(horizontal = 8.dp, vertical = 15.dp))
        }
        Crossfade(introduction, animationSpec = tween(if (Motion.reduced) 0 else 190), label = "first-run") { first ->
            val art = if (first) WorkshopObject.Circuit else WorkshopObject.Meter
            val title = if (first) "Learn by making." else "Connect it. Test it."
            val detail = if (first) {
                "Build circuits and assemble a PC in short, interactive labs."
            } else {
                "Tap or drag parts into place and see what happens. Puff-Puff can help if you get stuck."
            }
            WorkshopCard(Modifier.fillMaxWidth(), tint = if (first) Ink.canvasWarm else Ink.goodLight.copy(alpha = .48f)) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val copy: @Composable () -> Unit = {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Txt(title, Type.displayXl)
                            Txt(detail, Type.body, Ink.ink2)
                            if (first) WorkshopAction("See how it works", { introduction = false })
                            else WorkshopAction("Start first lab", onStartFirstLab)
                        }
                    }
                    if (maxWidth >= 620.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { copy() }
                            WorkshopArt(art, Modifier.weight(1f).height(320.dp).padding(24.dp))
                        }
                    } else {
                        Column {
                            WorkshopArt(art, Modifier.fillMaxWidth().height(250.dp).padding(18.dp))
                            copy()
                        }
                    }
                }
            }
        }
        if (!introduction) {
            var greeted by rememberSaveable { mutableStateOf(false) }
            WorkshopCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TappableMascot("wave", 64.dp, { greeted = true }, label = "Say hello")
                    Column {
                        Txt("Puff-Puff", Type.bodyStrong)
                        Txt(if (greeted) "I’ll be at the bench if you need a hint." else "Tap to say hello.", Type.caption, Ink.ink2)
                    }
                }
            }
        }
    }
}
