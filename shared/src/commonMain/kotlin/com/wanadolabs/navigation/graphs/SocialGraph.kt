package com.wanadolabs.navigation.graphs

import androidx.compose.runtime.Composable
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
import com.wanadolabs.navigation.goHome
import com.wanadolabs.navigation.goToTopLevel
import com.wanadolabs.ui.components.WithSidebar
import com.wanadolabs.ui.screens.account.RanksScreen
import com.wanadolabs.ui.screens.activity.ActivityScreen
import com.wanadolabs.ui.screens.activity.InvitationScreen
import com.wanadolabs.ui.screens.challenges.ChallengeScreen
import com.wanadolabs.ui.screens.challenges.ChallengesScreen
import com.wanadolabs.ui.screens.community.CommunityScreen
import com.wanadolabs.ui.screens.leagues.LeagueScreen
import com.wanadolabs.ui.screens.leagues.LeaguesScreen
import com.wanadolabs.ui.screens.library.LibraryScreen
import com.wanadolabs.ui.screens.studio.StudioScreen

/** Social destinations reuse the existing application shell and type-safe route system. */
fun NavGraphBuilder.socialGraph(nav: NavController, workshops: List<WorkshopInfo>) {
    @Composable
    fun Page(route: NavDestinations, content: @Composable () -> Unit) =
        WithSidebar(route, workshops, { nav.goToTopLevel(it) }, content)

    val back: () -> Unit = { if (!nav.popBackStack()) nav.goHome() }
    val account: () -> Unit = { nav.navigate(NavDestinations.Profile(ProfileMode.SIGN_IN)) }
    val profile: () -> Unit = { nav.navigate(NavDestinations.Profile()) }
    val library: () -> Unit = { nav.navigate(NavDestinations.Library) }
    val challenge: (String) -> Unit = { nav.navigate(NavDestinations.Challenge(it)) }
    val league: (String) -> Unit = { nav.navigate(NavDestinations.League(it)) }
    val community: (String) -> Unit = { nav.navigate(NavDestinations.CommunityLab(it)) }
    val playCommunity: (String) -> Unit = { nav.navigate(NavDestinations.CommunityBench(it)) }
    val playOwn: (String) -> Unit = { nav.navigate(NavDestinations.Lab(it)) }
    val openResource: (ActivityResource) -> Unit = { resource ->
        when (resource.kind) {
            ResourceKind.CHALLENGE -> challenge(resource.id)
            ResourceKind.LEAGUE -> league(resource.id)
            ResourceKind.COMMUNITY_LAB -> community(resource.id)
            ResourceKind.PROFILE -> profile()
        }
    }

    composable<NavDestinations.Community> {
        Page(NavDestinations.Community) {
            CommunityScreen(back, playCommunity, account, library, challenge)
        }
    }
    composable<NavDestinations.CommunityLab> { entry ->
        val route = entry.toRoute<NavDestinations.CommunityLab>()
        Page(route) {
            val pending: com.wanadolabs.data.link.PendingLinkStore = org.koin.compose.koinInject()
            CommunityScreen(
                {
                    pending.clear()
                    back()
                },
                playCommunity,
                account,
                library,
                challenge,
                route.id,
            )
        }
    }
    composable<NavDestinations.Challenges> {
        Page(NavDestinations.Challenges) {
            ChallengesScreen(back, profile, challenge, { nav.navigate(NavDestinations.Leagues) })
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
        Page(NavDestinations.Leagues) { LeaguesScreen(back, profile, league) }
    }
    composable<NavDestinations.League> { entry ->
        val route = entry.toRoute<NavDestinations.League>()
        Page(route) {
            LeagueScreen(
                route.id,
                back,
                { id, round -> nav.navigate(NavDestinations.RoundBench(id, round)) },
                challenge,
            )
        }
    }
    composable<NavDestinations.Activity> {
        Page(NavDestinations.Activity) { ActivityScreen(back, account, openResource) }
    }
    composable<NavDestinations.Library> {
        Page(NavDestinations.Library) {
            LibraryScreen(
                back,
                account,
                playOwn,
                community,
                { nav.navigate(NavDestinations.StudioEdit(it)) },
            )
        }
    }
    composable<NavDestinations.Ranks> {
        Page(NavDestinations.Ranks) { RanksScreen(back) }
    }
    composable<NavDestinations.StudioEdit> { entry ->
        val route = entry.toRoute<NavDestinations.StudioEdit>()
        Page(route) {
            StudioScreen(
                back,
                playOwn,
                account,
                initialSavedId = route.id,
                onOpenCommunity = community,
            )
        }
    }
    composable<NavDestinations.JoinChallenge> { entry ->
        val route = entry.toRoute<NavDestinations.JoinChallenge>()
        Page(route) {
            val pending: com.wanadolabs.data.link.PendingLinkStore = org.koin.compose.koinInject()
            InvitationScreen(
                ShareLink.Challenge(route.token),
                {
                    pending.clear()
                    back()
                },
                profile,
                { resource ->
                    pending.clear()
                    openResource(resource)
                },
            )
        }
    }
    composable<NavDestinations.JoinLeague> { entry ->
        val route = entry.toRoute<NavDestinations.JoinLeague>()
        Page(route) {
            val pending: com.wanadolabs.data.link.PendingLinkStore = org.koin.compose.koinInject()
            InvitationScreen(
                ShareLink.League(route.token),
                {
                    pending.clear()
                    back()
                },
                profile,
                { resource ->
                    pending.clear()
                    openResource(resource)
                },
            )
        }
    }
}
