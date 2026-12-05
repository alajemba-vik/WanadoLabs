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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.navigation.NavDestinations
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

/** Width of the desktop sidebar. */
val SIDEBAR_WIDTH = 248.dp

/**
 * The desktop sidebar: the WanadoLabs name and one entry per destination, so every part of the app
 * is one click away. Shown beside every screen except a lab when [LocalExpanded] is true.
 */
@Composable
fun WorkshopSidebar(
    current: NavDestinations?,
    fields: List<FieldInfo>,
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
        SidebarItem("Home", current is NavDestinations.Home, { goTo(NavDestinations.Home) }) {
            SidebarGlyph(Glyph.Home, Ink.brandLight)
        }
        fields.forEach { field ->
            val look = BenchLook.forField(field.id)
            SidebarItem(
                look.nameForDisplay,
                (current as? NavDestinations.Workshop)?.fieldId == field.id,
                { goTo(NavDestinations.Workshop(field.id)) },
            ) {
                Box(
                    Modifier.size(36.dp)
                        .clip(RoundedCornerShape(Dim.radiusSm))
                        .background(look.tint),
                    contentAlignment = Alignment.Center,
                ) {
                    WorkshopArt(look.objectArt, Modifier.size(32.dp))
                }
            }
        }
        SidebarItem(
            "Lab Studio",
            current is NavDestinations.Studio,
            { goTo(NavDestinations.Studio) },
        ) {
            SidebarGlyph(Glyph.Pencil, Ink.brandLight)
        }
        SidebarItem(
            "Profile",
            current is NavDestinations.Profile,
            { goTo(NavDestinations.Profile()) },
        ) {
            SidebarGlyph(Glyph.Profile, Ink.canvasWarm)
        }
        SidebarItem(
            "Settings",
            current is NavDestinations.Settings,
            { goTo(NavDestinations.Settings) },
        ) {
            SidebarGlyph(Glyph.Settings, Ink.surfaceMuted)
        }
    }
}

/** Matches the small illustrated field tiles so navigation reads as one deliberate family. */
@Composable
private fun SidebarGlyph(glyph: Glyph, tint: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(Dim.radiusSm)).background(tint),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, 19.dp, Ink.forest)
    }
}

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
                    selected -> Ink.brandLight.copy(alpha = .6f)
                    hovered -> Ink.canvasWarm
                    else -> Ink.paper
                }
            )
            .then(
                if (selected) Modifier.border(Border.outline, Ink.forest.copy(alpha = .35f), shape)
                else Modifier
            )
            .clickable(interaction, null, role = Role.Tab, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) { icon() }
        Txt(label, Type.bodyStrong, if (selected) Ink.forest else Ink.ink2)
    }
}

/** A hairline between the sidebar and the page. */
@Composable
fun SidebarDivider() {
    Box(Modifier.width(Border.hairline).fillMaxHeight().background(Ink.line))
}

/** A page with the desktop sidebar beside it. On smaller screens the page has the whole width. */
@Composable
fun WithSidebar(
    current: NavDestinations,
    fields: List<FieldInfo>,
    goTo: (NavDestinations) -> Unit,
    content: @Composable () -> Unit,
) {
    if (!LocalExpanded.current) return content()
    androidx.compose.foundation.layout.Row(Modifier.fillMaxSize()) {
        WorkshopSidebar(current, fields, goTo)
        SidebarDivider()
        androidx.compose.foundation.layout.Box(Modifier.weight(1f).fillMaxSize()) { content() }
    }
}
