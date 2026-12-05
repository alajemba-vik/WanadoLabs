package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.screens.lab.Panel
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.raisedShadow
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The guide card floats over the bench and can be moved anywhere by its grab bar or header, like a
 * floating window. The cross in its corner tucks it away: the card is drawn back into Puff-Puff,
 * who gulps and stays where the card was, a little bigger, as a button. Tap Puff-Puff (or drag
 * Puff-Puff somewhere else first) and the card pops back out of Puff-Puff, wherever Puff-Puff is.
 *
 * Everything hangs off one point, Puff-Puff's centre ([LabSession.guidePin]): the open card is
 * placed so its Puff-Puff sits there, and the tucked Puff-Puff sits there too. So the two states
 * always line up.
 */
@Composable
internal fun BoxWithConstraintsScope.LabGuideOverlay(
    model: LabSession,
    ui: LabUi,
    maxCardWidth: Dp,
    maxCardHeight: Dp,
    visible: Boolean,
    homeLift: Dp = 0.dp,
) {
    var review by remember(model) { mutableStateOf<Int?>(null) }
    // Which step was showing when the card was tucked away, so Puff-Puff can show a dot for
    // anything new.
    var seenStep by remember(model) { mutableStateOf(if (model.guideTucked) ui.step else -1) }
    // 1: the card is out. 0: it is inside Puff-Puff. The spring that brings it out may carry it a
    // touch past 1.
    val open = remember(model) { Animatable(if (model.guideTucked) 0f else 1f) }
    // Puff-Puff's swell: the gulp as the card goes in, and the wind-up before it comes back out.
    val gulp = remember(model) { Animatable(0f) }
    val geo = remember(model) { GuideGeometry() }
    val scope = rememberCoroutineScope()
    if (!visible) return

    val density = LocalDensity.current
    val px = { d: Dp -> with(density) { d.toPx() } }
    val margin = px(Space.md)
    // The card may go anywhere below the top bar, over the organiser or the reading if the learner
    // wants it there.
    val bounds =
        Rect(
            margin,
            margin,
            (px(maxWidth) - margin).coerceAtLeast(margin),
            (px(maxHeight) - margin).coerceAtLeast(margin),
        )
    geo.homeLift = px(homeLift)
    val mascotLocal =
        Offset(px(Space.md + PUFF_IN_CARD / 2), px(Space.xs + HANDLE_STRIP + Dim.touch / 2))
    val bubbleRadius = px(PUFF_DISC) / 2f
    geo.bounds = bounds
    geo.mascotLocal = mascotLocal
    geo.bubbleRadius = bubbleRadius
    val roomW = with(density) { bounds.width.coerceAtLeast(0f).toDp() }
    val roomH = with(density) { bounds.height.coerceAtLeast(0f).toDp() }
    // A size the learner chose wins over the screen's default, as long as the card still fits on
    // the bench.
    val chosen = model.guideSize
    val width = minOf(chosen?.width ?: maxCardWidth, roomW)
    val fixedHeight = chosen?.height?.let { minOf(it, roomH) }
    val cardMax = fixedHeight ?: minOf(maxCardHeight, roomH)
    // Dragging the corner grip: the card's top-left corner stays put and the bottom-right follows
    // the finger.
    val resizeBy by
        rememberUpdatedState<(Offset) -> Unit>({ delta ->
            if (model.guidePin == null) model.guidePin = geo.mascot
            val from =
                model.guideSize
                    ?: with(density) {
                        DpSize(geo.cardSize.width.toDp(), geo.cardSize.height.toDp())
                    }
            model.sizeGuide(
                DpSize(
                    (from.width + with(density) { delta.x.toDp() }).coerceIn(
                        minOf(GUIDE_MIN_WIDTH, roomW),
                        roomW,
                    ),
                    (from.height + with(density) { delta.y.toDp() }).coerceIn(
                        minOf(GUIDE_MIN_HEIGHT, roomH),
                        roomH,
                    ),
                ),
                save = false,
            )
        })
    val resizeStep: (Boolean) -> Unit = { bigger ->
        val from =
            model.guideSize
                ?: with(density) { DpSize(geo.cardSize.width.toDp(), geo.cardSize.height.toDp()) }
        val k = if (bigger) 1.15f else 1f / 1.15f
        model.sizeGuide(
            DpSize(
                (from.width * k).coerceIn(minOf(GUIDE_MIN_WIDTH, roomW), roomW),
                (from.height * k).coerceIn(minOf(GUIDE_MIN_HEIGHT, roomH), roomH),
            )
        )
    }

    val tuck: () -> Unit = {
        model.guidePin = geo.mascot
        model.workspace.save()
        model.guideTucked = true
        seenStep = ui.step
        scope.launch {
            if (Motion.reduced) {
                open.snapTo(0f)
                return@launch
            }
            // Puff-Puff swallows as the card arrives, not after it is gone.
            launch {
                kotlinx.coroutines.delay(230)
                gulp.animateTo(1f, tween(110))
                gulp.animateTo(0f, spring(dampingRatio = .38f, stiffness = 520f))
            }
            open.animateTo(0f, tween(340, easing = SUCK_IN))
        }
    }
    val spitOut: () -> Unit = {
        model.guideTucked = false
        scope.launch {
            if (Motion.reduced) {
                open.snapTo(1f)
                return@launch
            }
            gulp.animateTo(1f, tween(120))
            launch { gulp.animateTo(0f, spring(dampingRatio = .45f, stiffness = 420f)) }
            open.animateTo(1f, spring(dampingRatio = .62f, stiffness = 380f))
            // Where the card actually came to rest (it is kept on screen) is where Puff-Puff now
            // lives.
            model.guidePin = geo.mascot
            model.workspace.save()
        }
    }
    // Moves the card (or the tucked Puff-Puff) with the finger, never past the edges of the bench.
    val moveBy by
        rememberUpdatedState<(Offset) -> Unit>({ delta ->
            val from = model.guidePin ?: geo.mascot
            model.guidePin =
                if (model.guideTucked) geo.clampBubble(from + delta) else geo.clampPin(from + delta)
        })
    val unread = model.guideTucked && ui.step != seenStep

    Layout(
        content = {
            GuideCard(
                model,
                ui,
                width,
                cardMax,
                fixedHeight,
                review,
                { review = it },
                open,
                onTuck = tuck,
                onResize = resizeBy,
                onResizeStep = resizeStep,
                onResizeEnd = { model.sizeGuide(model.guideSize) },
                dragModifier =
                    Modifier.bringsToFront { model.workspace.front = Panel.Guide }
                        .pointerInput(model) {
                            // Let go, it stays exactly where the finger left it: no snapping to an
                            // edge, no settle afterwards.
                            detectDragGestures(
                                onDragEnd = model::panelMoved,
                                onDragCancel = model::panelMoved,
                            ) { change, delta ->
                                change.consume()
                                moveBy(delta)
                            }
                        }
                        .semantics {
                            customActions =
                                listOf(
                                    CustomAccessibilityAction("Move the guide to the top") {
                                        model.guidePin =
                                            geo.clampPin(
                                                Offset(geo.mascot.x, Float.NEGATIVE_INFINITY)
                                            )
                                        true
                                    },
                                    CustomAccessibilityAction("Move the guide to the bottom") {
                                        model.guidePin =
                                            geo.clampPin(
                                                Offset(geo.mascot.x, Float.POSITIVE_INFINITY)
                                            )
                                        true
                                    },
                                )
                        },
            )
            PuffBubble(
                pose = ui.pose,
                showMascot = model.puffPuffOn,
                unread = unread,
                discAlpha = { (1f - open.value).coerceIn(0f, 1f) },
                onOpen = spitOut,
                dragModifier =
                    Modifier.bringsToFront { model.workspace.front = Panel.Guide }
                        .pointerInput(model) {
                            // Let go, it stays exactly where the finger left it: no snapping to an
                            // edge, no settle afterwards.
                            detectDragGestures(
                                onDragEnd = model::panelMoved,
                                onDragCancel = model::panelMoved,
                            ) { change, delta ->
                                change.consume()
                                moveBy(delta)
                            }
                        },
            )
        },
        modifier = Modifier.matchParentSize(),
    ) { measurables, constraints ->
        // Read here, not only in composition: the layout must run again whenever the room around
        // the card changes
        // (the rack moving, the screen turning), or the card would keep a stale position.
        geo.bounds = bounds
        geo.mascotLocal = mascotLocal
        geo.bubbleRadius = bubbleRadius
        geo.homeLift = px(homeLift)
        val cardW = with(density) { width.roundToPx() }
        val card =
            measurables[0].measure(
                Constraints(
                    minWidth = cardW,
                    maxWidth = cardW,
                    maxHeight = with(density) { cardMax.roundToPx() },
                )
            )
        val puff = measurables[1].measure(Constraints())
        layout(constraints.maxWidth, constraints.maxHeight) {
            geo.cardSize = Size(card.width.toFloat(), card.height.toFloat())
            val topLeft = geo.cardTopLeft(model.guidePin)
            geo.mascot = topLeft + geo.mascotLocal
            val p = open.value
            if (p > .001f)
                card.placeWithLayer(topLeft.x.roundToInt(), topLeft.y.roundToInt()) {
                    // Drawn into Puff-Puff: the card shrinks towards Puff-Puff's spot in its header
                    // and fades as it arrives.
                    val s = .06f + .94f * p
                    scaleX = s
                    scaleY = s
                    alpha = (p * 2.4f).coerceIn(0f, 1f)
                    transformOrigin =
                        TransformOrigin(
                            geo.mascotLocal.x / card.width,
                            geo.mascotLocal.y / card.height,
                        )
                }
            if (p < .999f) {
                val t = p.coerceIn(0f, 1f)
                val home = geo.clampBubble(model.guidePin ?: geo.mascot)
                val c =
                    Offset(
                        home.x + (geo.mascot.x - home.x) * t,
                        home.y + (geo.mascot.y - home.y) * t,
                    )
                puff.placeWithLayer(
                    (c.x - puff.width / 2f).roundToInt(),
                    (c.y - puff.height / 2f).roundToInt(),
                ) {
                    // Inside the card Puff-Puff is header-sized; tucked, a little bigger, with a
                    // swell as it gulps.
                    val s = (1f - (1f - PUFF_IN_CARD / PUFF_TUCKED) * t) * (1f + .14f * gulp.value)
                    scaleX = s
                    scaleY = s
                }
            }
        }
    }
}

