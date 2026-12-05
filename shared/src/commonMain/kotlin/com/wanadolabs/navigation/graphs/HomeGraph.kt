package com.wanadolabs.navigation.graphs

import androidx.compose.runtime.Composable
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.navigation.NavDestinations
import com.wanadolabs.navigation.goToTopLevel
import com.wanadolabs.ui.components.WithSidebar
import com.wanadolabs.ui.screens.account.AccountScreen
import com.wanadolabs.ui.screens.account.ProfileMode
import com.wanadolabs.ui.screens.home.HomeScreen
import com.wanadolabs.ui.screens.pathway.PathwayScreen
import com.wanadolabs.ui.screens.settings.SettingsScreen
import com.wanadolabs.ui.screens.studio.StudioScreen

/** Home and the pages reached from it. On a desktop each sits beside the sidebar. */
fun NavGraphBuilder.homeGraph(navController: NavController, fields: List<FieldInfo>) {
    @Composable
    fun Page(current: NavDestinations, content: @Composable () -> Unit) =
        WithSidebar(current, fields, { navController.goToTopLevel(it) }, content)
    fun openLab(id: String) = navController.navigate(NavDestinations.Lab(id))
    val back: () -> Unit = { navController.popBackStack() }

    composable<NavDestinations.Home> {
        Page(NavDestinations.Home) {
            HomeScreen(
                onOpenField = { navController.navigate(NavDestinations.Workshop(it)) },
                onOpenLab = ::openLab,
                onOpenSettings = { navController.navigate(NavDestinations.Settings) },
                onOpenProfile = { navController.navigate(NavDestinations.Profile(it)) },
                onOpenStudio = { navController.navigate(NavDestinations.Studio) },
            )
        }
    }
    composable<NavDestinations.Workshop> { entry ->
        val route = entry.toRoute<NavDestinations.Workshop>()
        Page(route) { PathwayScreen(route.fieldId, back, ::openLab) }
    }
    composable<NavDestinations.Studio> {
        Page(NavDestinations.Studio) {
            StudioScreen(
                back,
                ::openLab,
                onOpenAccount = { navController.navigate(NavDestinations.Profile("signin")) },
            )
        }
    }
    composable<NavDestinations.Profile> { entry ->
        val route = entry.toRoute<NavDestinations.Profile>()
        Page(route) {
            AccountScreen(
                onBack = back,
                onOpenSettings = { navController.navigate(NavDestinations.Settings) },
                mode =
                    when (route.mode) {
                        "signup" -> ProfileMode.SIGN_UP
                        "signin" -> ProfileMode.SIGN_IN
                        else -> ProfileMode.OVERVIEW
                    },
                onOpenLab = ::openLab,
            )
        }
    }
    composable<NavDestinations.Settings> {
        Page(NavDestinations.Settings) { SettingsScreen(onBack = back) }
    }
}
