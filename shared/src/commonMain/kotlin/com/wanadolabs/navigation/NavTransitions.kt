package com.wanadolabs.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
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

/**
 * How pages move. Pages push in from the right and slide back out, like the platforms people know;
 * a lab rises like a bench sliding up into view and drops away when you leave it. On a desktop the
 * new page fades in over the old one, which stays opaque until it is covered. Reduced motion cuts
 * straight to the page.
 */
internal class NavTransitions(private val desktop: Boolean) {
    // Fast enough to feel responsive beside real work, slow enough to show where a page came from.
    private val move = tween<IntOffset>(280, easing = FastOutSlowInEasing)

    private fun NavBackStackEntry.isLab() = destination.hasRoute<NavDestinations.Lab>()

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when {
            Motion.reduced -> EnterTransition.None
            targetState.isLab() && initialState.isLab() -> fadeIn(tween(180)) // one lab to the next
            targetState.isLab() -> slideInVertically(move) { it }
            desktop -> fadeIn(tween(160))
            else -> slideInHorizontally(move) { it }
        }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when {
            Motion.reduced -> ExitTransition.None
            targetState.isLab() && initialState.isLab() -> fadeOut(tween(180))
            targetState.isLab() -> slideOutVertically(move) { -it / 10 }
            desktop -> fadeOut(tween(1, delayMillis = 160))
            else -> slideOutHorizontally(move) { -it / 4 }
        }
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when {
            Motion.reduced -> EnterTransition.None
            initialState.isLab() -> slideInVertically(move) { -it / 10 }
            desktop -> fadeIn(tween(160))
            else -> slideInHorizontally(move) { -it / 4 }
        }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when {
            Motion.reduced -> ExitTransition.None
            initialState.isLab() -> slideOutVertically(move) { it }
            desktop -> fadeOut(tween(160))
            else -> slideOutHorizontally(move) { it }
        }
    }
}