/**
 * The geometry the guide's layout and its gestures share. Plain fields: it is written during
 * layout.
 */
internal class GuideGeometry {
    var bounds = Rect.Zero
    var cardSize = Size.Zero
    /** Where Puff-Puff sits inside the open card, from its top-left corner. */
    var mascotLocal = Offset.Zero
    /** Puff-Puff's centre this frame, in the overlay. */
    var mascot = Offset.Zero
    var bubbleRadius = 0f
    /** How far above the bottom the card's home sits, clear of the organiser's home. */
    var homeLift = 0f

    fun cardTopLeft(pin: Offset?): Offset {
        val raw =
            if (pin == null) Offset(bounds.left, bounds.bottom - homeLift - cardSize.height)
            else pin - mascotLocal
        return Offset(
            raw.x.coerceIn(bounds.left, max(bounds.left, bounds.right - cardSize.width)),
            raw.y.coerceIn(bounds.top, max(bounds.top, bounds.bottom - cardSize.height)),
        )
    }

    fun clampPin(pin: Offset) = cardTopLeft(pin) + mascotLocal

    fun clampBubble(c: Offset) =
        Offset(
            c.x.coerceIn(
                bounds.left + bubbleRadius,
                max(bounds.left + bubbleRadius, bounds.right - bubbleRadius),
            ),
            c.y.coerceIn(
                bounds.top + bubbleRadius,
                max(bounds.top + bubbleRadius, bounds.bottom - bubbleRadius),
            ),
        )
}

