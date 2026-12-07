package com.wanadolabs.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.mascot.LocalPuffMomentPage
import com.wanadolabs.ui.mascot.rememberPuffMomentPage
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.action_back

/**
 * True on a phone held upright (narrower than 600dp). On compact screens buttons fill the width of
 * the card or panel they sit in; see [PushButton]. Provided once at the root of the app.
 */
val LocalCompact = compositionLocalOf { false }

/** Width below which the app treats the screen as a phone held upright. */
val COMPACT_WIDTH = 600.dp

/**
 * True on a desktop browser, tablet in landscape or any screen at least [EXPANDED_WIDTH] wide.
 * There the app shows its sidebar ([WorkshopSidebar]) and pages may add a right-hand rail. Provided
 * once in App.
 */
val LocalExpanded = compositionLocalOf { false }

/**
 * True on a phone held sideways: narrower than the desktop layout but at least [COMPACT_WIDTH]
 * wide, and short. One stretched column wastes the width and makes every card a long scroll there,
 * so pages that have a rail put it beside the main column, as on a desktop. Provided once in App.
 */
val LocalSideways = compositionLocalOf { false }

/** Height below which a landscape window counts as a phone held sideways (see [LocalSideways]). */
val SIDEWAYS_MAX_HEIGHT = 520.dp

/** Width from which the app uses its desktop layout: sidebar, centre column and right rail. */
val EXPANDED_WIDTH = 1024.dp

/**
 * How wide a side sheet (Lab Studio's My labs) is in a window [window] wide: about a third on a
 * wide screen, half at medium widths (a phone held sideways, a small window), and nearly all of a
 * phone held upright, leaving a strip beside it to tap to close.
 */
fun sidePanelWidth(window: Dp): Dp =
    when {
        window >= EXPANDED_WIDTH -> (window / 3).coerceIn(SIDE_PANEL_MIN, 480.dp)
        window >= COMPACT_WIDTH -> (window / 2).coerceAtMost(416.dp)
        else -> window * PHONE_PANEL_SHARE
    }

/** The narrowest a side sheet gets on a wide screen, so its rows keep their room. */
private val SIDE_PANEL_MIN = 360.dp
private const val PHONE_PANEL_SHARE = 0.92f

/** Width of a page's main column on a wide screen. */
val DEFAULT_PAGE_WIDTH = 1040.dp

/** A single column of forms or settings: narrower than [DEFAULT_PAGE_WIDTH], easy to scan. */
val FORM_PAGE_WIDTH = 680.dp

/** Width of the right-hand rail on wide pages. */
private val ASIDE_WIDTH = 340.dp

/** Space from which a page's rail sits beside its main column instead of below it. */
private val RAIL_BESIDE_WIDTH = 880.dp

/** The rail is a little narrower on a phone held sideways, where the main column needs the room. */
private val SIDEWAYS_ASIDE_WIDTH = 300.dp
private val SIDEWAYS_RAIL_MIN = 740.dp

/**
 * Every full screen outside a lab is a WorkshopPage: paper background edge to edge, content clear
 * of the notch and system bars, [Space.screen] side margins and [Space.section] between sections.
 *
 * [header] (usually a [WorkshopHeader]) spans the full width above everything else. [aside] is the
 * page's right-hand rail (progress, next lab, account). When there is room it sits beside the main
 * column, as on a desktop; on narrower screens it follows the main content in one column.
 *
 * With [puffMoments], places on the page that take part (Home's hero, a workshop's progress) now
 * and then have a Puff-Puff moment while the page is left alone (see rememberPuffMoment).
 */
@Composable
fun WorkshopPage(
    maxWidth: Dp = DEFAULT_PAGE_WIDTH,
    header: (@Composable () -> Unit)? = null,
    aside: (@Composable ColumnScope.() -> Unit)? = null,
    asideFirstWhenStacked: Boolean = false,
    puffMoments: Boolean = false,
    centerContent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val moments = if (puffMoments) rememberPuffMomentPage(scroll) else null
    CompositionLocalProvider(LocalPuffMomentPage provides moments) {
        PageLayout(
            cap = maxWidth,
            scroll = scroll,
            header = header,
            aside = aside,
            asideFirstWhenStacked = asideFirstWhenStacked,
            modifier = moments?.inputWatcher ?: Modifier,
            centerContent = centerContent,
            content = content,
        )
    }
}

