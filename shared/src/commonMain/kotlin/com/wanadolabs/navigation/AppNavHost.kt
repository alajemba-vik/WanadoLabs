package com.wanadolabs.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.navigation.graphs.homeGraph
import com.wanadolabs.navigation.graphs.labGraph
import com.wanadolabs.navigation.graphs.socialGraph
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.WithBottomBar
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

    val entry by navController.currentBackStackEntryAsState()
    WithBottomBar(entry?.tabDestination(), { navController.goToTopLevel(it) }) {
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
    }
    // An account deletion that stopped part way is finished (or put off) before anything else.
    UnfinishedDeletion()
    // An account deleted on another device is signed out here, with a word to say why.
    AccountCheck()
}

/** The capsule page [this] entry shows, or null when it is not one of the capsule's pages. */
internal fun NavBackStackEntry.tabDestination(): NavDestinations? {
    val destination = destination
    return when {
        destination.hasRoute<NavDestinations.Home>() -> NavDestinations.Home
        destination.hasRoute<NavDestinations.Library>() -> NavDestinations.Library
        destination.hasRoute<NavDestinations.LibraryMine>() -> NavDestinations.LibraryMine
        destination.hasRoute<NavDestinations.LibrarySaved>() -> NavDestinations.LibrarySaved
        destination.hasRoute<NavDestinations.Challenges>() -> NavDestinations.Challenges
        destination.hasRoute<NavDestinations.Profile>() ->
            toRoute<NavDestinations.Profile>().takeIf { it.mode == ProfileMode.OVERVIEW }
        else -> null
    }
}
