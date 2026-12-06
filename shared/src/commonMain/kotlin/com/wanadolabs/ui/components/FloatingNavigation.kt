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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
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
import wanadolabs.shared.generated.resources.sidebar_home
import wanadolabs.shared.generated.resources.sidebar_profile
import wanadolabs.shared.generated.resources.social_challenges
import wanadolabs.shared.generated.resources.social_community
import wanadolabs.shared.generated.resources.social_nav_studio

private data class Destination(
    val route: NavDestinations,
    val label: StringResource,
    val glyph: Glyph,
)

private val destinations =
    listOf(
        Destination(NavDestinations.Home, Res.string.sidebar_home, Glyph.Home),
        Destination(NavDestinations.Community, Res.string.social_community, Glyph.Community),
        Destination(NavDestinations.Challenges, Res.string.social_challenges, Glyph.Trophy),
        Destination(NavDestinations.Studio, Res.string.social_nav_studio, Glyph.Flask),
        Destination(NavDestinations.Profile(), Res.string.sidebar_profile, Glyph.Profile),
    )

/** Whether [route] is one of the capsule's pages; others keep the whole height for themselves. */
internal fun isPrimaryDestination(route: NavDestinations): Boolean = destinations.any {
    it.route == route
}

/**
 * The phone's navigation: a floating capsule under the main pages (Home, Community, Challenges, Lab
 * Studio, Profile; the sidebar's order, with Home listing the workshops) when accounts are on, its
 * highlight sliding to the open one. It takes its own space below the page, so it never covers a
 * page's last item. Hidden on a phone held sideways, on desktops (the sidebar does this) and on
 * every other page.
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
                    destinations.indexOfFirst { it.route == current }.coerceAtLeast(0).toFloat(),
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
                    val selected = current == destination.route
                    Column(
                        Modifier.weight(1f)
                            .heightIn(min = Dim.iconButton)
                            .clip(CircleShape)
                            .selectable(selected, role = Role.Tab) { goTo(destination.route) }
                            .padding(vertical = Space.sm),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        GlyphIcon(
                            destination.glyph,
                            Dim.icon,
                            if (selected) Ink.brand else Ink.ink2,
                        )
                        Txt(
                            stringResource(destination.label),
                            Type.navLabel,
                            if (selected) Ink.brand else Ink.ink2,
                            align = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** How long the highlight takes to slide to a new page; still when motion is reduced. */
private val SLIDE = 240.milliseconds
