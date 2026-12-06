package com.wanadolabs.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.PoweredIllustration
import com.wanadolabs.ui.components.PoweredWorkshopArt
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.mascot.WelcomeMood
import com.wanadolabs.ui.screens.onboarding.components.Arrival
import com.wanadolabs.ui.screens.onboarding.components.Arrive
import com.wanadolabs.ui.screens.onboarding.components.BUTTON_MIN_WIDTH
import com.wanadolabs.ui.screens.onboarding.components.OnboardingBottomBar
import com.wanadolabs.ui.screens.onboarding.components.OnboardingTopBar
import com.wanadolabs.ui.screens.onboarding.components.PuffSays
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.tweenOver
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.onboarding_continue
import wanadolabs.shared.generated.resources.onboarding_hello_body
import wanadolabs.shared.generated.resources.onboarding_hello_puff
import wanadolabs.shared.generated.resources.onboarding_hello_title
import wanadolabs.shared.generated.resources.onboarding_lab_body
import wanadolabs.shared.generated.resources.onboarding_lab_puff
import wanadolabs.shared.generated.resources.onboarding_lab_title
import wanadolabs.shared.generated.resources.onboarding_reply_hello_1
import wanadolabs.shared.generated.resources.onboarding_reply_hello_2
import wanadolabs.shared.generated.resources.onboarding_reply_lab_1
import wanadolabs.shared.generated.resources.onboarding_reply_lab_2
import wanadolabs.shared.generated.resources.onboarding_start

/**
 * One page of the welcome: what Puff-Puff says, how he behaves and what he replies when tapped, the
 * page's words, its picture and its button.
 */
private class Page(
    val puff: StringResource,
    val mood: WelcomeMood,
    val replies: List<StringResource>,
    val title: StringResource,
    val detail: StringResource,
    /** The page's picture, drawn into the modifier it is given. */
    val art: @Composable (Modifier) -> Unit,
    val action: StringResource,
)

// Page 1 says what WanadoLabs is; page 2 says how a lab works. Written for someone who has never
// built a circuit.
private val PAGES =
    listOf(
        Page(
            Res.string.onboarding_hello_puff,
            WelcomeMood.Hello,
            listOf(Res.string.onboarding_reply_hello_1, Res.string.onboarding_reply_hello_2),
            Res.string.onboarding_hello_title,
            Res.string.onboarding_hello_body,
            { modifier ->
                PoweredWorkshopArt(PoweredIllustration.Circuit, "welcome-circuit", modifier)
            },
            Res.string.onboarding_continue,
        ),
        Page(
            Res.string.onboarding_lab_puff,
            WelcomeMood.Attentive,
            listOf(Res.string.onboarding_reply_lab_1, Res.string.onboarding_reply_lab_2),
            Res.string.onboarding_lab_title,
            Res.string.onboarding_lab_body,
            { modifier -> WorkshopArt(Illustration.Meter, modifier) },
            Res.string.onboarding_start,
        ),
    )

/**
 * The first-run welcome, a full page on every screen size: a progress track and skip at the top, an
 * excited Puff-Puff speaking beside large art in the middle, and the next step at the bottom.
 * Moving to the next page slides the old page away and builds the new one up piece by piece: the
 * art drops onto the bench, Puff-Puff's bubble pops, then the words rise in.
 */
@Composable
fun OnboardingScreen(onStartFirstLab: () -> Unit, onExploreWorkshop: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    // Each page is part of this screen, not a screen of its own, so back returns to the previous
    // page.
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = index > 0,
    ) {
        index--
    }
    val advance: () -> Unit = {
        if (index == PAGES.lastIndex) onStartFirstLab() else index++
    }

    Column(
        Modifier.fillMaxSize().background(Ink.paper).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        OnboardingTopBar((index + 1f) / PAGES.size, onSkip = onExploreWorkshop)
        // The page runs all the way to the bottom edge. On taller screens the button floats over
        // it on a transparent row, so art is never cut off by a hard band above the button.
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().pointerInput(index) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, amount -> dragged += amount },
                    onDragEnd = { if (dragged > SWIPE_BACK.toPx() && index > 0) index-- },
                )
            }
        ) {
            val sideBySide = isSideBySide(maxWidth, maxHeight)
            val artHeight =
                when {
                    sideBySide -> (maxHeight - Space.xxl).coerceIn(ART_MIN, ART_MAX_SIDE)
                    LocalExpanded.current -> ART_WIDE
                    else -> (maxHeight * ART_SHARE).coerceIn(ART_MIN, ART_MAX)
                }
            AnimatedContent(
                targetState = index,
                transitionSpec = { pageChange(forward = targetState > initialState) },
                label = "welcome-step",
            ) { shown ->
                val page = PAGES[shown]
                if (sideBySide) SideBySidePage(page, artHeight, advance)
                else StackedPage(page, artHeight)
            }
            if (!sideBySide)
                Box(Modifier.align(Alignment.BottomCenter)) {
                    OnboardingBottomBar(stringResource(PAGES[index].action), advance)
                }
        }
    }
}

/**
 * Short and wide (a phone on its side): art beside the words, so nothing has to scroll the page.
 */
