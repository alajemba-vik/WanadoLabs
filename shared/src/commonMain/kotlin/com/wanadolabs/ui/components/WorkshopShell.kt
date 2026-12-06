package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.AppConfig
import com.wanadolabs.data.community.ModeratorRole
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.navigation.NavDestinations
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.library_title
import wanadolabs.shared.generated.resources.moderation_title
import wanadolabs.shared.generated.resources.settings_title
import wanadolabs.shared.generated.resources.sidebar_home
import wanadolabs.shared.generated.resources.sidebar_profile
import wanadolabs.shared.generated.resources.sidebar_studio
import wanadolabs.shared.generated.resources.social_activity
import wanadolabs.shared.generated.resources.social_challenges

/** Width of the desktop sidebar. */
private val SIDEBAR_WIDTH = 248.dp

/**
 * The desktop sidebar: the WanadoLabs name and one entry per destination, so every part of the app
 * is one click away. Shown beside every screen except a lab when [LocalExpanded] is true.
 */
@Composable
private fun WorkshopSidebar(
    current: NavDestinations?,
    fields: List<WorkshopInfo>,
    moderator: Boolean,
    goTo: (NavDestinations) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .width(SIDEBAR_WIDTH)
            .fillMaxHeight()
            .background(Ink.paper)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = Space.lg, vertical = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        BrandLockup(Modifier.padding(start = Space.xs, bottom = Space.xxl))
        SidebarItem(
            stringResource(Res.string.sidebar_home),
            current is NavDestinations.Home,
            { goTo(NavDestinations.Home) },
        ) {
            SidebarGlyph(Glyph.Home, Ink.brandLight)
        }
        fields.forEach { field ->
            val look = WorkshopLook.forField(field.id)
            SidebarItem(
                look.title(field.title),
                (current as? NavDestinations.Workshop)?.fieldId == field.id,
                { goTo(NavDestinations.Workshop(field.id)) },
            ) {
                SidebarTile(look.tint) {
                    look.illustration?.let { WorkshopArt(it, Modifier.size(SIDEBAR_ART)) }
                }
            }
        }
        if (AppConfig.accountsEnabled) {
            SidebarItem(
                stringResource(Res.string.social_activity),
                current is NavDestinations.Activity,
                { goTo(NavDestinations.Activity) },
            ) {
                SidebarGlyph(Glyph.Bell, Ink.surfaceMuted)
            }
            SidebarItem(
                stringResource(Res.string.library_title),
                current is NavDestinations.Library ||
                    current is NavDestinations.LibraryMine ||
                    current is NavDestinations.LibrarySaved ||
                    current is NavDestinations.CommunityLab,
                { goTo(NavDestinations.Library) },
            ) {
                SidebarGlyph(Glyph.Community, Ink.mintLight)
            }
            SidebarItem(
                stringResource(Res.string.social_challenges),
                current is NavDestinations.Challenges ||
                    current is NavDestinations.Challenge ||
                    current is NavDestinations.Leagues ||
                    current is NavDestinations.League,
                { goTo(NavDestinations.Challenges) },
            ) {
                SidebarGlyph(Glyph.Trophy, Ink.canvasWarm)
            }
        }
        SidebarItem(
            stringResource(Res.string.sidebar_studio),
            current is NavDestinations.Studio,
            { goTo(NavDestinations.Studio) },
        ) {
            SidebarGlyph(Glyph.Pencil, Ink.brandLight)
        }
        SidebarItem(
            stringResource(Res.string.sidebar_profile),
            current is NavDestinations.Profile,
            { goTo(NavDestinations.Profile()) },
        ) {
            SidebarGlyph(Glyph.Profile, Ink.canvasWarm)
        }
        SidebarItem(
            stringResource(Res.string.settings_title),
            current is NavDestinations.Settings,
            { goTo(NavDestinations.Settings) },
        ) {
            SidebarGlyph(Glyph.Settings, Ink.surfaceMuted)
        }
        if (moderator)
            SidebarItem(
                stringResource(Res.string.moderation_title),
                current is NavDestinations.Moderation,
                { goTo(NavDestinations.Moderation) },
            ) {
                SidebarGlyph(Glyph.Check, Ink.mintLight)
            }
    }
}

/** Matches the small illustrated field tiles so navigation reads as one deliberate family. */
@Composable
private fun SidebarGlyph(glyph: Glyph, tint: Color) {
    SidebarTile(tint) { GlyphIcon(glyph, SIDEBAR_GLYPH, Ink.brand) }
}

/** The tinted square that holds each entry's picture. */
@Composable
private fun SidebarTile(tint: Color, content: @Composable () -> Unit) {
    Box(
        Modifier.size(SIDEBAR_TILE).clip(RoundedCornerShape(Dim.radiusSm)).background(tint),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

private val SIDEBAR_TILE = 36.dp
private val SIDEBAR_ART = 32.dp
private val SIDEBAR_GLYPH = 19.dp

@Composable
private fun SidebarItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = Dim.row)
            .clip(shape)
            .background(
                when {
                    selected -> Ink.selectedFill
                    hovered -> Ink.canvasWarm
                    else -> Ink.paper
                }
            )
            .then(
                if (selected) Modifier.border(Border.outline, Ink.selectedLine, shape) else Modifier
            )
            .clickable(interaction, null, role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.size(SIDEBAR_TILE), contentAlignment = Alignment.Center) { icon() }
        Txt(label, Type.bodyStrong, if (selected) Ink.brand else Ink.ink2)
    }
}

/** A hairline between the sidebar and the page. */
@Composable
private fun SidebarDivider() {
    Box(Modifier.width(Border.hairline).fillMaxHeight().background(Ink.line))
}

/** A page with the desktop sidebar beside it. On smaller screens the page has the whole width. */
@Composable
fun WithSidebar(
    current: NavDestinations,
    fields: List<WorkshopInfo>,
    goTo: (NavDestinations) -> Unit,
    content: @Composable () -> Unit,
) {
    if (!LocalExpanded.current) {
        if (!AppConfig.accountsEnabled || LocalSideways.current || !isPrimaryDestination(current))
            return content()
        Column(Modifier.fillMaxSize().background(Ink.paper)) {
            Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            FloatingNavigation(current, goTo)
        }
        return
    }
    Row(Modifier.fillMaxSize()) {
        val role: ModeratorRole = koinInject()
        val moderator by role.moderator.collectAsStateWithLifecycle()
        WorkshopSidebar(current, fields, moderator, goTo)
        SidebarDivider()
        Box(Modifier.weight(1f).fillMaxSize()) { content() }
    }
}
