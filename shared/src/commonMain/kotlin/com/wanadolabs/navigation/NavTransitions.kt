package com.wanadolabs.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import com.wanadolabs.ui.components.tabIndex
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.PageSlide
import com.wanadolabs.ui.theme.tweenOver
import kotlin.time.Duration.Companion.milliseconds

/**
 * How pages move. Pages push in from the right and slide back out, like the platforms people know;
 * a lab rises like a bench sliding up into view and drops away when you leave it. On a desktop the
 * new page fades in over the old one, which stays opaque until it is covered. Reduced motion cuts
 * straight to the page, so the tweens here always play.
 */
internal class NavTransitions(private val desktop: Boolean) {
    /** Every full-screen bench is a lab here, so one bench replacing another always fades. */
    private fun NavBackStackEntry.isLab() =
        destination.hasRoute<NavDestinations.Lab>() ||
            destination.hasRoute<NavDestinations.SafetyLab>() ||
            destination.hasRoute<NavDestinations.ChallengeBench>() ||
            destination.hasRoute<NavDestinations.RoundBench>() ||
            destination.hasRoute<NavDestinations.CommunityBench>() ||
            destination.hasRoute<NavDestinations.ReviewBench>()

    /**
     * Whether a move between two of the phone capsule's pages goes rightwards along it; null when
     * either page isn't one of them. The capsule stays put above both: the page slides in from the
     * side it lies on, and the page leaving fades as it goes, as content under a switch does.
     */
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabRightwards(): Boolean? {
        val to = targetState.tabDestination() ?: return null
        val from = initialState.tabDestination() ?: return null
        return tabIndex(to) >= tabIndex(from)
    }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabEnter(): EnterTransition? =
        tabRightwards()?.let { if (it) PageSlide.forwardEnter else PageSlide.backEnter }

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.tabExit(): ExitTransition? =
        tabRightwards()?.let {
            (if (it) PageSlide.forwardExit else PageSlide.backExit) + PageSlide.fadeLeaving
        }

    /** "Next lab": one lab replacing another. */
    private fun AnimatedContentTransitionScope<NavBackStackEntry>.labToLab() =
        targetState.isLab() && initialState.isLab()

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when {
            Motion.reduced -> EnterTransition.None
            labToLab() -> fadeIn(tweenOver(LAB_TO_LAB))
            targetState.isLab() -> slideInVertically(PageSlide.move) { it }
            desktop -> fadeIn(tweenOver(DESKTOP_FADE))
            else -> tabEnter() ?: PageSlide.forwardEnter
        }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when {
            Motion.reduced -> ExitTransition.None
            labToLab() -> fadeOut(tweenOver(LAB_TO_LAB))
            targetState.isLab() -> slideOutVertically(PageSlide.move) { -it / LAB_DRIFT_DIVISOR }
            // The old page stays until the new one has faded in over it, then goes at once.
            desktop ->
                fadeOut(
                    tween(
                        durationMillis = 1,
                        delayMillis = DESKTOP_FADE.inWholeMilliseconds.toInt(),
                    )
                )
            else -> tabExit() ?: PageSlide.forwardExit
        }
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        when {
            Motion.reduced -> EnterTransition.None
            initialState.isLab() -> slideInVertically(PageSlide.move) { -it / LAB_DRIFT_DIVISOR }
            desktop -> fadeIn(tweenOver(DESKTOP_FADE))
            else -> tabEnter() ?: PageSlide.backEnter
        }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        when {
            Motion.reduced -> ExitTransition.None
            initialState.isLab() -> slideOutVertically(PageSlide.move) { it }
            desktop -> fadeOut(tweenOver(DESKTOP_FADE))
            else -> tabExit() ?: PageSlide.backExit
        }
    }
}

/**
 * The page under a lab moves 1/[LAB_DRIFT_DIVISOR] of its height as the lab rises or drops away.
 */
private const val LAB_DRIFT_DIVISOR = 10
private val LAB_TO_LAB = 180.milliseconds
private val DESKTOP_FADE = 160.milliseconds
