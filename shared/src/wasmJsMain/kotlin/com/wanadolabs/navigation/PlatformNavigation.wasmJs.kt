package com.wanadolabs.navigation

import androidx.navigation.ExperimentalBrowserHistoryApi
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.bindToBrowserNavigation
import androidx.navigation.toRoute
import com.wanadolabs.data.link.ShareLink
import kotlinx.browser.window
import kotlinx.serialization.serializer
import org.w3c.dom.PopStateEvent
import org.w3c.dom.events.Event

/**
 * The address bar shows the page after the #, such as #lab/electronics-p1-05, and the browser's
 * back and forward buttons move through the app. Because the addresses are our own, opening one (a
 * shared link, a reload, or an address typed by hand) is handled here; the library handles back and
 * forward.
 */
@OptIn(ExperimentalBrowserHistoryApi::class)
actual suspend fun NavController.bindToPlatformNavigation() {
    // A shared link (/c/…, /l/…, /lab/…) opens through the same path as on the phones.
    val shared = ShareLink.parse(window.location.href)
    if (shared != null && window.location.hash.isEmpty()) IncomingLinks.receive(shared.url)
    else openAddressBar()
    val typedByHand: (Event) -> Unit = { event ->
        if ((event as PopStateEvent).state == null) openAddressBar()
    }
    window.addEventListener("popstate", typedByHand)
    try {
        bindToBrowserNavigation { "#" + address(it) }
    } finally {
        window.removeEventListener("popstate", typedByHand)
    }
}

/**
 * Goes to the page named in the address bar. An address the app has no page for (a mistyped or
 * outdated link) leaves the app where it is.
 */
private fun NavController.openAddressBar() {
    val typed = decodeURIComponent(window.location.hash.substringAfter('#', ""))
    if (typed.isEmpty()) return
    val route = RENAMED[typed] ?: typed
    try {
        navigate(route)
    } catch (_: IllegalArgumentException) {
        // navigate() throws this for a route no destination matches.
    }
}

/**
 * Addresses of pages that were renamed, and the page each now opens, so bookmarks and links shared
 * before still work: Community became the Library's Explore tab.
 */
private val RENAMED = mapOf("community" to "library")

/**
 * A readable address for each page that opens the same page when shared. It follows the route
 * patterns navigation builds from each destination's serial name: `lab/{labId}`,
 * `workshop/{fieldId}`, `profile?mode={mode}`.
 */
private fun address(entry: NavBackStackEntry): String {
    val destination = entry.destination
    return when {
        destination.hasRoute<NavDestinations.CommunityLab>() ->
            "community-lab/${entry.toRoute<NavDestinations.CommunityLab>().id}"
        destination.hasRoute<NavDestinations.Challenge>() ->
            "challenge/${entry.toRoute<NavDestinations.Challenge>().id}"
        destination.hasRoute<NavDestinations.League>() ->
            "league/${entry.toRoute<NavDestinations.League>().id}"
        destination.hasRoute<NavDestinations.JoinChallenge>() ->
            "join-challenge/${entry.toRoute<NavDestinations.JoinChallenge>().token}"
        destination.hasRoute<NavDestinations.JoinLeague>() ->
            "join-league/${entry.toRoute<NavDestinations.JoinLeague>().token}"
        destination.hasRoute<NavDestinations.StudioEdit>() ->
            "studio-edit/${entry.toRoute<NavDestinations.StudioEdit>().id}"
        destination.hasRoute<NavDestinations.CommunityBench>() ->
            "community-bench/${entry.toRoute<NavDestinations.CommunityBench>().id}"
        destination.hasRoute<NavDestinations.ChallengeBench>() ->
            "challenge-bench/${entry.toRoute<NavDestinations.ChallengeBench>().id}"
        destination.hasRoute<NavDestinations.ReviewBench>() ->
            "review-bench/${entry.toRoute<NavDestinations.ReviewBench>().labId}"
        destination.hasRoute<NavDestinations.RoundBench>() -> {
            val route = entry.toRoute<NavDestinations.RoundBench>()
            "round-bench/${route.leagueId}/${route.roundId}"
        }
        destination.hasRoute<NavDestinations.Lab>() ->
            routeName<NavDestinations.Lab>() +
                "/" +
                NavDestinations.Lab.address(entry.toRoute<NavDestinations.Lab>().labId)
        destination.hasRoute<NavDestinations.SafetyLab>() ->
            routeName<NavDestinations.SafetyLab>() +
                "/" +
                NavDestinations.Lab.address(entry.toRoute<NavDestinations.SafetyLab>().labId)
        destination.hasRoute<NavDestinations.Workshop>() ->
            routeName<NavDestinations.Workshop>() +
                "/" +
                entry.toRoute<NavDestinations.Workshop>().fieldId
        destination.hasRoute<NavDestinations.Profile>() ->
            when (val mode = entry.toRoute<NavDestinations.Profile>().mode) {
                ProfileMode.OVERVIEW -> routeName<NavDestinations.Profile>()
                else -> {
                    val profile = serializer<NavDestinations.Profile>().descriptor
                    val modeArgument = profile.getElementName(0)
                    "${profile.serialName}?$modeArgument=${ProfileModeNavType.serializeAsValue(mode)}"
                }
            }
        else -> destination.route.orEmpty()
    }
}

/** A destination's serial name, the first part of its route. */
private inline fun <reified T> routeName(): String = serializer<T>().descriptor.serialName

private external fun decodeURIComponent(encoded: String): String

/** Replaces the current history entry's address, keeping the state navigation stored in it. */
actual fun showAddress(page: String) {
    window.history.replaceState(window.history.state, "", "#$page")
}
