package com.wanadolabs.navigation

import androidx.navigation.NavController

/**
 * Jumps to a top-level page from the desktop sidebar: Home alone, or Home with that one page on
 * top, so back always leads home rather than through every page visited.
 */
fun NavController.goToTopLevel(destination: NavDestinations) {
    if (destination == NavDestinations.Home) {
        popBackStack(NavDestinations.Home, inclusive = false)
        return
    }
    navigate(destination) {
        popUpTo(NavDestinations.Home)
        launchSingleTop = true
    }
}

/**
 * Opens [labId] in place of the lab on screen, so "Next lab" doesn't stack labs on the back stack.
 */
fun NavController.replaceLab(labId: String) {
    navigate(NavDestinations.Lab(labId)) {
        popUpTo<NavDestinations.Lab> { inclusive = true }
    }
}