private fun isSideBySide(width: Dp, height: Dp): Boolean =
    width > height * SIDE_BY_SIDE_RATIO && height < SIDE_BY_SIDE_MAX_HEIGHT

/** The old page slides away the way the learner is going while the new one fades in. */
private fun pageChange(forward: Boolean): ContentTransform {
    if (Motion.reduced) return EnterTransition.None togetherWith ExitTransition.None
    val slide = spring<IntOffset>(dampingRatio = SLIDE_DAMPING, stiffness = SLIDE_STIFFNESS)
    val enter =
        slideInHorizontally(slide) { if (forward) it / SLIDE_SHARE else -it / SLIDE_SHARE } +
            fadeIn(tweenOver(PAGE_FADE_IN))
    val exit =
        slideOutHorizontally(slide) { if (forward) -it / SLIDE_SHARE else it / SLIDE_SHARE } +
            fadeOut(tweenOver(PAGE_FADE_OUT))
    return enter togetherWith exit
}

/** A tall page: Puff-Puff, the art and the words in one centred, scrolling column. */
@Composable
private fun StackedPage(page: Page, artHeight: Dp) {
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                start = Space.screen,
                end = Space.screen,
                top = Space.xl,
                bottom = BAR_SPACE,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.lg, Alignment.CenterVertically),
    ) {
        PuffBubble(page, sideBySide = false)
        PageArt(page, artHeight)
        PageWords(page, sideBySide = false)
    }
}

/**
 * A short, wide page: the art on the left; on the right the words scroll in their own column and
 * the button stays put beneath them, always visible and never covering text.
 */
@Composable
private fun SideBySidePage(page: Page, artHeight: Dp, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = Space.screen),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xxl),
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { PageArt(page, artHeight) }
        Column(Modifier.weight(1f).fillMaxHeight().padding(vertical = Space.md)) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterVertically),
            ) {
                PuffBubble(page, sideBySide = true)
                PageWords(page, sideBySide = true)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = Space.md),
                horizontalArrangement = Arrangement.End,
            ) {
                PushButton(
                    stringResource(page.action),
                    onAction,
                    Modifier.widthIn(min = BUTTON_MIN_WIDTH),
                )
            }
        }
    }
}

/** Puff-Puff saying the page's line; it pops in second. */
@Composable
private fun PuffBubble(page: Page, sideBySide: Boolean) {
    Arrive(BUBBLE_DELAY, Arrival.Pop) {
        PuffSays(
            stringResource(page.puff),
            page.replies.map { stringResource(it) },
            Modifier.widthIn(max = CONTENT_WIDTH).fillMaxWidth(),
            mood = page.mood,
            size = if (sideBySide) PUFF_SIDE else PUFF,
        )
    }
}

/** The page's picture; it drops in first. */
@Composable
private fun PageArt(page: Page, height: Dp) {
    Arrive(ART_DELAY, Arrival.Drop) {
        page.art(Modifier.widthIn(max = CONTENT_WIDTH).fillMaxWidth().height(height))
    }
}

/** The page's title and explanation; they rise in last. */
@Composable
private fun PageWords(page: Page, sideBySide: Boolean) {
    val align = if (sideBySide) TextAlign.Start else TextAlign.Center
    Arrive(WORDS_DELAY, Arrival.Rise) {
        Column(
            Modifier.widthIn(max = WORDS_WIDTH),
            horizontalAlignment = if (sideBySide) Alignment.Start else Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (sideBySide) Space.xs else Space.md),
        ) {
            Txt(
                stringResource(page.title),
                if (sideBySide) Type.displayLg else Type.displayXl,
                align = align,
            )
            Txt(stringResource(page.detail), Type.body, Ink.ink2, align = align)
        }
    }
}

/** How far a drag to the right must travel to go back a page. */
private val SWIPE_BACK = 96.dp

/** Wider than tall by this much, and shorter than the height below, puts art beside words. */
private const val SIDE_BY_SIDE_RATIO = 1.2f
private val SIDE_BY_SIDE_MAX_HEIGHT = 560.dp

/** The art's height: a share of a phone's height within bounds, or fixed on a desktop. */
private const val ART_SHARE = .27f
private val ART_MIN = 140.dp
private val ART_MAX = 260.dp
private val ART_MAX_SIDE = 320.dp
private val ART_WIDE = 340.dp

/** The widest the bubble and art grow, and the words' measure. */
private val CONTENT_WIDTH = 640.dp
private val WORDS_WIDTH = 560.dp
private val PUFF = 84.dp
private val PUFF_SIDE = 56.dp

/** Room left at the bottom of the page so content can scroll clear of the floating button. */
private val BAR_SPACE = 96.dp

// A page arrives piece by piece: art, then Puff-Puff's bubble, then the words.
private val ART_DELAY = 60.milliseconds
private val BUBBLE_DELAY = 260.milliseconds
private val WORDS_DELAY = 420.milliseconds

// The page change: a third of the width, a soft spring, and quick fades.
private const val SLIDE_SHARE = 3
private const val SLIDE_DAMPING = .85f
private const val SLIDE_STIFFNESS = 320f
private val PAGE_FADE_IN = 220.milliseconds
private val PAGE_FADE_OUT = 160.milliseconds
