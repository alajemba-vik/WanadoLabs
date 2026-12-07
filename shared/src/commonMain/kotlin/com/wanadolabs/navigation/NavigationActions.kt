package com.wanadolabs.navigation

import androidx.navigation.NavController

/**
 * Jumps to a top-level page from the desktop sidebar or the phone's capsule: Home alone, or Home
 * with that one page on top, so back always leads home rather than through every page visited. Like
 * other apps' tab bars, each top-level page keeps its state while another is shown, its scroll
 * position above all: the page left is saved, and the page chosen comes back as it was.
 */
fun NavController.goToTopLevel(destination: NavDestinations) {
    navigate(destination) {
        popUpTo(NavDestinations.Home) { saveState = true }
        launchSingleTop = true
        // Saved state is kept per kind of page, not per workshop: restoring it for a workshop would
        // bring back the last workshop left (Electronics) when another (PC Hardware) is chosen.
        restoreState =
            destination != NavDestinations.Home && destination !is NavDestinations.Workshop
    }
}

/**
 * Back to Home, dropping every page above it. A page opened from a shared link may have no Home
 * beneath it, and then Home opens on top.
 */
fun NavController.goHome() {
    if (!popBackStack(NavDestinations.Home, inclusive = false)) navigate(NavDestinations.Home)
}

/**
 * Goes to workshop [fieldId]'s page by name: back to it when it is beneath, else opened over Home.
 * "Back to workshop" must reach that workshop, not whatever page the lab was opened from.
 */
fun NavController.goToWorkshop(fieldId: String) {
    val workshop = NavDestinations.Workshop(fieldId)
    if (popBackStack(workshop, inclusive = false)) return
    navigate(workshop) {
        popUpTo(NavDestinations.Home)
        launchSingleTop = true
    }
}

/**
 * Opens [destination], or goes back to it, dropping every page above, when it is already open
 * beneath.
 */
fun NavController.openOnce(destination: NavDestinations) {
    if (popBackStack(destination, inclusive = false)) return
    navigate(destination) { launchSingleTop = true }
}

/**
 * Leaves an invitation for what joining opened, [destination]: the invitation and the sign-in and
 * profile steps taken from it give way, so back goes to where the learner was before the link.
 */
inline fun <reified T : NavDestinations> NavController.replaceInvitation(
    destination: NavDestinations
) {
    navigate(destination) { popUpTo<T> { inclusive = true } }
}

/**
 * Opens [labId] in place of the lab on screen, so "Next lab" doesn't stack labs on the back stack.
 */
fun NavController.replaceLab(labId: String) {
    navigate(NavDestinations.Lab(labId)) {
        popUpTo<NavDestinations.Lab> { inclusive = true }
    }
}

/**
 * Opens Home with nothing beneath it, as on a first launch: after a reset there is no way back to
 * the pages that showed the old progress.
 */
fun NavController.startAfresh() {
    navigate(NavDestinations.Home) { popUpTo(graph.id) { inclusive = true } }
}