/** [WorkshopPage]'s layout, its main column no wider than [cap]. */
@Composable
private fun PageLayout(
    cap: Dp,
    scroll: ScrollState,
    header: (@Composable () -> Unit)?,
    aside: (@Composable ColumnScope.() -> Unit)?,
    asideFirstWhenStacked: Boolean,
    modifier: Modifier,
    centerContent: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val bar = LocalBottomBarSpace.current
    // Under the floating capsule the page runs to the bottom edge; the capsule keeps the system
    // bar's inset itself, and the scrolling column ends above it.
    val insets =
        if (bar > 0.dp)
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        else WindowInsets.safeDrawing
    Box(modifier.fillMaxSize().background(Ink.paper)) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(insets)) {
            val wide = LocalExpanded.current
            val sideways = LocalSideways.current
            val scale = maxOf(1f, LocalDensity.current.fontScale / 1.3f)
            val railThreshold = if (sideways) SIDEWAYS_RAIL_MIN else RAIL_BESIDE_WIDTH
            val side = aside != null && this.maxWidth >= (railThreshold + Space.screen * 2) * scale
            val asideWidth = if (sideways) SIDEWAYS_ASIDE_WIDTH else ASIDE_WIDTH
            // On a wide screen the page breathes: bigger margins, and the content column caps at a
            // readable width.
            val margin = if (wide) Space.xxxl else Space.screen
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(
                        horizontal = margin,
                        vertical =
                            when {
                                wide -> Space.xxl
                                sideways -> Space.sm
                                else -> Space.screenTop
                            },
                    )
                    .padding(bottom = bar),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Every desktop page sits on the same grid: one page width, content starting at the
                // same left edge. A page with a narrower cap (a settings form) keeps that edge
                // instead of floating in the middle of the window.
                val pageWidth =
                    when {
                        centerContent && !side -> cap
                        side ->
                            (cap + asideWidth + Space.xxxl).coerceAtMost(
                                DEFAULT_PAGE_WIDTH + ASIDE_WIDTH
                            )
                        wide -> DEFAULT_PAGE_WIDTH + ASIDE_WIDTH
                        else -> cap
                    }
                val mainCap = cap
                // The header spans the page above both columns, so a title never ends up below the
                // rail.
                if (header != null)
                    Box(
                        Modifier.widthIn(max = pageWidth)
                            .fillMaxWidth()
                            .padding(bottom = if (sideways) Space.md else Space.section)
                    ) {
                        header()
                    }
                if (side) {
                    Row(
                        Modifier.widthIn(max = pageWidth).fillMaxWidth().padding(bottom = Space.xl),
                        horizontalArrangement =
                            Arrangement.spacedBy(if (sideways) Space.xl else Space.xxxl),
                    ) {
                        Column(
                            Modifier.weight(1f).widthIn(max = cap),
                            verticalArrangement = Arrangement.spacedBy(Space.section),
                            content = content,
                        )
                        Column(
                            Modifier.width(asideWidth),
                            verticalArrangement = Arrangement.spacedBy(Space.lg),
                            content = aside,
                        )
                    }
                } else {
                    Box(Modifier.widthIn(max = pageWidth).fillMaxWidth()) {
                        Column(
                            Modifier.widthIn(max = mainCap)
                                .fillMaxWidth()
                                .padding(bottom = Space.xl),
                            verticalArrangement = Arrangement.spacedBy(Space.section),
                        ) {
                            if (aside != null && asideFirstWhenStacked) aside()
                            content()
                            if (aside != null && !asideFirstWhenStacked) aside()
                        }
                    }
                }
            }
        }
    }
}

/**
 * A full screen whose parts scroll on their own instead of the page scrolling as one, such as Lab
 * Studio's conversation beside its preview. It keeps [WorkshopPage]'s paper, safe areas (the
 * keyboard among them, so it shrinks the parts rather than covering them), margins, page width and
 * [header]; [content] fills the height left below the header. On a phone held sideways the space
 * above and below tightens, so the parts keep room to scroll. Under the floating capsule the page
 * runs to the bottom edge, as [WorkshopPage] does: each scrolling part pads its own end by
 * [LocalBottomBarSpace], and anything pinned at the bottom of a part keeps clear of the capsule.
 */
@Composable
fun WorkshopFixedPage(
    header: @Composable () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val wide = LocalExpanded.current
    val sideways = LocalSideways.current
    val edge =
        when {
            wide -> Space.xxl
            sideways -> Space.sm
            else -> Space.screenTop
        }
    val bar = LocalBottomBarSpace.current
    val insets =
        if (bar > 0.dp)
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        else WindowInsets.safeDrawing
    Box(
        Modifier.fillMaxSize()
            .background(Ink.paper)
            .windowInsetsPadding(insets)
            .padding(horizontal = if (wide) Space.xxxl else Space.screen)
            .padding(top = edge, bottom = if (bar > 0.dp) 0.dp else edge),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = DEFAULT_PAGE_WIDTH + ASIDE_WIDTH).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(if (sideways) Space.sm else Space.section),
        ) {
            header()
            Column(Modifier.weight(1f).fillMaxWidth(), content = content)
        }
    }
}

/**
 * A page's title row: a back button on phones and tablets, the title, and optional [trailing]
 * actions, then on a main page the app's own actions (the Activity bell, [LocalShellActions]). On a
 * desktop the sidebar replaces the back button, the title grows, and the app's actions sit in the
 * bar above the page instead.
 */
@Composable
fun WorkshopHeader(
    title: String,
    onBack: () -> Unit,
    groupTrailing: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.inline),
    ) {
        // Root destinations do not need back navigation; child destinations do on every platform.
        val wide = LocalExpanded.current
        if (!LocalTopLevel.current)
            CircleButton(
                stringResource(Res.string.action_back),
                Glyph.Back,
                onBack,
                fill = Ink.surfaceMuted,
                outlined = true,
            )
        Txt(
            title,
            if (wide) Type.displayLg else Type.title,
            modifier = if (groupTrailing) Modifier else Modifier.weight(1f),
        )
        trailing()
        if (groupTrailing) Spacer(Modifier.weight(1f))
        if (!wide) LocalShellActions.current?.invoke(this)
    }
}
