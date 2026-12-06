package com.wanadolabs

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.navigation.AppNavHost
import com.wanadolabs.ui.components.COMPACT_WIDTH
import com.wanadolabs.ui.components.EXPANDED_WIDTH
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.SIDEWAYS_MAX_HEIGHT
import com.wanadolabs.ui.components.WorkshopIndication
import com.wanadolabs.ui.screens.splash.ContentPhase
import com.wanadolabs.ui.screens.splash.SplashScreen
import com.wanadolabs.ui.screens.splash.SplashViewModel
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import org.koin.compose.viewmodel.koinViewModel

/** The whole app. Each platform's entry point starts Koin, then shows this. */
@Composable
fun App() {
    InstallBundledFonts()
    FollowSystemMotion()
    val splash = koinViewModel<SplashViewModel>()
    val state by splash.uiState.collectAsStateWithLifecycle()

    // Each destination paints edge to edge and insets its own controls.
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.ink)) {
        val expanded = maxWidth >= EXPANDED_WIDTH
        CompositionLocalProvider(
            LocalCompact provides (maxWidth < COMPACT_WIDTH),
            LocalExpanded provides expanded,
            LocalSideways provides
                (!expanded && maxWidth >= COMPACT_WIDTH && maxHeight < SIDEWAYS_MAX_HEIGHT),
            // Every clickable in the app uses WanadoLabs' own highlight instead of the platform's
            // grey ripple.
            LocalIndication provides WorkshopIndication,
        ) {
            // The loading screen fades into the app rather than cutting to it.
            Crossfade(
                state.phase == ContentPhase.READY,
                animationSpec = Motion.tween(SPLASH_FADE),
                label = "app-state",
            ) { ready ->
                if (!ready) SplashScreen(state.phase, splash::load)
                else AppNavHost(workshops = state.fields)
            }
        }
    }
}

private val SPLASH_FADE = 320.milliseconds

/**
 * Keeps [Motion] in step with the device's reduce-motion setting, which can change while the app is
 * open (from the quick settings, or another window on the web).
 */
@Composable
private fun FollowSystemMotion() {
    LaunchedEffect(Unit) {
        while (true) {
            Motion.followSystem()
            delay(SYSTEM_MOTION_CHECK)
        }
    }
}

private val SYSTEM_MOTION_CHECK = 1.seconds
