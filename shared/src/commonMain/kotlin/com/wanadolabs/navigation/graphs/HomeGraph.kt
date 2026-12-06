package com.wanadolabs.navigation.graphs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.navigation.NavDestinations
import com.wanadolabs.navigation.ProfileMode
import com.wanadolabs.navigation.ProfileModeNavType
import com.wanadolabs.navigation.ShellActions
import com.wanadolabs.navigation.goToTopLevel
import com.wanadolabs.navigation.startAfresh
import com.wanadolabs.ui.components.WithSidebar
import com.wanadolabs.ui.screens.account.AccountScreen
import com.wanadolabs.ui.screens.home.HomeScreen
import com.wanadolabs.ui.screens.pathway.PathwayScreen
import com.wanadolabs.ui.screens.settings.LicencesScreen
import com.wanadolabs.ui.screens.settings.SettingsScreen
import com.wanadolabs.ui.screens.studio.StudioLeaveGuard
import com.wanadolabs.ui.screens.studio.StudioScreen
import kotlin.reflect.typeOf

/** Home and the pages reached from it. On a desktop each sits beside the sidebar. */
fun NavGraphBuilder.homeGraph(navController: NavController, workshops: List<WorkshopInfo>) {
    @Composable
    fun Page(current: NavDestinations, content: @Composable () -> Unit) =
        WithSidebar(
            current,
            workshops,
            { navController.goToTopLevel(it) },
            { ShellActions(navController) },
            content,
        )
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
                onOpenCommunity = { navController.navigate(NavDestinations.Library) },
                onOpenChallenges = { navController.navigate(NavDestinations.Challenges) },
            )
        }
    }
    composable<NavDestinations.Workshop> { entry ->
        val route = entry.toRoute<NavDestinations.Workshop>()
        Page(route) { PathwayScreen(route.fieldId, back, ::openLab) }
    }
    composable<NavDestinations.Studio> {
        val guard = remember { StudioLeaveGuard() }
        WithSidebar(
            NavDestinations.Studio,
            workshops,
            { to ->
                // Studio's own entry stays put; any other asks first if the lab is unsaved.
                if (to != NavDestinations.Studio) guard.leave { navController.goToTopLevel(to) }
            },
            { ShellActions(navController, guard::leave) },
        ) {
            StudioScreen(
                back,
                ::openLab,
                onOpenAccount = {
                    navController.navigate(NavDestinations.Profile(ProfileMode.SIGN_IN))
                },
                onOpenCommunity = { navController.navigate(NavDestinations.CommunityLab(it)) },
                leaveGuard = guard,
            )
        }
    }
    composable<NavDestinations.Profile>(
        typeMap = mapOf(typeOf<ProfileMode>() to ProfileModeNavType)
    ) { entry ->
        val route = entry.toRoute<NavDestinations.Profile>()
        Page(route) {
            AccountScreen(
                onBack = back,
                onOpenSettings = { navController.navigate(NavDestinations.Settings) },
                mode = route.mode,
                onOpenLab = ::openLab,
                onLibrary = { navController.navigate(NavDestinations.LibraryMine) },
                onRanks = { navController.navigate(NavDestinations.Ranks) },
                onActivity = { navController.navigate(NavDestinations.Activity) },
                onModeration = { navController.navigate(NavDestinations.Moderation) },
            )
        }
    }
    composable<NavDestinations.Settings> {
        Page(NavDestinations.Settings) {
            SettingsScreen(
                onBack = back,
                onReset = navController::startAfresh,
                onSignIn = {
                    navController.navigate(NavDestinations.Profile(ProfileMode.SIGN_IN))
                },
                onLicences = { navController.navigate(NavDestinations.Licences) },
            )
        }
    }
    composable<NavDestinations.Licences> {
        Page(NavDestinations.Licences) { LicencesScreen(back) }
    }
}
