package com.wanadolabs.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.navigation.NavDestinations
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.library_title
import wanadolabs.shared.generated.resources.sidebar_home
import wanadolabs.shared.generated.resources.sidebar_profile
import wanadolabs.shared.generated.resources.social_challenges

private data class Destination(
    val route: NavDestinations,
    val label: StringResource,
    val glyph: Glyph,
)

private val destinations =
    listOf(
        Destination(NavDestinations.Home, Res.string.sidebar_home, Glyph.Home),
        Destination(NavDestinations.Library, Res.string.library_title, Glyph.Community),
        Destination(NavDestinations.Challenges, Res.string.social_challenges, Glyph.Trophy),
        Destination(NavDestinations.Profile(), Res.string.sidebar_profile, Glyph.Profile),
    )

/** Whether [route] is one of the capsule's pages; others keep the whole height for themselves. */
internal fun isPrimaryDestination(route: NavDestinations): Boolean = destinations.any {
    it.route == tabOf(route)
}

/** Where [route] sits in the capsule, left to right, or -1 when it isn't one of its pages. */
internal fun tabIndex(route: NavDestinations): Int = destinations.indexOfFirst {
    it.route == tabOf(route)
}

/** The capsule's page for [route]: Library's Mine and Saved tabs belong to Library. */
private fun tabOf(route: NavDestinations): NavDestinations =
    when (route) {
        NavDestinations.LibraryMine,
        NavDestinations.LibrarySaved -> NavDestinations.Library
        else -> route
    }

/**
 * The phone's navigation: a floating capsule over the main pages (Home, Library, Challenges,
 * Profile; the sidebar's order, with Home listing the workshops; Lab Studio opens from Library's
 * Mine tab) when accounts are on, its highlight sliding to the open one. The page runs behind it,
 * and pads its scrolling end by [LocalBottomBarSpace] so it never covers the last item. On a phone
 * held sideways it stands on end ([FloatingNavigationRail]); it is hidden while the keyboard is
 * open, on desktops (the sidebar does this) and on every other page.
 */
@Composable
internal fun FloatingNavigation(current: NavDestinations, goTo: (NavDestinations) -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .padding(horizontal = Space.md, vertical = Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxWidth()
                .raisedShadow(CircleShape)
                .clip(CircleShape)
                .background(Ink.surface)
                .border(Border.hairline, Ink.cardLine, CircleShape)
                .padding(Space.xs),
        ) {
            val position by
                animateFloatAsState(
                    tabIndex(current).coerceAtLeast(0).toFloat(),
                    Motion.tween(SLIDE),
                )
            Canvas(Modifier.matchParentSize()) {
                val slot = size.width / destinations.size
                drawRoundRect(
                    Ink.brandLight,
                    topLeft = Offset(slot * position, 0f),
                    size = Size(slot, size.height),
                    cornerRadius = CornerRadius(size.height / 2),
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                destinations.forEach { destination ->
                    TabItem(
                        destination,
                        tabOf(current) == destination.route,
                        goTo,
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/**
 * The capsule stood on end for a phone held sideways, where height is short: the same pages down
 * the left edge, as a navigation rail, beside the page rather than over it.
 */
@Composable
internal fun FloatingNavigationRail(current: NavDestinations, goTo: (NavDestinations) -> Unit) {
    Box(
        Modifier.fillMaxHeight()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)
            )
            .padding(horizontal = Space.sm, vertical = Space.md),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.width(RAIL_WIDTH)
                .raisedShadow(CircleShape)
                .clip(RoundedCornerShape(Dim.radiusLg))
                .background(Ink.surface)
                .border(Border.hairline, Ink.cardLine, RoundedCornerShape(Dim.radiusLg))
                .padding(Space.xs),
        ) {
            val position by
                animateFloatAsState(
                    tabIndex(current).coerceAtLeast(0).toFloat(),
                    Motion.tween(SLIDE),
                )
            Canvas(Modifier.matchParentSize()) {
                val slot = size.height / destinations.size
                drawRoundRect(
                    Ink.brandLight,
                    topLeft = Offset(0f, slot * position),
                    size = Size(size.width, slot),
                    cornerRadius = CornerRadius(size.width / 2),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                destinations.forEach { destination ->
                    TabItem(
                        destination,
                        tabOf(current) == destination.route,
                        goTo,
                        Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

/** One of the capsule's pages: its picture and name, in brand colour while it is open. */
@Composable
private fun TabItem(
    destination: Destination,
    selected: Boolean,
    goTo: (NavDestinations) -> Unit,
    modifier: Modifier,
) {
    val color = if (selected) Ink.brand else Ink.ink2
    Column(
        modifier
            .heightIn(min = Dim.iconButton)
            .clip(CircleShape)
            .selectable(selected, role = Role.Tab) { goTo(destination.route) }
            .padding(vertical = Space.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GlyphIcon(destination.glyph, Dim.icon, color)
        Txt(
            stringResource(destination.label),
            Type.navLabel,
            color,
            align = TextAlign.Center,
            // One line even at the largest text size, so the capsule keeps its size.
            maxLines = 1,
        )
    }
}

/** The rail's width: room for the longest page name under its picture. */
private val RAIL_WIDTH = 88.dp

/** How long the highlight takes to slide to a new page; still when motion is reduced. */
private val SLIDE = 240.milliseconds
