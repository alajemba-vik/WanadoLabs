package com.wanadolabs

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.IntOffset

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
import com.wanadolabs.AppConfig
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
import com.wanadolabs.ui.screens.account.AccountScreen
import com.wanadolabs.ui.screens.account.ProfileMode
import com.wanadolabs.ui.screens.studio.StudioScreen
import com.wanadolabs.data.prefGet
import com.wanadolabs.data.prefSet
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
    val nav = remember { Navigator(Screen.fromRoute(savedRoute)) { savedRoute = it } }
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf("loading") }
    var confirmLeaveLab by remember { mutableStateOf(false) }
    suspend fun load() { state = "loading"; AppModule.registerFields(); state = if (AppModule.content.load()) "ready" else "offline" }
    LaunchedEffect(Unit) {
        load()
        // Then, in the background, update packs the person already has so updates never block a mission.
        if (state == "ready") AppModule.content.updateInstalled()
    }

    // Every screen paints its own background edge to edge, under the status bar, notch and home
    // indicator. Home and the map keep their art full-bleed and pad only their controls; the other
    // screens are padded as a whole by safeScreen, over their own background colour.
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.ink)) {
        PlatformBackHandler(nav.stack.size > 1) {
            if (nav.current is Screen.Lab) confirmLeaveLab = true else nav.back()
        }
        // The loading screen fades into the app rather than cutting to it.
        Crossfade(state, animationSpec = tween(320), label = "app-state") { shown -> when {
            shown == "loading" -> Box(Modifier.safeScreen(Ink.ink)) { Message("focus", "Setting up the workshop…", "") }
            shown == "offline" -> Box(Modifier.safeScreen(Ink.ink)) { Message("burned", "Connect once to download your first labs", "After that they work without a connection.", "Try again") { scope.launch { load() } } }
            // Screens push in from the right and slide back out when you go back, like the platforms
            // people already know. The covered screen stays opaque, so there is no flash between them.
            else -> AnimatedContent(
                targetState = nav.stack,
                contentKey = { it.size to it.last() },
                transitionSpec = {
                    // Every screen is opaque and nothing fades over anything (fading textured screens
                    // through each other reads as ghosting). Pages push sideways; a lab rises like a
                    // bench sliding up into view, and drops away when you leave it.
                    val forward = targetState.size > initialState.size
                    val back = targetState.size < initialState.size
                    val move = tween<IntOffset>(360, easing = FastOutSlowInEasing)
                    val lab = (if (back) initialState.last() else targetState.last()) is Screen.Lab
                    when {
                        com.wanadolabs.ui.theme.Motion.reduced -> EnterTransition.None togetherWith ExitTransition.None
                        forward && lab -> slideInVertically(move) { it } togetherWith slideOutVertically(move) { -it / 10 }
                        back && lab -> slideInVertically(move) { -it / 10 } togetherWith slideOutVertically(move) { it }
                        forward -> slideInHorizontally(move) { it } togetherWith slideOutHorizontally(move) { -it / 4 }
                        back -> slideInHorizontally(move) { -it / 4 } togetherWith slideOutHorizontally(move) { it }
                        else -> fadeIn(tween(200)) togetherWith fadeOut(tween(200))   // replace: lab to next lab, same kind of screen
                    }.apply { targetContentZIndex = if (back) -1f else 1f }
                },
                label = "screens"
            ) { stack -> when (val screen = stack.last()) {
                is Screen.Home -> HomeScreen(
                    onOpenField = { nav.open(Screen.Pathway(it)) },
                    onOpenLab = { nav.open(Screen.Lab(it)) },
                    onOpenSettings = { nav.open(Screen.Settings) },
                    onOpenProfile = { nav.open(Screen.Account(it)) },
                    onOpenStudio = { nav.open(Screen.Studio) }
                )
                is Screen.Pathway -> PathwayScreen(screen.fieldId, { nav.back() }, { nav.open(Screen.Lab(it)) })
                is Screen.Lab -> Box(Modifier.safeScreen(Ink.ink)) { LabScreen(screen.labId, { nav.back() }, { nav.replace(Screen.Lab(it)) }) }
                is Screen.Settings -> Box(Modifier.safeScreen(Ink.canvas)) { SettingsScreen { nav.back() } }
                is Screen.Studio -> Box(Modifier.safeScreen(Ink.canvas)) { StudioScreen({ nav.back() }, { nav.open(Screen.Lab(it)) }, { nav.open(Screen.Account("signin")) }) }
                is Screen.Account -> Box(Modifier.safeScreen(Ink.canvas)) { AccountScreen(
                    onBack = { nav.back() },
                    onOpenSettings = { nav.open(Screen.Settings) },
                    mode = when (screen.mode) { "signup" -> ProfileMode.SIGN_UP; "signin" -> ProfileMode.SIGN_IN; else -> ProfileMode.OVERVIEW }
                ) }
            } }
        } }
        if (confirmLeaveLab) LeaveLabDialog({ confirmLeaveLab = false }, { confirmLeaveLab = false; nav.back() })
    }
}

/** A screen whose background fills the display while its content stays clear of the notch and system bars. */
private fun Modifier.safeScreen(background: androidx.compose.ui.graphics.Color): Modifier = fillMaxSize().background(background).safeDrawingPadding()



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
