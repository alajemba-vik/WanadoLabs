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
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.di.AppModule
import com.wanadolabs.navigation.Navigator
import com.wanadolabs.navigation.Screen
import com.wanadolabs.ui.components.PushButton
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
import com.wanadolabs.ui.screens.onboarding.OnboardingScreen
import com.wanadolabs.data.local.PreferencesManager
import org.koin.compose.koinInject
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import kotlinx.coroutines.launch
import com.wanadolabs.ui.theme.Space

/** The whole app. Android and web both call this from their entry points. */
@Composable
fun App() {
    InstallBundledFonts()
    // Route state is intentionally saveable: a device rotation is a change of canvas, not a request to
    // abandon the experiment the person is in the middle of.
    var savedRoute by rememberSaveable { mutableStateOf("home") }
    val nav = remember { Navigator(Screen.fromRoute(savedRoute)) { savedRoute = it } }
    // Each page in the back stack keeps its saved state (above all its scroll position) while a screen is on
    // top of it, so going back from a lab lands exactly where the list was left. A page that is popped
    // forgets its state, so opening it again later starts at the top.
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf("loading") }
    val prefs = koinInject<PreferencesManager>()
    var onboardingSeen by remember { mutableStateOf(prefs.getString("onboarding.workshop.v1") == "seen") }
    suspend fun load() { state = "loading"; state = if (AppModule.content.load()) "ready" else "offline" }
    LaunchedEffect(Unit) {
        load()
        // Then, in the background, update packs the person already has so updates never block a mission.
        if (state == "ready") AppModule.content.updateInstalled()
    }

    // Each destination paints edge to edge and insets its own controls.
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.ink)) {
      val expanded = maxWidth >= com.wanadolabs.ui.components.EXPANDED_WIDTH
      androidx.compose.runtime.CompositionLocalProvider(
          com.wanadolabs.ui.components.LocalCompact provides (maxWidth < com.wanadolabs.ui.components.COMPACT_WIDTH),
          com.wanadolabs.ui.components.LocalExpanded provides expanded,
          com.wanadolabs.ui.components.LocalSideways provides
              (!expanded && maxWidth >= com.wanadolabs.ui.components.COMPACT_WIDTH && maxHeight < com.wanadolabs.ui.components.SIDEWAYS_MAX_HEIGHT),
          // Every clickable in the app uses WanadoLabs' own highlight instead of the platform's grey ripple.
          androidx.compose.foundation.LocalIndication provides com.wanadolabs.ui.components.WorkshopIndication
      ) {
        PlatformBackHandler(nav.stack.size > 1 && nav.current !is Screen.Lab) { nav.back() }
        // The loading screen fades into the app rather than cutting to it.
        Crossfade(state, animationSpec = tween(320), label = "app-state") { shown -> when {
            shown == "loading" -> Box(Modifier.safeScreen(Ink.ink)) { Message("focus", "Setting up the workshop…", "") }
            shown == "offline" -> Box(Modifier.safeScreen(Ink.ink)) { Message("burned", "Connect once to download your first labs", "After that they work without a connection.", "Try again") { scope.launch { load() } } }
            // A first visit earns its way into the product: explain the workshop once, then begin at
            // a real, achievable lab rather than expecting someone to infer the whole model from Home.
            shown == "ready" && !onboardingSeen -> OnboardingScreen(
                onStartFirstLab = {
                    prefs.putString("onboarding.workshop.v1", "seen")
                    onboardingSeen = true
                    AppModule.content.catalog?.fields?.firstOrNull { it.active }?.labs?.minByOrNull { it.order }?.let { nav.open(Screen.Lab(it.id)) }
                },
                onExploreWorkshop = {
                    prefs.putString("onboarding.workshop.v1", "seen")
                    onboardingSeen = true
                }
            )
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
                    // Fast enough to feel responsive beside real work, slow enough to preserve
                    // where a page came from. Longer slides made the app feel ornamental.
                    val move = tween<IntOffset>(280, easing = FastOutSlowInEasing)
                    val lab = (if (back) initialState.last() else targetState.last()) is Screen.Lab
                    when {
                        com.wanadolabs.ui.theme.Motion.reduced -> EnterTransition.None togetherWith ExitTransition.None
                        // Desktop: the new page fades in on top while the old one stays fully opaque beneath it,
                        // and the old one only goes once the new one is solid. A plain cross-fade let the dark app
                        // background show through halfway, like the lights dipping. The sidebar is identical
                        // on both pages, so it doesn't move at all.
                        expanded && !lab -> fadeIn(tween(160)) togetherWith fadeOut(tween(1, delayMillis = 160))
                        forward && lab -> slideInVertically(move) { it } togetherWith slideOutVertically(move) { -it / 10 }
                        back && lab -> slideInVertically(move) { -it / 10 } togetherWith slideOutVertically(move) { it }
                        forward -> slideInHorizontally(move) { it } togetherWith slideOutHorizontally(move) { -it / 4 }
                        back -> slideInHorizontally(move) { -it / 4 } togetherWith slideOutHorizontally(move) { it }
                        else -> fadeIn(tween(180)) togetherWith fadeOut(tween(180))   // replace: lab to next lab, same kind of screen
                    }.apply { targetContentZIndex = if (back && !(expanded && !lab)) -1f else 1f }
                },
                label = "screens"
            ) { stack -> val screen = stack.last()
              val key = "${stack.size}:${screen.route()}"
              pages.SaveableStateProvider(key) {
              androidx.compose.runtime.DisposableEffect(key) {
                  onDispose { if (nav.stack.size < stack.size || nav.stack.getOrNull(stack.size - 1) != screen) pages.removeState(key) }
              }
              // Desktop: every screen but a lab sits beside the sidebar.
              if (expanded && screen !is Screen.Lab) androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
                  com.wanadolabs.ui.components.WorkshopSidebar(screen, { nav.goTo(it) })
                  com.wanadolabs.ui.components.SidebarDivider()
                  Box(Modifier.weight(1f).fillMaxSize()) { ScreenFor(screen, nav) }
              } else ScreenFor(screen, nav)
              }
            }
        } }
      }
    }
}

