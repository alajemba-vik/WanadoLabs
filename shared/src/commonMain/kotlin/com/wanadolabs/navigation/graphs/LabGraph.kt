package com.wanadolabs.navigation.graphs

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.wanadolabs.navigation.NavDestinations
import com.wanadolabs.navigation.goHome
import com.wanadolabs.navigation.replaceLab
import com.wanadolabs.ui.screens.lab.LabScreen

/** A lab takes the whole screen, with no sidebar: the bench is the page. */
fun NavGraphBuilder.labGraph(navController: NavController) {
    composable<NavDestinations.Lab> { entry ->
        val route = entry.toRoute<NavDestinations.Lab>()
        LabScreen(
            // A shared link carries the lab's address form (electronics-p1-05); turn it back into
            // its id.
            labId = NavDestinations.Lab.idFromAddress(route.labId),
            onBack = {
                // Opened from a shared link there may be nothing beneath the lab: go home instead
                // of closing.
                if (!navController.popBackStack()) navController.navigate(NavDestinations.Home)
            },
            onOpenLab = navController::replaceLab,
            onGoHome = navController::goHome,
        )
    }
}
