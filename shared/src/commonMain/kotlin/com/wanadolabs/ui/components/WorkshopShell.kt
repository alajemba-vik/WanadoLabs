package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.wanadolabs.AppConfig
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.navigation.NavDestinations
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import org.koin.compose.koinInject

/**
 * The actions every main page shows at the top right: the Activity bell and, on a desktop, the
 * account menu. Provided by [WithSidebar]; on phones and tablets [WorkshopHeader] puts them after a
 * page's own actions, and on a desktop they sit in the bar above the page.
 */
val LocalShellActions = compositionLocalOf<(@Composable RowScope.() -> Unit)?> { null }

/**
 * The height the phone's floating capsule takes at the bottom of the screen (with the system bar
 * under it), or zero when there is none. A page draws behind it and pads its scrolling content's
 * end by this much.
 */
val LocalBottomBarSpace = compositionLocalOf { 0.dp }

/**
 * True on a page the phone's capsule leads to (Home, Library, Challenges, Profile): it is a top
 * level, so its header has no back button, as in other apps' tab bars.
 */
val LocalTopLevel = compositionLocalOf { false }

/**
 * A page in the app's frame. On a desktop: the sidebar on the left (collapsible to a rail of
 * pictures, and a rail by itself below [FULL_SIDEBAR_FROM] until the learner chooses), and a top
 * bar with [actions] over the page. On a phone the page has the whole screen; Home and Profile
 * carry [actions] in their headers, and the main pages run behind [WithBottomBar]'s capsule.
 */
@Composable
fun WithSidebar(
    current: NavDestinations,
    fields: List<WorkshopInfo>,
    goTo: (NavDestinations) -> Unit,
    actions: @Composable RowScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    if (!LocalExpanded.current) {
        val primary = isPrimaryDestination(current)
        // On phones the bell sits on Home and Profile only, as most apps keep notifications to
        // the home screen and the account; the desktop's bar shows it on every page.
        val bell = current == NavDestinations.Home || current is NavDestinations.Profile
        CompositionLocalProvider(
            LocalShellActions provides actions.takeIf { bell },
            LocalTopLevel provides (primary && AppConfig.accountsEnabled),
        ) {
            // The capsule itself is drawn once, above every page, by [WithBottomBar].
            content()
        }
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val prefs: PreferencesManager = koinInject()
        // Null until the learner chooses: then the window's width decides.
        var chosen by remember { mutableStateOf(prefs.getFlag(SIDEBAR_RAIL_KEY)) }
        val rail = chosen ?: (maxWidth < FULL_SIDEBAR_FROM)
        Row(Modifier.fillMaxSize()) {
            WorkshopSidebar(
                current,
                fields,
                if (rail) SidebarWidth.RAIL else SidebarWidth.FULL,
                onToggle = {
                    chosen = !rail
                    prefs.putFlag(SIDEBAR_RAIL_KEY, !rail)
                },
                goTo = goTo,
            )
            Box(Modifier.width(Border.hairline).fillMaxHeight().background(Ink.line))
            Column(Modifier.weight(1f).fillMaxSize().background(Ink.paper)) {
                TopBar(actions)
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            }
        }
    }
}

/** The desktop's bar above every page: the bell and the account menu at the top right. */
@Composable
private fun TopBar(actions: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
            .padding(start = Space.xxxl, end = Space.xxxl, top = Space.md),
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
        content = actions,
    )
}

/** From this window width the sidebar shows its names, unless the learner chose otherwise. */
private val FULL_SIDEBAR_FROM = 1200.dp

/** The learner's choice of a collapsed (true) or full (false) sidebar, kept between visits. */
private const val SIDEBAR_RAIL_KEY = "shell.sidebar.rail"

/**
 * The phone's floating capsule, drawn once above every page rather than inside each, so moving
 * between its pages leaves it still and only the page beneath changes, as music and social apps do.
 * It shows on the capsule's pages ([current], null on any other) when accounts are on, and steps
 * aside sideways and while the keyboard is open. Pages run behind it and end their scrolling
 * content [LocalBottomBarSpace] higher.
 */
@Composable
fun WithBottomBar(
    current: NavDestinations?,
    goTo: (NavDestinations) -> Unit,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(0.dp) }
    val typing = WindowInsets.ime.getBottom(density) > 0
    val tabs =
        current != null &&
            AppConfig.accountsEnabled &&
            !LocalExpanded.current &&
            isPrimaryDestination(current)
    if (tabs && current != null && LocalSideways.current) {
        // Sideways the capsule stands on end down the left edge, beside the page.
        Row(Modifier.fillMaxSize().background(Ink.paper)) {
            FloatingNavigationRail(current, goTo)
            Box(Modifier.weight(1f).fillMaxHeight()) { content() }
        }
        return
    }
    val show = tabs && !typing
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalBottomBarSpace provides if (show) barHeight else 0.dp) {
            content()
        }
        if (show && current != null)
            Box(
                Modifier.align(Alignment.BottomCenter).onSizeChanged {
                    barHeight = with(density) { it.height.toDp() }
                }
            ) {
                FloatingNavigation(current, goTo)
            }
    }
}
