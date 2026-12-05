package com.wanadolabs.navigation.graphs

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.wanadolabs.navigation.NavDestinations
import com.wanadolabs.ui.screens.onboarding.OnboardingScreen

/**
 * The welcome flow on a first visit. It leaves for Home, or straight into the first lab with Home
 * beneath it.
 */
fun NavGraphBuilder.onboardingGraph(
    navController: NavController,
    firstLabId: String?,
    onFinished: () -> Unit,
) {
    composable<NavDestinations.Onboarding> {
        fun leave() {
            onFinished()
            navController.navigate(NavDestinations.Home) {
                popUpTo(NavDestinations.Onboarding) { inclusive = true }
            }
        }
        OnboardingScreen(
            onStartFirstLab = {
                leave()
                firstLabId?.let { navController.navigate(NavDestinations.Lab(it)) }
            },
            onExploreWorkshop = ::leave,
        )
    }
}
