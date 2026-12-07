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
    // A page this app wrote keeps navigation's back stack in its history entry, so a reload of it
    // is not a share link, even when it is a lab's own address (/lab/electronics-p1-01).
    val saved = savedBackStack()
    val shared = ShareLink.parse(location.href).takeIf { location.hash.isEmpty() }
    // The library writes each address after the path it finds here, so it starts from the root.
    // With no state it replaces this entry instead of adding one, so a reload opens its page once;
    // the stack it saved is rebuilt below and written back by the library.
    window.history.replaceState(null, "", "/")
    // A shared link (/c/…, /l/…, /lab/…) opens through the same path as on the phones.
    if (shared != null && !(saved != null && shared is ShareLink.OfficialLab))
        IncomingLinks.receive(shared.url)
    else {
        // A reload keeps the pages beneath: back from a lab opened from a workshop goes to it.
        saved?.let { restore(WebAddress.beneath(it)) }
        open(page)
    }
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

/** The page the address bar names ([WebAddress.page]), decoded. */
private fun addressBarPage(): String {
    val location = window.location
    return decodeURIComponent(WebAddress.page(location.hash, location.pathname, location.search))
}

/** The back stack navigation saved in this history entry (one route per line), or null. */
private fun savedBackStack(): String? =
    js("typeof window.history.state === 'string' ? window.history.state : null")

/**
 * Goes to [page]. Home goes back to Home. An address the app has no page for (a mistyped or
 * outdated link) leaves the app where it is, and a query the page doesn't take is dropped.
 */
private fun NavController.open(page: String) {
    if (WebAddress.isHome(page)) {
        if (currentDestination?.hasRoute<NavDestinations.Home>() == false)
            popBackStack<NavDestinations.Home>(inclusive = false)
        return
    }
    WebAddress.routes(page).firstOrNull { tryToOpen(it) }
}

/**
 * Opens saved [routes] one above the other, stopping at the first the app no longer has. Navigation
 * writes history with its arguments encoded twice, so a route is decoded once first, as the browser
 * binding does; otherwise a lab id like `electronics/p1/01` would come back as
 * `electronics%2Fp1%2F01`.
 */
private fun NavController.restore(routes: List<String>) {
    for (route in routes) if (!tryToOpen(decodeURIComponent(route)) && !tryToOpen(route)) return
}

/** Opens [route], or returns false when no destination matches it. */
private fun NavController.tryToOpen(route: String): Boolean =
    try {
        navigate(route)
        true
    } catch (_: IllegalArgumentException) {
        // navigate() throws this for a route no destination matches.
        false
    }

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
