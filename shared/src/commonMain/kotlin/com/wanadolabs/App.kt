package com.wanadolabs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.di.AppModule
import com.wanadolabs.navigation.Navigator
import com.wanadolabs.navigation.Screen
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.screens.home.HomeScreen
import com.wanadolabs.ui.screens.lab.LabScreen
import com.wanadolabs.ui.screens.pathway.PathwayScreen
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import kotlinx.coroutines.launch

/** The whole app. Android and web both call this from their entry points. */
@Composable
fun App() {
    InstallBundledFonts()
    val nav = remember { Navigator() }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf("loading") }
    suspend fun load() { state = "loading"; AppModule.registerFields(); state = if (AppModule.content.load()) "ready" else "offline" }
    LaunchedEffect(Unit) { load() }

    // The background bleeds edge-to-edge; safeDrawingPadding keeps every tappable control clear of
    // notches, the status bar and the gesture/nav bar, which can land on any side once the device is
    // rotated to landscape.
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.ink).safeDrawingPadding()) {
        when {
            state == "loading" -> Message("focus", "Setting up the workshop…", "")
            state == "offline" -> Message("burned", "Connect once to download your first labs", "After that they work without a connection.", "Try again") { scope.launch { load() } }
            else -> when (val screen = nav.current) {
                is Screen.Home -> HomeScreen({ nav.open(Screen.Pathway(it)) }, { nav.open(Screen.Lab(it)) })
                is Screen.Pathway -> PathwayScreen(screen.fieldId, { nav.back() }, { nav.open(Screen.Lab(it)) })
                is Screen.Lab -> LabScreen(screen.labId, { nav.back() }, { nav.replace(Screen.Lab(it)) })
            }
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
