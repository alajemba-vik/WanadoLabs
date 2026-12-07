package com.wanadolabs.navigation.graphs

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.wanadolabs.navigation.NavDestinations
import com.wanadolabs.navigation.goHome
import com.wanadolabs.navigation.goToWorkshop
import com.wanadolabs.navigation.replaceLab
import com.wanadolabs.ui.screens.lab.LabOrigin
import com.wanadolabs.ui.screens.lab.LabRequest
import com.wanadolabs.ui.screens.lab.LabScreen

/** A lab takes the whole screen, with no sidebar: the bench is the page. */
fun NavGraphBuilder.labGraph(navController: NavController) {
    // Opened from a shared link there may be nothing beneath the bench: go home instead.
    val leave: () -> Unit = { if (!navController.popBackStack()) navController.goHome() }
    val openSafetyLab: (String) -> Unit = { navController.navigate(NavDestinations.SafetyLab(it)) }
    composable<NavDestinations.Lab> { entry ->
        val route = entry.toRoute<NavDestinations.Lab>()
        LabScreen(
            // A shared link carries the lab's address form (electronics-p1-05); turn it back into
            // its id.
            request = LabRequest.Ordinary(NavDestinations.Lab.idFromAddress(route.labId)),
            onBack = leave,
            onOpenLab = navController::replaceLab,
            onGoHome = navController::goHome,
            onOpenWorkshop = navController::goToWorkshop,
            onOpenSafetyLab = openSafetyLab,
            // A Lab Studio lab made for an older version opens in Lab Studio in the lab's place.
            onEditInStudio = { savedId ->
                navController.navigate(NavDestinations.StudioEdit(savedId)) {
                    popUpTo<NavDestinations.Lab> { inclusive = true }
                }
            },
        )
    }
    composable<NavDestinations.SafetyLab> { entry ->
        val route = entry.toRoute<NavDestinations.SafetyLab>()
        LabScreen(
            request =
                LabRequest.Ordinary(
                    NavDestinations.Lab.idFromAddress(route.labId),
                    LabOrigin.LAB,
                ),
            onBack = leave,
            onOpenLab = navController::replaceLab,
            onGoHome = navController::goHome,
            onOpenWorkshop = navController::goToWorkshop,
        )
    }
    composable<NavDestinations.CommunityBench> { entry ->
        val route = entry.toRoute<NavDestinations.CommunityBench>()
        LabScreen(
            LabRequest.Community(route.id),
            leave,
            navController::replaceLab,
            navController::goHome,
            navController::goToWorkshop,
        )
    }
    composable<NavDestinations.ChallengeBench> { entry ->
        val route = entry.toRoute<NavDestinations.ChallengeBench>()
        LabScreen(
            LabRequest.Challenge(route.id),
            leave,
            navController::replaceLab,
            navController::goHome,
            navController::goToWorkshop,
            onNextInSequence = {
                navController.navigate(route) {
                    popUpTo<NavDestinations.ChallengeBench> { inclusive = true }
                }
            },
        )
    }
    composable<NavDestinations.RoundBench> { entry ->
        val route = entry.toRoute<NavDestinations.RoundBench>()
        LabScreen(
            LabRequest.Round(route.leagueId, route.roundId),
            leave,
            navController::replaceLab,
            navController::goHome,
            navController::goToWorkshop,
            onNextInSequence = {
                navController.navigate(route) {
                    popUpTo<NavDestinations.RoundBench> { inclusive = true }
                }
            },
        )
    }
    composable<NavDestinations.ReviewBench> { entry ->
        val route = entry.toRoute<NavDestinations.ReviewBench>()
        LabScreen(
            LabRequest.Review(route.labId),
            leave,
            navController::replaceLab,
            navController::goHome,
            navController::goToWorkshop,
        )
    }
}