/**
 * The guide tucked away: Puff-Puff on a small disc, a little bigger than in the card's header,
 * wherever the card was. A dot means there is something new to read. Tap to bring the card back
 * out; drag to move Puff-Puff.
 */
@Composable
internal fun PuffBubble(
    pose: String,
    showMascot: Boolean,
    unread: Boolean,
    discAlpha: () -> Float,
    onOpen: () -> Unit,
    dragModifier: Modifier,
) {
    Box(Modifier.size(PUFF_DISC)) {
        Box(
            Modifier.matchParentSize()
                .graphicsLayer { alpha = discAlpha() }
                .raisedShadow(CircleShape)
                .clip(CircleShape)
                .background(Ink.surface)
        )
        Box(
            Modifier.matchParentSize()
                .clip(CircleShape)
                .then(dragModifier)
                .clickable(role = Role.Button, onClickLabel = "Open the guide", onClick = onOpen)
                .semantics {
                    contentDescription =
                        if (unread) "Puff-Puff has something new to tell you" else "Open the guide"
                },
            contentAlignment = Alignment.Center,
        ) {
            if (showMascot) Mascot(pose, PUFF_TUCKED)
            else
                Box(Modifier.graphicsLayer { alpha = discAlpha() }) {
                    GlyphIcon(Glyph.ChevronDown, 22.dp, Ink.forest, rotation = 180f)
                }
        }
        if (unread)
            Box(
                Modifier.align(Alignment.TopEnd)
                    .size(14.dp)
                    .graphicsLayer { alpha = discAlpha() }
                    .clip(CircleShape)
                    .background(Ink.brand)
                    .border(Border.outline, Ink.surface, CircleShape)
            )
    }
}

/**
 * Puff-Puff in the card's header, and tucked away: only a little bigger, so it reads as the same
 * Puff-Puff.
 */
internal val PUFF_IN_CARD = 30.dp
internal val PUFF_TUCKED = 38.dp
internal val PUFF_DISC = 52.dp
/** Accelerates into Puff-Puff, like something being drawn in. */
internal val SUCK_IN = CubicBezierEasing(.55f, 0f, .8f, .25f)
