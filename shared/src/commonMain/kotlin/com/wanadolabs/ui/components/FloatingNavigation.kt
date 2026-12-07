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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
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
 * and pads its scrolling end by [LocalBottomBarSpace] so it never covers the last item. A phone
 * held sideways keeps the bar along the bottom, as apps do, but shorter (each picture beside its
 * name, as Material's medium-width bar has it) and only as wide as it needs, clear of the camera
 * cutout. It is hidden while the keyboard is open, on desktops (the sidebar does this) and on every
 * other page.
 */
@Composable
internal fun FloatingNavigation(current: NavDestinations, goTo: (NavDestinations) -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                )
            )
            .padding(horizontal = Space.md, vertical = Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        val sideways = LocalSideways.current
        Box(
            Modifier.then(if (sideways) Modifier.widthIn(max = SIDEWAYS_WIDTH) else Modifier)
                .fillMaxWidth()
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
                        inline = sideways,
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
    inline: Boolean,
) {
    val color = if (selected) Ink.brand else Ink.ink2
    val labelStyle = Type.navLabel.withTextScaleAtMost(LocalDensity.current.fontScale)
    val item =
        modifier
            .heightIn(min = Dim.iconButton)
            .clip(CircleShape)
            .selectable(selected, role = Role.Tab) { goTo(destination.route) }
            .padding(vertical = Space.sm)
    val label =
        @Composable {
            Txt(
                stringResource(destination.label),
                labelStyle,
                color,
                align = TextAlign.Center,
                // One line even at the largest text size, so the capsule keeps its size.
                maxLines = 1,
            )
        }
    if (inline)
        Row(
            item,
            horizontalArrangement = Arrangement.spacedBy(Space.xs, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphIcon(destination.glyph, Dim.icon, color)
            label()
        }
    else
        Column(
            item,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            GlyphIcon(destination.glyph, Dim.icon, color)
            label()
        }
}

/**
 * The label grows with the system's text size only up to [LABEL_MAX_TEXT_SCALE], as Material's
 * navigation bars do, so the longest name still fits its quarter of a phone held upright at the
 * largest text size.
 */
private fun TextStyle.withTextScaleAtMost(fontScale: Float): TextStyle {
    if (fontScale <= LABEL_MAX_TEXT_SCALE) return this
    val shrink = LABEL_MAX_TEXT_SCALE / fontScale
    return copy(fontSize = fontSize * shrink, lineHeight = lineHeight * shrink)
}

/** The largest system text size the capsule's labels follow. */
private const val LABEL_MAX_TEXT_SCALE = 1.3f

/** The sideways bar's widest: room for each page's picture and name side by side. */
private val SIDEWAYS_WIDTH = 560.dp

/** How long the highlight takes to slide to a new page; still when motion is reduced. */
private val SLIDE = 240.milliseconds
