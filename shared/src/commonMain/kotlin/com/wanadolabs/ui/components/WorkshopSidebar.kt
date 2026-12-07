package com.wanadolabs.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.AppConfig
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.navigation.NavDestinations
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.library_title
import wanadolabs.shared.generated.resources.sidebar_collapse
import wanadolabs.shared.generated.resources.sidebar_expand
import wanadolabs.shared.generated.resources.sidebar_home
import wanadolabs.shared.generated.resources.sidebar_profile
import wanadolabs.shared.generated.resources.sidebar_studio
import wanadolabs.shared.generated.resources.social_challenges

/** How wide the desktop sidebar is: names beside the pictures, or a rail of pictures only. */
enum class SidebarWidth {
    FULL,
    RAIL,
}

/**
 * The desktop sidebar: the WanadoLabs name and one entry per main destination, in the app's order
 * (Home, the workshops, Library, Challenges, Lab Studio, Profile), so each is one click away.
 * Activity, Settings and Moderation live in the top bar's bell and account menu, and on Profile. As
 * a [SidebarWidth.RAIL] it keeps the pictures only; [onToggle] switches between the two.
 */
@Composable
internal fun WorkshopSidebar(
    current: NavDestinations?,
    fields: List<WorkshopInfo>,
    width: SidebarWidth,
    onToggle: () -> Unit,
    goTo: (NavDestinations) -> Unit,
) {
    val rail = width == SidebarWidth.RAIL
    val shown by animateDpAsState(if (rail) RAIL_WIDTH else SIDEBAR_WIDTH, Motion.tween(RESIZE))
    // As in YouTube and Gmail, names never reflow while the width moves: they go at once when the
    // sidebar starts to close, and fade in only once it is fully open.
    val names = !rail && shown >= SIDEBAR_WIDTH
    val nameAlpha by animateFloatAsState(if (names) 1f else 0f, Motion.tween(NAMES_FADE))
    val compact = !names
    Column(
        Modifier.width(shown)
            .fillMaxHeight()
            .clipToBounds()
            .background(Ink.paper)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            // A short window still reaches every entry.
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (compact) Space.md else Space.lg, vertical = Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        // As in YouTube: the menu button at the top left switches between names and a rail. Its
        // picture sits in the same column as every entry's, in both widths.
        val toggle =
            stringResource(if (rail) Res.string.sidebar_expand else Res.string.sidebar_collapse)
        // One button in one place in both widths, so it keeps keyboard focus when it is pressed.
        Row(
            Modifier.padding(bottom = Space.xxl),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SidebarMenuButton(toggle, onToggle)
            if (!compact) BrandLockup(Modifier.graphicsLayer { alpha = nameAlpha })
        }
        @Composable
        fun Item(
            label: String,
            selected: Boolean,
            destination: NavDestinations,
            icon: @Composable () -> Unit,
        ) = SidebarItem(label, selected, compact, { goTo(destination) }, icon, nameAlpha)
        Item(
            stringResource(Res.string.sidebar_home),
            current is NavDestinations.Home,
            NavDestinations.Home,
        ) {
            SidebarGlyph(Glyph.Home, Ink.brandLight)
        }
        fields.forEach { field ->
            val look = WorkshopLook.forField(field.id)
            Item(
                look.title(field.title),
                (current as? NavDestinations.Workshop)?.fieldId == field.id,
                NavDestinations.Workshop(field.id),
            ) {
                SidebarTile(look.tint) {
                    look.illustration?.let { WorkshopArt(it, Modifier.size(SIDEBAR_ART)) }
                }
            }
        }
        if (AppConfig.accountsEnabled) {
            Item(
                stringResource(Res.string.library_title),
                current.isLibrary(),
                NavDestinations.Library,
            ) {
                SidebarGlyph(Glyph.Community, Ink.mintLight)
            }
            Item(
                stringResource(Res.string.social_challenges),
                current.isChallenges(),
                NavDestinations.Challenges,
            ) {
                SidebarGlyph(Glyph.Trophy, Ink.canvasWarm)
            }
        }
        Item(
            stringResource(Res.string.sidebar_studio),
            current is NavDestinations.Studio || current is NavDestinations.StudioEdit,
            NavDestinations.Studio,
        ) {
            SidebarGlyph(Glyph.Pencil, Ink.brandLight)
        }
        Item(
            stringResource(Res.string.sidebar_profile),
            current.isProfile(),
            NavDestinations.Profile(),
        ) {
            SidebarGlyph(Glyph.Profile, Ink.canvasWarm)
        }
    }
}

/**
 * True for a page the sidebar itself opens: it needs no back button on a desktop. Pages under it
 * (Settings, a challenge, a league, ranks) keep theirs.
 */
