package com.wanadolabs.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.ui.mascot.LocalPuffMomentPage
import com.wanadolabs.ui.mascot.PuffMomentPage
import com.wanadolabs.ui.mascot.observePuffActivity
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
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

/**
 * Every full screen outside a lab is a WorkshopPage: paper background edge to edge, content clear
 * of the notch and system bars, [Space.screen] side margins and [Space.section] between sections.
 *
 * [header] (usually a [WorkshopHeader]) spans the full width above everything else. [aside] is the
 * page's right-hand rail (progress, next lab, account). When there is room it sits beside the main
 * column, as on a desktop; on narrower screens it follows the main content in one column.
 */
@Composable
fun WorkshopPage(
    maxWidth: Dp = DEFAULT_PAGE_WIDTH,
    header: (@Composable () -> Unit)? = null,
    aside: (@Composable ColumnScope.() -> Unit)? = null,
    asideFirstWhenStacked: Boolean = false,
    puffMoments: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Inside BoxWithConstraints `maxWidth` means the space available, so keep the page's cap under
    // its own name.
    val cap = maxWidth
    val scroll = rememberScrollState()
    val preferences = if (puffMoments) koinInject<ProgressRepository>() else null
    val momentPage =
        if (preferences != null) remember(preferences) { PuffMomentPage(preferences.puffPuffOn) }
        else null
    if (momentPage != null && preferences != null) {
        val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
        val scrolling = scroll.isScrollInProgress
        SideEffect {
            momentPage.enabled = preferences.puffPuffOn
            momentPage.foreground = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
            if (momentPage.scrolling != scrolling) momentPage.markActivity()
            momentPage.scrolling = scrolling
        }
    }
    val activityModifier =
        if (momentPage != null) Modifier.observePuffActivity(momentPage) else Modifier
    CompositionLocalProvider(LocalPuffMomentPage provides momentPage) {
        Box(Modifier.fillMaxSize().background(Ink.paper).then(activityModifier)) {
            BoxWithConstraints(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                val wide = LocalExpanded.current
                val sideways = LocalSideways.current
                val side = aside != null && (this.maxWidth >= RAIL_BESIDE_WIDTH || sideways)
                val asideWidth = if (sideways) SIDEWAYS_ASIDE_WIDTH else ASIDE_WIDTH
                // On a wide screen the page breathes: bigger margins, and the content column caps
                // at a
                // readable width.
                val margin = if (wide) Space.xxxl else Space.screen
                Column(
                    Modifier.fillMaxSize()
                        .verticalScroll(scroll)
                        .padding(
                            horizontal = margin,
                            vertical = if (wide) Space.xxl else Space.screenTop,
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Every desktop page sits on the same grid: one page width, content starting at
                    // the
                    // same left edge. A page with a narrower cap (a settings form) keeps that edge
                    // instead of floating in the middle of the window.
                    val pageWidth =
                        when {
                            wide -> DEFAULT_PAGE_WIDTH + ASIDE_WIDTH
                            side -> cap + asideWidth
                            else -> cap
                        }
                    val mainCap = if (side) Dp.Unspecified else cap
                    // The header spans the page above both columns, so a title never ends up below
                    // the
                    // rail.
                    if (header != null)
                        Box(
                            Modifier.widthIn(max = pageWidth)
                                .fillMaxWidth()
                                .padding(bottom = Space.section)
                        ) {
                            header()
                        }
                    if (side) {
                        Row(
                            Modifier.widthIn(max = pageWidth)
                                .fillMaxWidth()
                                .padding(bottom = Space.xl),
                            horizontalArrangement =
                                Arrangement.spacedBy(if (sideways) Space.xl else Space.xxxl),
                        ) {
                            Column(
                                Modifier.weight(1f),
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
}

/**
 * A page's title row: a back button on phones and tablets, the title, and optional [trailing]
 * actions. On a desktop the sidebar replaces the back button and the title grows.
 */
@Composable
fun WorkshopHeader(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.inline),
    ) {
        // With the sidebar on screen, every destination is one click away, so pages skip the back
        // button and show their title large, like a desktop app.
        val wide = LocalExpanded.current
        if (!wide)
            CircleButton(
                stringResource(Res.string.action_back),
                Glyph.Back,
                onBack,
                fill = Ink.surfaceMuted,
                outlined = true,
            )
        Txt(title, if (wide) Type.displayLg else Type.title, modifier = Modifier.weight(1f))
        trailing()
    }
}
