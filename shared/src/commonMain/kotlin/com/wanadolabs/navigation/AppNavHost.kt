package com.wanadolabs.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.navigation.graphs.homeGraph
import com.wanadolabs.navigation.graphs.labGraph
import com.wanadolabs.navigation.graphs.onboardingGraph
import com.wanadolabs.navigation.graphs.socialGraph
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.screens.account.components.UnfinishedDeletion
import org.koin.compose.viewmodel.koinViewModel

/**
 * The app's pages. A first visit starts with the welcome flow, later ones at Home. Each page keeps
 * its saved state (above all its scroll position) while another is on top of it, so going back from
 * a lab lands exactly where the list was left. A share link opens its page (see [LinkViewModel]).
 */
@Composable
fun AppNavHost(
    workshops: List<WorkshopInfo>,
    onboardingSeen: Boolean,
    firstLabId: String?,
    onOnboardingFinished: () -> Unit,
    links: LinkViewModel = koinViewModel(),
) {
    val navController = rememberNavController()
    val link by links.link.collectAsStateWithLifecycle()
    // A share link opens once the welcome flow is done, over whatever page is showing.
    LaunchedEffect(link, onboardingSeen) {
        val opening = link ?: return@LaunchedEffect
        if (!onboardingSeen) return@LaunchedEffect
        navController.navigate(opening.destination()) { launchSingleTop = true }
        links.opened()
    }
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
        socialGraph(navController, workshops)
        labGraph(navController)
    }
    // An account deletion that stopped part way is finished (or put off) before anything else.
    UnfinishedDeletion()
}
