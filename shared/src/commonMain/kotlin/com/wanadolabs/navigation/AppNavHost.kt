package com.wanadolabs.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.navigation.graphs.homeGraph
import com.wanadolabs.navigation.graphs.labGraph
import com.wanadolabs.navigation.graphs.socialGraph
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.screens.account.components.AccountCheck
import com.wanadolabs.ui.screens.account.components.UnfinishedDeletion
import org.koin.compose.viewmodel.koinViewModel

/**
 * The app's pages. Every visit, the first included, starts at Home: there is no welcome flow, and a
 * first lab teaches its controls in place. Each page keeps its saved state (above all its scroll
 * position) while another is on top of it, so going back from a lab lands exactly where the list
 * was left. A share link opens its page straight away (see [LinkViewModel]).
 */
@Composable
fun AppNavHost(workshops: List<WorkshopInfo>, links: LinkViewModel = koinViewModel()) {
    val navController = rememberNavController()
    val link by links.link.collectAsStateWithLifecycle()
    // A share link opens over whatever page is showing, or goes back to its page when that is
    // already open beneath: an invitation opening again after sign-in replaces the sign-in form
    // instead of stacking a second invitation on it.
    LaunchedEffect(link) {
        val opening = link ?: return@LaunchedEffect
        navController.openOnce(opening.destination())
        links.opened()
    }
    LaunchedEffect(navController) { navController.bindToPlatformNavigation() }
    val transitions = NavTransitions(desktop = LocalExpanded.current)

    NavHost(
        navController = navController,
        startDestination = NavDestinations.Home,
        enterTransition = transitions.enter,
        exitTransition = transitions.exit,
        popEnterTransition = transitions.popEnter,
        popExitTransition = transitions.popExit,
    ) {
        homeGraph(navController, workshops)
        socialGraph(navController, workshops)
        labGraph(navController)
    }
    // An account deletion that stopped part way is finished (or put off) before anything else.
    UnfinishedDeletion()
    // An account deleted on another device is signed out here, with a word to say why.
    AccountCheck()
}
