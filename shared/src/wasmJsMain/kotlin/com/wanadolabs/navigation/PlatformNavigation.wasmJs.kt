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
 * The address bar shows the page as a path, such as /lab/electronics-p1-05 or /library, and the
 * browser's back and forward buttons move through the app. firebase.json serves index.html for
 * every path, and its `<base href="/">` loads the app's files from the root whatever the path.
 * Because the addresses are our own, opening one (a shared link, a reload, or an address typed by
 * hand) is handled here; the library handles back and forward.
 */
@OptIn(ExperimentalBrowserHistoryApi::class)
actual suspend fun NavController.bindToPlatformNavigation() {
    val location = window.location
    val page = addressBarPage()
    // A page this app wrote keeps navigation's state in its history entry, so a reload of it is
    // not a share link, even when it is a lab's own address (/lab/electronics-p1-01).
    val reloaded = window.history.state != null
    val shared = ShareLink.parse(location.href).takeIf { location.hash.isEmpty() }
    // The library writes each address after the path it finds here, so it starts from the root.
    // With no state it replaces this entry instead of adding one: a reload opens its page once.
    window.history.replaceState(null, "", "/")
    // A shared link (/c/…, /l/…, /lab/…) opens through the same path as on the phones.
    if (shared != null && !(reloaded && shared is ShareLink.OfficialLab))
        IncomingLinks.receive(shared.url)
    else open(page)
    val typedByHand: (Event) -> Unit = { event ->
        if ((event as PopStateEvent).state == null) open(addressBarPage())
    }
    window.addEventListener("popstate", typedByHand)
    try {
        bindToBrowserNavigation { address(it) }
    } finally {
        window.removeEventListener("popstate", typedByHand)
    }
}

/**
 * The page the address bar names: the part after a # (where addresses lived before they became
 * paths, so old links such as /#lab/electronics-p1-05 still open their page), or else the path and
 * its query.
 */
private fun addressBarPage(): String {
    val location = window.location
    val typed =
        if (location.hash.length > 1) location.hash.substringAfter('#')
        else location.pathname.trim('/') + location.search
    return decodeURIComponent(typed).trim('/').takeUnless { it == "index.html" }.orEmpty()
}

/**
 * Goes to [page]. An address the app has no page for (a mistyped or outdated link) leaves the app
 * where it is, and a query the page doesn't take is dropped. Home is already open beneath.
 */
private fun NavController.open(page: String) {
    for (typed in listOf(page, page.substringBefore('?')).distinct()) {
        val route = RENAMED[typed] ?: typed
        if (route.isEmpty() || route == routeName<NavDestinations.Home>()) return
        try {
            navigate(route)
            return
        } catch (_: IllegalArgumentException) {
            // navigate() throws this for a route no destination matches.
        }
    }
}

/**
 * Addresses of pages that were renamed, and the page each now opens, so bookmarks and links shared
 * before still work: Community became the Library's Explore tab.
 */
private val RENAMED = mapOf("community" to "library")

/**
 * A readable address for each page, the path after the site's root, that opens the same page when
 * shared. It follows the route patterns navigation builds from each destination's serial name:
 * `lab/{labId}`, `workshop/{fieldId}`, `profile?mode={mode}`. Home is the root itself.
 */
private fun address(entry: NavBackStackEntry): String {
    val destination = entry.destination
    return when {
        destination.hasRoute<NavDestinations.Home>() -> ""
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
    window.history.replaceState(window.history.state, "", "/$page")
}
