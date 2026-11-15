package com.wanadolabs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.di.AppModule
import com.wanadolabs.navigation.Navigator
import com.wanadolabs.navigation.Screen
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.PlatformBackHandler
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.screens.home.HomeScreen
import com.wanadolabs.ui.screens.lab.LabScreen
import com.wanadolabs.ui.screens.pathway.PathwayScreen
import com.wanadolabs.ui.screens.settings.SettingsScreen
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.floatingShadow
import kotlinx.coroutines.launch

/** The whole app. Android and web both call this from their entry points. */
@Composable
fun App() {
    InstallBundledFonts()
    // Route state is intentionally saveable: a device rotation is a change of canvas, not a request to
    // abandon the experiment the person is in the middle of.
    var savedRoute by rememberSaveable { mutableStateOf("home") }
    // Map position is part of a learner's place in the product, just like the route. A trip into a
    // lab must not strand them back at the map's starting gate.
    var savedMapScrolls by rememberSaveable { mutableStateOf(emptyMap<String, Int>()) }
    val nav = remember { Navigator(Screen.fromRoute(savedRoute)) { savedRoute = it } }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf("loading") }
    var confirmLeaveLab by remember { mutableStateOf(false) }
    suspend fun load() { state = "loading"; AppModule.registerFields(); state = if (AppModule.content.load()) "ready" else "offline" }
    LaunchedEffect(Unit) { load() }

    // The background bleeds edge-to-edge; safeDrawingPadding keeps every tappable control clear of
    // notches, the status bar and the gesture/nav bar, which can land on any side once the device is
    // rotated to landscape.
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.ink).safeDrawingPadding()) {
        PlatformBackHandler(nav.stack.size > 1) {
            if (nav.current is Screen.Lab) confirmLeaveLab = true else nav.back()
        }
        when {
            state == "loading" -> Message("focus", "Setting up the workshop…", "")
            state == "offline" -> Message("burned", "Connect once to download your first labs", "After that they work without a connection.", "Try again") { scope.launch { load() } }
            else -> when (val screen = nav.current) {
                is Screen.Home -> HomeScreen({ nav.open(Screen.Pathway(it)) }, { nav.open(Screen.Lab(it)) }, { nav.open(Screen.Settings) })
                is Screen.Pathway -> PathwayScreen(
                    fieldId = screen.fieldId,
                    onBack = { nav.back() },
                    onOpenLab = { nav.open(Screen.Lab(it)) },
                    initialScroll = savedMapScrolls[screen.fieldId] ?: 0,
                    onScrollChanged = { position ->
                        if (savedMapScrolls[screen.fieldId] != position) {
                            savedMapScrolls = savedMapScrolls + (screen.fieldId to position)
                        }
                    }
                )
                is Screen.Lab -> LabScreen(screen.labId, { nav.back() }, { nav.replace(Screen.Lab(it)) })
                is Screen.Settings -> SettingsScreen { nav.back() }
            }
        }
        if (confirmLeaveLab) LeaveLabDialog({ confirmLeaveLab = false }, { confirmLeaveLab = false; nav.back() })
    }
}

@Composable
private fun LeaveLabDialog(stay: () -> Unit, leave: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val amount by animateFloatAsState(if (shown) 1f else 0f, tween(210))
    Box(Modifier.fillMaxSize().background(Ink.ink.copy(alpha = 0.55f)).clickable { stay() }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 390.dp).padding(20.dp).graphicsLayer { alpha = amount; scaleX = 0.94f + 0.06f * amount; scaleY = 0.94f + 0.06f * amount }
                .floatingShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Mascot("thinking", 84.dp)
            Txt("Leave this lab?", Type.displayLg, align = TextAlign.Center)
            Txt("Your completed stars are safe, but this in-progress build will be lost.", Type.body, Ink.ink2, align = TextAlign.Center)
            PushButton("Keep building", stay, Modifier.fillMaxWidth())
            QuietButton("Leave lab", leave, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Message(pose: String, title: String, text: String, action: String = "", onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Mascot(pose, 110.dp)
        Txt(title, Type.displayLg, Ink.paper, Modifier.widthIn(max = 440.dp), align = TextAlign.Center)
        if (text.isNotEmpty()) Txt(text, Type.body, Ink.paper, Modifier.widthIn(max = 440.dp), align = TextAlign.Center)
        if (action.isNotEmpty()) PushButton(action, onAction, Modifier.width(200.dp))
    }
}
