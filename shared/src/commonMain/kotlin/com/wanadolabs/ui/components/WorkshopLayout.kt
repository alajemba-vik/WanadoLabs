package com.wanadolabs.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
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

/** Width of a page's main column on a wide screen. */
val DEFAULT_PAGE_WIDTH = 1040.dp

/** A single column of forms or settings: narrower than [DEFAULT_PAGE_WIDTH], easy to scan. */
val FORM_PAGE_WIDTH = 680.dp

/** Width of the right-hand rail on wide pages. */
private val ASIDE_WIDTH = 340.dp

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
    content: @Composable ColumnScope.() -> Unit,
) {
    // Inside BoxWithConstraints `maxWidth` means the space available, so keep the page's cap under
    // its own name.
    val cap = maxWidth
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize().background(Ink.paper)) {
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val wide = LocalExpanded.current
            val sideways = LocalSideways.current
            val side = aside != null && (this.maxWidth >= 880.dp || sideways)
            val asideWidth = if (sideways) SIDEWAYS_ASIDE_WIDTH else ASIDE_WIDTH
            // On a wide screen the page breathes: bigger margins, and the content column caps at a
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
                // Every desktop page sits on the same grid: one page width, content starting at the
                // same
                // left edge. A page with a narrower cap (a settings form) keeps that edge instead
                // of
                // floating in the middle of the window.
                val pageWidth =
                    if (wide) DEFAULT_PAGE_WIDTH + ASIDE_WIDTH
                    else if (side) cap + asideWidth else cap
                val mainCap = if (side) Dp.Unspecified else cap
                // The header spans the page above both columns, so a title never ends up below the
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
                        Modifier.widthIn(max = pageWidth).fillMaxWidth().padding(bottom = Space.xl),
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

@Composable
fun WorkshopHeader(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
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

/**
 * A [WorkshopCard] on top of a small deck. Up to two backing cards peek out underneath, staggered
 * toward the end edge. Fewer layers appear as the learner finishes the workshop.
 */
@Composable
fun CardStack(
    behind: Int,
    modifier: Modifier = Modifier,
    tint: Color = Ink.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    val layers = behind.coerceIn(0, 2)
    val shape = RoundedCornerShape(Dim.radiusCard)
    Box(modifier.padding(bottom = Space.sm * layers)) {
        for (layer in layers downTo 1) {
            Box(
                Modifier.matchParentSize()
                    .offset(y = Space.sm * layer)
                    .padding(start = Space.lg * layer, end = Space.xs * layer)
                    .clip(shape)
                    .background(lerp(tint, Ink.line, .36f * layer))
                    .border(Border.hairline, Ink.line, shape)
            )
        }
        WorkshopCard(Modifier.fillMaxWidth(), tint = tint, content = content)
    }
}

/**
 * The one card style: surface fill, [Dim.radiusCard] corners, hairline border, no shadow. Never
 * nest one in another.
 */
@Composable
fun WorkshopCard(
    modifier: Modifier = Modifier,
    tint: Color = Ink.surface,
    brush: Brush? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(Dim.radiusCard)
    Column(
        modifier
            .clip(shape)
            .then(if (brush == null) Modifier.background(tint) else Modifier.background(brush))
            .border(Border.hairline, Ink.cardLine, shape),
        content = content,
    )
}

@Composable
fun BenchProgress(done: Int, total: Int, modifier: Modifier = Modifier) {
    val fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(Modifier.fillMaxWidth()) {
            Txt("$done of $total labs complete", Type.caption, Ink.ink2, Modifier.weight(1f))
            Txt("${(fraction * 100).toInt()}%", Type.caption, Ink.brand)
        }
        WorkshopProgress(fraction, Modifier.fillMaxWidth())
    }
}

@Composable
fun WorkshopAction(
    label: String,
    action: () -> Unit,
    modifier: Modifier = Modifier,
    fillOnCompact: Boolean = true,
) {
    PushButton(label, action, modifier.widthIn(min = 116.dp), fillOnCompact = fillOnCompact)
}

/** The parent row supplies the switch role and handles input. */
@Composable
fun WorkshopSwitch(checked: Boolean) {
    val duration = if (Motion.reduced) 0 else 150
    val thumb by animateDpAsState(if (checked) 18.dp else 0.dp, tween(duration))
    val track by animateColorAsState(if (checked) Ink.brand else Ink.line, tween(duration))
    Box(
        Modifier.size(46.dp, 28.dp).clip(CircleShape).background(track),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier.offset(x = thumb)
                .padding(Space.xs)
                .size(20.dp)
                .clip(CircleShape)
                .background(Ink.surface)
        )
    }
}