@Composable
private fun ScreenFor(screen: Screen, nav: Navigator) {
                when (screen) {
                is Screen.Home -> HomeScreen(
                    onOpenField = { nav.open(Screen.Pathway(it)) },
                    onOpenLab = { nav.open(Screen.Lab(it)) },
                    onOpenSettings = { nav.open(Screen.Settings) },
                    onOpenProfile = { nav.open(Screen.Account(it)) },
                    onOpenStudio = { nav.open(Screen.Studio) }
                )
                is Screen.Pathway -> PathwayScreen(screen.fieldId, { nav.back() }, { nav.open(Screen.Lab(it)) })
                is Screen.Lab -> LabScreen(screen.labId, { nav.back() }, { nav.replace(Screen.Lab(it)) })
                is Screen.Settings -> SettingsScreen { nav.back() }
                is Screen.Studio -> StudioScreen({ nav.back() }, { nav.open(Screen.Lab(it)) }, { nav.open(Screen.Account("signin")) })
                is Screen.Account -> AccountScreen(
                    onBack = { nav.back() },
                    onOpenSettings = { nav.open(Screen.Settings) },
                    mode = when (screen.mode) { "signup" -> ProfileMode.SIGN_UP; "signin" -> ProfileMode.SIGN_IN; else -> ProfileMode.OVERVIEW },
                    onOpenLab = { nav.open(Screen.Lab(it)) }
                )
                }
}

/** A screen whose background fills the display while its content stays clear of the notch and system bars. */
private fun Modifier.safeScreen(background: androidx.compose.ui.graphics.Color): Modifier = fillMaxSize().background(background).safeDrawingPadding()




@Composable
private fun Message(pose: String, title: String, text: String, action: String = "", onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxSize().padding(Space.xxl), verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally) {
        Mascot(pose, 110.dp)
        Txt(title, Type.displayLg, Ink.paper, Modifier.widthIn(max = 440.dp), align = TextAlign.Center)
        if (text.isNotEmpty()) Txt(text, Type.body, Ink.paper, Modifier.widthIn(max = 440.dp), align = TextAlign.Center)
        if (action.isNotEmpty()) PushButton(action, onAction, Modifier.widthIn(min = 200.dp, max = 360.dp))
    }
}
