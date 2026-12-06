package com.wanadolabs.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.navigation.graphs.homeGraph
import com.wanadolabs.navigation.graphs.labGraph
import com.wanadolabs.navigation.graphs.onboardingGraph
import com.wanadolabs.navigation.graphs.socialGraph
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
    val pending: com.wanadolabs.data.link.PendingLinkStore = org.koin.compose.koinInject()
    val incoming by IncomingLinks.link.collectAsState()
    var openedLink by
        androidx.compose.runtime.saveable.rememberSaveable {
            androidx.compose.runtime.mutableStateOf<String?>(null)
        }
    LaunchedEffect(incoming, onboardingSeen) {
        incoming?.let(pending::keep)
        val link = pending.pending ?: return@LaunchedEffect
        if (!onboardingSeen || openedLink == link.url) return@LaunchedEffect
        openedLink = link.url
        when (link) {
            is com.wanadolabs.data.link.ShareLink.Challenge ->
                navController.navigate(NavDestinations.JoinChallenge(link.token))
            is com.wanadolabs.data.link.ShareLink.League ->
                navController.navigate(NavDestinations.JoinLeague(link.token))
            is com.wanadolabs.data.link.ShareLink.Lab ->
                navController.navigate(NavDestinations.CommunityLab(link.labId))
        }
        IncomingLinks.clear(link)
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
}
