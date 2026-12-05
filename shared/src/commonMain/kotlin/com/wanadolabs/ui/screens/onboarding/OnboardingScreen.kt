package com.wanadolabs.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.PlatformBackHandler
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.PoweredIllustration
import com.wanadolabs.ui.components.PoweredWorkshopArt
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.TalkBubble
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopProgress
import com.wanadolabs.ui.mascot.ExcitedMascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type

private class Step(
    val puff: String,
    val title: String,
    val detail: String,
    /** The page's picture, drawn into the modifier it is given. */
    val art: @Composable (Modifier) -> Unit,
    val action: String,
)

// Page 1 says what WanadoLabs is; page 2 says how a lab works. Written for someone who has never
// built a circuit.
private val STEPS =
    listOf(
        Step(
            "Hi, I'm Puff-Puff! I'm so glad you're here!",
            "Learn electronics by building.",
            "WanadoLabs is a pocket workshop. You'll light up LEDs, wire real circuits and build a computer, one short lab at a time. No experience needed: we start from the very beginning.",
            { modifier ->
                PoweredWorkshopArt(PoweredIllustration.Circuit, "welcome-circuit", modifier)
            },
            "Continue",
        ),
        Step(
            "I'll be right beside you. Stuck? Just tap me for a hint.",
            "How a lab works",
            "Each lab is a small project. Pick up a part, plug it in, and see what happens. If something burns out, we learn from it and try again.",
            { modifier -> WorkshopArt(Illustration.Meter, modifier) },
            "Start my first lab",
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
    var index by rememberSaveable { mutableStateOf(0) }
    val step = STEPS[index]
    val last = index == STEPS.lastIndex
    // Each step is part of this screen, not a screen of its own, so back returns to the previous
    // step.
    PlatformBackHandler(enabled = index > 0) { index-- }
    val wide = LocalExpanded.current
    val still = Motion.reduced

    Column(
        Modifier.fillMaxSize().background(Ink.paper).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        TopBar(index, onSkip = onExploreWorkshop)
        // The page runs all the way to the bottom edge. The button floats over it on a transparent
        // row,
        // so art is never cut off by a hard band above the button.
        Box(
            Modifier.weight(1f).fillMaxWidth().pointerInput(index) {
                var horizontalDistance = 0f
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, amount -> horizontalDistance += amount },
                    onDragEnd = { if (horizontalDistance > 96f && index > 0) index-- },
                )
            }
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // Short and wide (a phone on its side): art beside the words, so nothing has to
                // scroll.
                val sideBySide = maxWidth > maxHeight * 1.2f && maxHeight < 560.dp
                val artHeight =
                    when {
                        sideBySide -> (maxHeight - Space.xxl).coerceIn(140.dp, 320.dp)
                        wide -> 340.dp
                        else -> (maxHeight * .27f).coerceIn(140.dp, 260.dp)
                    }
                AnimatedContent(
                    targetState = index,
                    transitionSpec = {
                        if (still) EnterTransition.None togetherWith ExitTransition.None
                        else {
                            val forward = targetState > initialState
                            val slide = spring<IntOffset>(dampingRatio = .85f, stiffness = 320f)
                            (slideInHorizontally(slide) { if (forward) it / 3 else -it / 3 } +
                                fadeIn(tween(220))) togetherWith
                                (slideOutHorizontally(slide) { if (forward) -it / 3 else it / 3 } +
                                    fadeOut(tween(160)))
                        }
                    },
                    label = "welcome-step",
                ) { shown ->
                    val s = STEPS[shown]
                    val bubble: @Composable () -> Unit = {
                        Arrive(delayMs = 260, still = still, from = Arrival.Pop) {
                            PuffSays(
                                s.puff,
                                Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                                mood = shown,
                                size = if (sideBySide) 56.dp else 84.dp,
                            )
                        }
                    }
                    val art: @Composable () -> Unit = {
                        Arrive(delayMs = 60, still = still, from = Arrival.Drop) {
                            s.art(Modifier.widthIn(max = 640.dp).fillMaxWidth().height(artHeight))
                        }
                    }
                    val words: @Composable () -> Unit = {
                        Arrive(delayMs = 420, still = still, from = Arrival.Rise) {
                            Column(
                                Modifier.widthIn(max = 560.dp),
                                horizontalAlignment =
                                    if (sideBySide) Alignment.Start
                                    else Alignment.CenterHorizontally,
                                verticalArrangement =
                                    Arrangement.spacedBy(if (sideBySide) Space.xs else Space.md),
                            ) {
                                Txt(
                                    s.title,
                                    if (sideBySide) Type.displayLg else Type.displayXl,
                                    align = if (sideBySide) TextAlign.Start else TextAlign.Center,
                                )
                                Txt(
                                    s.detail,
                                    Type.body,
                                    Ink.ink2,
                                    align = if (sideBySide) TextAlign.Start else TextAlign.Center,
                                )
                            }
                        }
                    }
                    if (sideBySide) {
                        Row(
                            Modifier.fillMaxSize().padding(horizontal = Space.screen),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Space.xxl),
                        ) {
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { art() }
                            // The words scroll right to the bottom edge, passing under the
                            // transparent button row,
                            // so there's no hard line cutting them off.
                            // Short screens: the button sits at the end of the words, where the
                            // reader finishes.
                            // Short screens: the words scroll in their own column and the button
                            // stays put beneath them,
                            // always visible and never covering text.
                            Column(
                                Modifier.weight(1f).fillMaxHeight().padding(vertical = Space.md)
                            ) {
                                Column(
                                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                                    verticalArrangement =
                                        Arrangement.spacedBy(Space.sm, Alignment.CenterVertically),
                                ) {
                                    bubble()
                                    words()
                                }
                                Row(
                                    Modifier.fillMaxWidth().padding(top = Space.md),
                                    horizontalArrangement = Arrangement.End,
                                ) {
                                    PushButton(
                                        s.action,
                                        {
                                            if (shown == STEPS.lastIndex) onStartFirstLab()
                                            else index++
                                        },
                                        Modifier.widthIn(min = 200.dp),
                                    )
                                }
                            }
                        }
                    } else {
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
                            verticalArrangement =
                                Arrangement.spacedBy(Space.lg, Alignment.CenterVertically),
                        ) {
                            bubble()
                            art()
                            words()
                        }
                    }
                }
            }
            // Taller screens: the button floats on a transparent row over the bottom of the page.
            BoxWithConstraints(Modifier.matchParentSize()) {
                if (!(maxWidth > maxHeight * 1.2f && maxHeight < 560.dp)) {
                    Box(Modifier.align(Alignment.BottomCenter)) {
                        BottomBar(step.action) { if (last) onStartFirstLab() else index++ }
                    }
                }
            }
        }
    }
}