internal fun isSidebarPage(route: NavDestinations): Boolean =
    route is NavDestinations.Home ||
        route is NavDestinations.Workshop ||
        route is NavDestinations.Library ||
        route is NavDestinations.LibraryMine ||
        route is NavDestinations.LibrarySaved ||
        route is NavDestinations.Challenges ||
        route is NavDestinations.Studio ||
        route is NavDestinations.Profile

/** The Library's tabs and a shared lab opened in it are one destination. */
private fun NavDestinations?.isLibrary() =
    this is NavDestinations.Library ||
        this is NavDestinations.LibraryMine ||
        this is NavDestinations.LibrarySaved ||
        this is NavDestinations.CommunityLab

/** Challenges and Leagues are one destination: leagues live inside Challenges. */
private fun NavDestinations?.isChallenges() =
    this is NavDestinations.Challenges ||
        this is NavDestinations.Challenge ||
        this is NavDestinations.Leagues ||
        this is NavDestinations.League

/**
 * The pages reached from Profile keep Profile lit: Settings, ranks and Moderation. Activity, opened
 * from the bell on Home as well, lights nothing.
 */
private fun NavDestinations?.isProfile() =
    this is NavDestinations.Profile ||
        this is NavDestinations.Settings ||
        this is NavDestinations.Licences ||
        this is NavDestinations.Ranks ||
        this is NavDestinations.Moderation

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

/**
 * The menu button that switches the sidebar between names and a rail: three lines and no words, at
 * least [Dim.iconButton] square, padded like a [SidebarItem] so its picture lines up with theirs.
 */
@Composable
private fun SidebarMenuButton(description: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    // A click leaves the button focused; only focus reached from the keyboard shows the ring.
    var clicked by remember { mutableStateOf(false) }
    LaunchedEffect(interaction) {
        interaction.interactions.collect {
            when (it) {
                is PressInteraction.Press -> clicked = true
                is FocusInteraction.Unfocus -> clicked = false
            }
        }
    }
    val shape = RoundedCornerShape(Dim.radiusMd)
    Box(
        Modifier.sizeIn(minWidth = Dim.iconButton, minHeight = Dim.iconButton)
            .clip(shape)
            .focusRing(focused && !clicked, shape)
            .clickable(interaction, null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = Space.md, vertical = Space.sm),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(SIDEBAR_TILE), contentAlignment = Alignment.Center) {
            GlyphIcon(Glyph.Menu, SIDEBAR_GLYPH, if (hovered) Ink.ink else Ink.ink2)
        }
    }
}

/** The ring a keyboard-focused control shows, as [WorkshopIndication] draws it elsewhere. */
private fun Modifier.focusRing(focused: Boolean, shape: Shape): Modifier =
    if (focused) border(Border.focus, Ink.brand, shape) else this

/** One entry: its picture, and its [label] beside it unless the sidebar is a [rail]. */
@Composable
private fun SidebarItem(
    label: String,
    selected: Boolean,
    rail: Boolean,
    onClick: () -> Unit,
    icon: @Composable () -> Unit,
    nameAlpha: Float = 1f,
) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = Dim.row)
            .clip(shape)
            .background(
                when {
                    selected -> Ink.selectedFill
                    hovered || focused -> Ink.canvasWarm
                    else -> Ink.paper
                }
            )
            .then(
                when {
                    focused -> Modifier.focusRing(true, shape)
                    selected -> Modifier.border(Border.outline, Ink.selectedLine, shape)
                    else -> Modifier
                }
            )
            .clickable(interaction, null, role = Role.Tab, onClick = onClick)
            .semantics {
                this.selected = selected
                // A rail shows no words, so each entry still says where it goes.
                if (rail) contentDescription = label
            }
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(Modifier.size(SIDEBAR_TILE), contentAlignment = Alignment.Center) { icon() }
        if (!rail) {
            Txt(
                label,
                Type.bodyStrong,
                if (selected) Ink.brand else Ink.ink2,
                Modifier.graphicsLayer { alpha = nameAlpha },
                maxLines = 1,
            )
        }
    }
}

/**
 * Width of the desktop sidebar with names, and as a rail of pictures: a rail is one entry wide (its
 * picture with [Space.md] either side) plus the column's [Space.md] margins, so the selected
 * entry's fill sits evenly around its picture.
 */
private val SIDEBAR_WIDTH = 264.dp
private val RAIL_WIDTH = 84.dp
private val SIDEBAR_TILE = 36.dp
private val SIDEBAR_ART = 32.dp
private val SIDEBAR_GLYPH = 19.dp
private val RESIZE = 200.milliseconds
private val NAMES_FADE = 120.milliseconds
