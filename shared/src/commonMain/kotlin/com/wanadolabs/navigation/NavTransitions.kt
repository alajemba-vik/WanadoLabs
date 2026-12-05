package com.wanadolabs.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import com.wanadolabs.ui.theme.Motion
import kotlin.time.Duration.Companion.milliseconds

/**
 * How pages move. Pages push in from the right and slide back out, like the platforms people know;
 * a lab rises like a bench sliding up into view and drops away when you leave it. On a desktop the
 * new page fades in over the old one, which stays opaque until it is covered. Reduced motion cuts
 * straight to the page.
 */
internal class NavTransitions(private val desktop: Boolean) {
    // Read when a page moves, so a change to reduced motion applies at once.
    private val move
        get() = Motion.tween<IntOffset>(MOVE)

    private fun NavBackStackEntry.isLab() = destination.hasRoute<NavDestinations.Lab>()

    /** "Next lab": one lab replacing another. */
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.labToLab() =
        targetState.isLab() && initialState.isLab()

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when {
            Motion.reduced -> EnterTransition.None
            labToLab() -> fadeIn(Motion.tween(LAB_TO_LAB))
            targetState.isLab() -> slideInVertically(move) { it }
            desktop -> fadeIn(Motion.tween(DESKTOP_FADE))
            else -> slideInHorizontally(move) { it }
        }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when {
            Motion.reduced -> ExitTransition.None
            labToLab() -> fadeOut(Motion.tween(LAB_TO_LAB))
            targetState.isLab() -> slideOutVertically(move) { -it / 10 }
            // The old page stays until the new one has faded in over it, then goes at once.
            desktop ->
                fadeOut(
                    tween(
                        durationMillis = 1,
                        delayMillis = DESKTOP_FADE.inWholeMilliseconds.toInt(),
                    )
                )
            else -> slideOutHorizontally(move) { -it / 4 }
        }
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when {
            Motion.reduced -> EnterTransition.None
            initialState.isLab() -> slideInVertically(move) { -it / 10 }
            desktop -> fadeIn(Motion.tween(DESKTOP_FADE))
            else -> slideInHorizontally(move) { -it / 4 }
        }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when {
            Motion.reduced -> ExitTransition.None
            initialState.isLab() -> slideOutVertically(move) { it }
            desktop -> fadeOut(Motion.tween(DESKTOP_FADE))
            else -> slideOutHorizontally(move) { it }
        }
    }
}

// Fast enough to feel responsive beside real work, slow enough to show where a page came from.
private val MOVE = 280.milliseconds
private val LAB_TO_LAB = 180.milliseconds
private val DESKTOP_FADE = 160.milliseconds