/** Room left at the bottom of the page so content can scroll clear of the floating button. */
private val BAR_SPACE = 96.dp

private enum class Arrival {
    Drop,
    Pop,
    Rise,
}

/**
 * Brings a piece of the page in after [delayMs]: art drops onto the bench and settles with a
 * bounce, the speech bubble pops, and words rise gently. So each page assembles itself instead of
 * just appearing.
 */
@Composable
private fun Arrive(delayMs: Int, still: Boolean, from: Arrival, content: @Composable () -> Unit) {
    val progress = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!still) {
            kotlinx.coroutines.delay(delayMs.toLong())
            progress.animateTo(
                1f,
                spring(dampingRatio = if (from == Arrival.Rise) 1f else .48f, stiffness = 260f),
            )
        }
    }
    Box(
        Modifier.graphicsLayer {
            val p = progress.value
            alpha = p.coerceIn(0f, 1f)
            when (from) {
                Arrival.Drop -> {
                    translationY = -(1f - p) * 60.dp.toPx()
                    rotationZ = (1f - p) * -7f
                }
                Arrival.Pop -> {
                    scaleX = .6f + .4f * p
                    scaleY = .6f + .4f * p
                    transformOrigin = TransformOrigin(0f, .5f)
                }
                Arrival.Rise -> translationY = (1f - p) * 18.dp.toPx()
            }
        }
    ) {
        content()
    }
}

@Composable
private fun TopBar(index: Int, onSkip: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterHorizontally),
    ) {
        Row(
            Modifier.widthIn(max = 1040.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            // The brand stays put throughout onboarding, and the progress bar keeps one position
            // across the
            // sequence. A phone shows the mark alone so the bar keeps a useful length beside Skip.
            if (LocalCompact.current) com.wanadolabs.ui.components.BrandMark()
            else com.wanadolabs.ui.components.BrandLockup()
            WorkshopProgress((index + 1f) / STEPS.size, Modifier.weight(1f))
            Txt(
                "Skip",
                Type.bodyStrong,
                Ink.brand,
                Modifier.clip(RoundedCornerShape(Dim.radiusSm))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Go to the workshop",
                        onClick = onSkip,
                    )
                    .heightIn(min = Dim.touch)
                    .padding(horizontal = Space.md, vertical = Space.md),
            )
        }
    }
}

/**
 * An excited Puff-Puff with a real speech bubble pointing at him. Tapping him makes him spin and
 * say hello.
 */
@Composable
private fun PuffSays(
    text: String,
    modifier: Modifier,
    mood: Int = 0,
    size: androidx.compose.ui.unit.Dp = 84.dp,
) {
    val replies =
        if (mood == 0) listOf("Hee hee! Hello to you too!", "Let’s make something bright!")
        else listOf("I’m right here when you need a hint.", "We’ll figure it out together.")
    var reply by rememberSaveable(mood) { mutableStateOf(-1) }
    // A reaction is a small moment, not replacement copy. It returns to the useful onboarding
    // message.
    LaunchedEffect(reply) {
        if (reply >= 0) {
            kotlinx.coroutines.delay(3600)
            reply = -1
        }
    }
    // The tail starts at the bubble edge, so an 8pt row gap leaves its point close to Puff-Puff
    // without
    // crowding his fins. Keeping the pair centered makes it read as one conversation, not two
    // columns.
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
    ) {
        ExcitedMascot(size, mood = mood, onTap = { reply = (reply + 1) % replies.size })
        TalkBubble(
            if (reply >= 0) replies[reply] else text,
            // Puff-Puff's illustrated fin sits inset from his layout bounds; pull the bubble back
            // so its
            // tail lands near the visible fin rather than leaving a blank, detached-looking gutter.
            Modifier.offset(x = (-14).dp)
                .weight(1f, fill = false)
                .align(Alignment.CenterVertically)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

/**
 * The next-step button along the bottom: right-aligned on wide screens, full width on phones. No
 * divider above it: on a plain page the button itself marks the end of the content, as in most
 * mobile apps.
 */
@Composable
private fun BottomBar(action: String, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.screen, vertical = Space.lg),
        horizontalArrangement = Arrangement.Center,
    ) {
        Row(
            Modifier.widthIn(max = 1040.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            PushButton(action, onAction, Modifier.widthIn(min = 200.dp))
        }
    }
}
