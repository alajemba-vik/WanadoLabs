package com.wanadolabs.navigation.graphs

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.wanadolabs.data.activity.ActivityResource
import com.wanadolabs.data.activity.ResourceKind
import com.wanadolabs.data.link.ShareLink
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.navigation.NavDestinations
import com.wanadolabs.navigation.ProfileMode
import com.wanadolabs.navigation.ShellActions
import com.wanadolabs.navigation.goHome
import com.wanadolabs.navigation.goToTopLevel
import com.wanadolabs.navigation.replaceInvitation
import com.wanadolabs.ui.components.LocalSignIn
import com.wanadolabs.ui.components.WithSidebar
import com.wanadolabs.ui.screens.account.RanksScreen
import com.wanadolabs.ui.screens.activity.ActivityScreen
import com.wanadolabs.ui.screens.activity.InvitationScreen
import com.wanadolabs.ui.screens.challenges.ChallengeScreen
import com.wanadolabs.ui.screens.challenges.ChallengesScreen
import com.wanadolabs.ui.screens.leagues.LeagueScreen
import com.wanadolabs.ui.screens.leagues.LeaguesScreen
import com.wanadolabs.ui.screens.library.LibraryActions
import com.wanadolabs.ui.screens.library.LibraryScreen
import com.wanadolabs.ui.screens.library.LibraryTab
import com.wanadolabs.ui.screens.moderation.ModerationScreen
import com.wanadolabs.ui.screens.studio.StudioLeaveGuard
import com.wanadolabs.ui.screens.studio.StudioScreen

/**
 * The Library (Explore, Mine, Saved), challenges, leagues, activity, ranks, Moderation, and the
 * pages share links open, each with the sidebar on a desktop.
 */
fun NavGraphBuilder.socialGraph(nav: NavController, workshops: List<WorkshopInfo>) {
    val back: () -> Unit = { if (!nav.popBackStack()) nav.goHome() }
    val account: () -> Unit = { nav.navigate(NavDestinations.Profile(ProfileMode.SIGN_IN)) }

    // A page opened signed out (a shared league, say) offers Sign in where its problem shows.
    @Composable
    fun Page(route: NavDestinations, content: @Composable () -> Unit) =
        WithSidebar(route, workshops, { nav.goToTopLevel(it) }, { ShellActions(nav) }) {
            CompositionLocalProvider(LocalSignIn provides account, content = content)
        }
    // Taking part needs a profile: this opens the page with its form open when one is missing.
    val setUp: () -> Unit = {
        nav.navigate(NavDestinations.Profile(ProfileMode.SET_UP)) { launchSingleTop = true }
    }
    val challenge: (String) -> Unit = { nav.navigate(NavDestinations.Challenge(it)) }
    val league: (String) -> Unit = { nav.navigate(NavDestinations.League(it)) }
    val community: (String) -> Unit = { nav.navigate(NavDestinations.CommunityLab(it)) }
    val playCommunity: (String) -> Unit = { nav.navigate(NavDestinations.CommunityBench(it)) }
    val playOwn: (String) -> Unit = { nav.navigate(NavDestinations.Lab(it)) }
    fun ActivityResource.destination(): NavDestinations =
        when (kind) {
            ResourceKind.CHALLENGE -> NavDestinations.Challenge(id)
            ResourceKind.LEAGUE -> NavDestinations.League(id)
            ResourceKind.COMMUNITY_LAB -> NavDestinations.CommunityLab(id)
            ResourceKind.PROFILE -> NavDestinations.Profile()
        }
    val openResource: (ActivityResource) -> Unit = { nav.navigate(it.destination()) }

    val library =
        LibraryActions(
            onBack = back,
            onAccount = account,
            onOwnLab = playOwn,
            onCommunityLab = community,
            onEdit = { nav.navigate(NavDestinations.StudioEdit(it)) },
            onStudio = { nav.navigate(NavDestinations.Studio) },
            onPlayCommunity = playCommunity,
            onChallenge = challenge,
        )
    composable<NavDestinations.Library> {
        Page(NavDestinations.Library) { LibraryScreen(LibraryTab.EXPLORE, library) }
    }
    composable<NavDestinations.LibraryMine> {
        Page(NavDestinations.LibraryMine) { LibraryScreen(LibraryTab.MINE, library) }
    }
    composable<NavDestinations.LibrarySaved> {
        Page(NavDestinations.LibrarySaved) { LibraryScreen(LibraryTab.SAVED, library) }
    }
    composable<NavDestinations.CommunityLab> { entry ->
        val route = entry.toRoute<NavDestinations.CommunityLab>()
        Page(route) { LibraryScreen(LibraryTab.EXPLORE, library, initialLab = route.id) }
    }
    composable<NavDestinations.Challenges> {
        Page(NavDestinations.Challenges) {
            ChallengesScreen(back, setUp, challenge, { nav.navigate(NavDestinations.Leagues) })
        }
    }
    composable<NavDestinations.Challenge> { entry ->
        val route = entry.toRoute<NavDestinations.Challenge>()
        Page(route) {
            ChallengeScreen(
                route.id,
                back,
                { nav.navigate(NavDestinations.ChallengeBench(it)) },
                challenge,
            )
        }
    }
    composable<NavDestinations.Leagues> {
        Page(NavDestinations.Leagues) { LeaguesScreen(back, setUp, league) }
    }
    composable<NavDestinations.League> { entry ->
        val route = entry.toRoute<NavDestinations.League>()
        Page(route) {
            LeagueScreen(
                route.id,
                back,
                { id, round -> nav.navigate(NavDestinations.RoundBench(id, round)) },
                challenge,
                {
                    // After leaving, My leagues, not whatever page led here.
                    nav.popBackStack()
                    nav.navigate(NavDestinations.Leagues) { launchSingleTop = true }
                },
            )
        }
    }
    composable<NavDestinations.Activity> {
        Page(NavDestinations.Activity) { ActivityScreen(back, account, openResource) }
    }
    composable<NavDestinations.Moderation> {
        Page(NavDestinations.Moderation) {
            ModerationScreen(back, { nav.navigate(NavDestinations.ReviewBench(it)) })
        }
    }
    composable<NavDestinations.Ranks> {
        Page(NavDestinations.Ranks) { RanksScreen(back) }
    }
    composable<NavDestinations.StudioEdit> { entry ->
        val route = entry.toRoute<NavDestinations.StudioEdit>()
        val guard = remember { StudioLeaveGuard() }
        WithSidebar(
            route,
            workshops,
            { to -> guard.leave { nav.goToTopLevel(to) } },
            { ShellActions(nav, guard::leave) },
        ) {
            StudioScreen(
                back,
                playOwn,
                account,
                initialSavedId = route.id,
                onOpenCommunity = community,
                leaveGuard = guard,
            )
        }
    }
    composable<NavDestinations.JoinChallenge> { entry ->
        val route = entry.toRoute<NavDestinations.JoinChallenge>()
        Page(route) {
            InvitationScreen(
                ShareLink.Challenge(route.token),
                back,
                setUp,
                navigate = {
                    nav.replaceInvitation<NavDestinations.JoinChallenge>(it.destination())
                },
            )
        }
    }
    composable<NavDestinations.JoinLeague> { entry ->
        val route = entry.toRoute<NavDestinations.JoinLeague>()
        Page(route) {
            InvitationScreen(
                ShareLink.League(route.token),
                back,
                setUp,
                navigate = {
                    nav.replaceInvitation<NavDestinations.JoinLeague>(it.destination())
                },
            )
        }
    }
}
