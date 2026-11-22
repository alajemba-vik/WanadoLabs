package com.wanadolabs.ui.screens.onboarding

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.PlatformBackHandler
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopObject
import com.wanadolabs.ui.mascot.TappableMascot
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

private class Step(val puff: String, val title: String, val detail: String, val art: WorkshopObject, val action: String)

private val STEPS = listOf(
    Step(
        "Hi! I'm Puff-Puff, your lab guide.", "Learn by making.",
        "Build circuits and assemble a PC in short, hands-on labs.", WorkshopObject.Circuit, "Continue"
    ),
    Step(
        "I'll be at the bench if you need a hint.", "Connect it. Test it.",
        "Tap or drag parts into place and see what happens.", WorkshopObject.Meter, "Start first lab"
    )
)

/**
 * The first-run welcome, a full page on every screen size: a progress track and skip at the top, Puff-Puff
 * speaking beside large art in the middle, and the next step in a bar along the bottom, where a thumb or
 * a mouse expects it.
 */
@Composable
fun OnboardingScreen(onStartFirstLab: () -> Unit, onExploreWorkshop: () -> Unit) {
    var index by rememberSaveable { mutableStateOf(0) }
    val step = STEPS[index]
    val last = index == STEPS.lastIndex
    // Each step is part of this screen, not a screen of its own, so back returns to the previous step.
    PlatformBackHandler(enabled = index > 0) { index-- }
    val wide = LocalExpanded.current

    Column(Modifier.fillMaxSize().background(Ink.paper).windowInsetsPadding(WindowInsets.safeDrawing)) {
        TopBar(index, onBack = { index-- }, onSkip = onExploreWorkshop)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val artHeight = if (wide) 340.dp else (maxHeight * .34f).coerceIn(160.dp, 280.dp)
            Crossfade(index, animationSpec = tween(if (Motion.reduced) 0 else 200), label = "welcome-step") { shown ->
                val s = STEPS[shown]
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Space.screen, vertical = Space.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Space.xxl, Alignment.CenterVertically)
                ) {
                    PuffSays(s.puff, Modifier.widthIn(max = 640.dp).fillMaxWidth())
                    WorkshopArt(s.art, Modifier.widthIn(max = 640.dp).fillMaxWidth().height(artHeight))
                    Column(
                        Modifier.widthIn(max = 560.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(Space.md)
                    ) {
                        Txt(s.title, Type.displayXl, align = TextAlign.Center)
                        Txt(s.detail, Type.body, Ink.ink2, align = TextAlign.Center)
                    }
                }
            }
        }
        BottomBar(step.action) { if (last) onStartFirstLab() else index++ }
    }
}

@Composable
private fun TopBar(index: Int, onBack: () -> Unit, onSkip: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterHorizontally)
    ) {
        Row(
            Modifier.widthIn(max = 1040.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            if (index > 0) CircleButton("Back", Glyph.Back, onBack, fill = Ink.paper2, size = Dim.touch)
            else Txt("WanadoLabs", Type.title, Ink.forest)
            StepTrack(index + 1, STEPS.size, Modifier.weight(1f))
            Txt(
                "Skip", Type.bodyStrong, Ink.forest,
                Modifier.clip(RoundedCornerShape(Dim.radiusSm)).clickable(role = Role.Button, onClickLabel = "Go to the workshop", onClick = onSkip)
                    .heightIn(min = Dim.touch).padding(horizontal = Space.md, vertical = Space.md)
            )
        }
    }
}

/** How far through the welcome a person is, as a filling bar. */
@Composable
private fun StepTrack(done: Int, total: Int, modifier: Modifier) {
    val fraction by animateFloatAsState(done.toFloat() / total, tween(if (Motion.reduced) 0 else 260))
    val shape = RoundedCornerShape(50)
    Box(modifier.height(12.dp).clip(shape).background(Ink.line.copy(alpha = .6f))) {
        Box(Modifier.fillMaxWidth(fraction).height(12.dp).clip(shape).background(Ink.forest))
    }
}

/** Puff-Puff with a speech bubble beside it. Tapping Puff-Puff is a little hello. */
@Composable
private fun PuffSays(text: String, modifier: Modifier) {
    var greeted by rememberSaveable { mutableStateOf(false) }
    val shape = RoundedCornerShape(Dim.radiusMd)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        TappableMascot("wave", 88.dp, { greeted = true }, label = "Say hello")
        Box(
            Modifier.weight(1f, fill = false).clip(shape).background(Ink.surface).border(Border.outline, Ink.line, shape)
                .padding(horizontal = Space.lg, vertical = Space.md)
                .semantics { liveRegion = LiveRegionMode.Polite }
        ) {
            Txt(if (greeted) "Hello to you too!" else text, Type.bubble)
        }
    }
}

/** A hairline above the next-step button, which sits right on wide screens and fills the width on phones. */
@Composable
private fun BottomBar(action: String, onAction: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(Border.hairline).background(Ink.line))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.lg),
            horizontalArrangement = Arrangement.Center
        ) {
            Row(Modifier.widthIn(max = 1040.dp).fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                PushButton(action, onAction, Modifier.widthIn(min = 200.dp))
            }
        }
    }
}
