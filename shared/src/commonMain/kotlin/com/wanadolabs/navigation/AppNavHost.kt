package com.wanadolabs.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.navigation.graphs.homeGraph
import com.wanadolabs.navigation.graphs.labGraph
import com.wanadolabs.navigation.graphs.onboardingGraph
import com.wanadolabs.ui.components.LocalExpanded

/**
 * The app's pages. A first visit starts with the welcome flow, later ones at Home. Each page keeps
 * its saved state (above all its scroll position) while another is on top of it, so going back from
 * a lab lands exactly where the list was left.
 */
@Composable
fun AppNavHost(
    workshops: List<WorkshopInfo>,
    onboardingSeen: Boolean,
    firstLabId: String?,
    onOnboardingFinished: () -> Unit,
) {
    val navController = rememberNavController()
    LaunchedEffect(navController) { navController.bindToPlatformNavigation() }
    val start = remember {
        if (onboardingSeen) NavDestinations.Home else NavDestinations.Onboarding
    }
    val transitions = NavTransitions(desktop = LocalExpanded.current)

    NavHost(
        navController = navController,
        startDestination = start,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        onboardingGraph(navController, firstLabId, onOnboardingFinished)
        homeGraph(navController, workshops)
        labGraph(navController)
    }
}
