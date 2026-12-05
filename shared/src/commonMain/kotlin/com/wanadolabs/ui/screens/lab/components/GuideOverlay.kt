package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.screens.lab.Panel
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Space
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.guide_move_bottom
import wanadolabs.shared.generated.resources.guide_move_top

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
    val tuck = remember(model) { TuckMotion(model.guideTucked) }
    val geo = remember(model) { GuideGeometry() }
    val scope = rememberCoroutineScope()
    if (!visible) return

    val density = LocalDensity.current
    val px = { d: Dp -> with(density) { d.toPx() } }
    val margin = px(Space.md)
    // The card may go anywhere below the top bar, over the organiser or the reading if the
    // learner wants it there.
    val bounds =
        Rect(
            margin,
            margin,
            (px(maxWidth) - margin).coerceAtLeast(margin),
            (px(maxHeight) - margin).coerceAtLeast(margin),
        )
    val mascotLocal =
        Offset(px(Space.md + PUFF_IN_CARD / 2), px(Space.xs + HANDLE_STRIP + Dim.touch / 2))
    val bubbleRadius = px(PUFF_DISC) / 2f
    val lift = px(homeLift)
    geo.update(bounds, mascotLocal, bubbleRadius, lift)
    val roomW = with(density) { bounds.width.coerceAtLeast(0f).toDp() }
    val roomH = with(density) { bounds.height.coerceAtLeast(0f).toDp() }
    // A size the learner chose wins over the screen's default, as long as the card still fits on
    // the bench.
    val chosen = model.guideSize
    val fixedHeight = chosen?.height?.let { minOf(it, roomH) }
    val frame =
        GuideFrame(
            width = minOf(chosen?.width ?: maxCardWidth, roomW),
            cardMax = fixedHeight ?: minOf(maxCardHeight, roomH),
            fixedHeight = fixedHeight,
        )

    fun currentSize() =
        model.guideSize
            ?: with(density) { DpSize(geo.cardSize.width.toDp(), geo.cardSize.height.toDp()) }
    fun fit(size: DpSize) =
        DpSize(
            size.width.coerceIn(minOf(GUIDE_MIN_WIDTH, roomW), roomW),
            size.height.coerceIn(minOf(GUIDE_MIN_HEIGHT, roomH), roomH),
        )
    // Dragging the corner grip: the card's top-left corner stays put and the bottom-right follows
    // the finger.
    val resizeBy by
        rememberUpdatedState<(Offset) -> Unit>({ delta ->
            if (model.guidePin == null) model.guidePin = geo.mascot
            val from = currentSize()
            val by = with(density) { DpSize(delta.x.toDp(), delta.y.toDp()) }
            model.sizeGuide(
                fit(DpSize(from.width + by.width, from.height + by.height)),
                save = false,
            )
        })
    val resize =
        ResizeHandlers(
            onDrag = { resizeBy(it) },
            onStep = { bigger -> model.sizeGuide(fit(currentSize() * resizeStep(bigger))) },
            onEnd = { model.sizeGuide(model.guideSize) },
        )

    val tuckIn: () -> Unit = {
        model.guidePin = geo.mascot
        model.workspace.save()
        model.tuckGuide()
        seenStep = ui.step
        scope.launch { tuck.tuck() }
    }
    val spitOut: () -> Unit = {
        model.untuckGuide()
        scope.launch {
            if (tuck.spitOut()) {
                // Where the card actually came to rest (it is kept on screen) is where Puff-Puff
                // now lives.
                model.guidePin = geo.mascot
                model.workspace.save()
            }
        }
    }
    // Moves the card (or the tucked Puff-Puff) with the finger, never past the edges of the bench.
    val moveBy by
        rememberUpdatedState<(Offset) -> Unit>({ delta ->
            val from = model.guidePin ?: geo.mascot
            model.guidePin =
                if (model.guideTucked) geo.clampBubble(from + delta) else geo.clampPin(from + delta)
        })
    val drag = Modifier.guideDrag(model) { moveBy(it) }
    val moveTop = stringResource(Res.string.guide_move_top)
    val moveBottom = stringResource(Res.string.guide_move_bottom)

    Layout(
        content = {
            GuideCard(
                model,
                ui,
                frame,
                review,
                { review = it },
                tuck.open,
                onTuck = tuckIn,
                resize = resize,
                dragModifier =
                    drag.semantics {
                        customActions =
                            listOf(
                                CustomAccessibilityAction(moveTop) {
                                    model.guidePin =
                                        geo.clampPin(Offset(geo.mascot.x, Float.NEGATIVE_INFINITY))
                                    true
                                },
                                CustomAccessibilityAction(moveBottom) {
                                    model.guidePin =
                                        geo.clampPin(Offset(geo.mascot.x, Float.POSITIVE_INFINITY))
                                    true
                                },
                            )
                    },
            )
            PuffBubble(
                pose = ui.pose,
                showMascot = model.puffPuffOn,
                unread = model.guideTucked && ui.step != seenStep,
                discAlpha = { (1f - tuck.open.value).coerceIn(0f, 1f) },
                onOpen = spitOut,
                dragModifier = drag,
            )
        },
        modifier = Modifier.matchParentSize(),
    ) { measurables, constraints ->
        // Read here, not only in composition: the layout must run again whenever the room around
        // the card changes (the rack moving, the screen turning), or the card would keep a stale
        // position.
        geo.update(bounds, mascotLocal, bubbleRadius, lift)
        val cardW = frame.width.roundToPx()
        val card =
            measurables[0].measure(
                Constraints(
                    minWidth = cardW,
                    maxWidth = cardW,
                    maxHeight = frame.cardMax.roundToPx(),
                )
            )
        val puff = measurables[1].measure(Constraints())
        layout(constraints.maxWidth, constraints.maxHeight) {
            geo.cardSize = Size(card.width.toFloat(), card.height.toFloat())
            val topLeft = geo.cardTopLeft(model.guidePin)
            geo.mascot = topLeft + geo.mascotLocal
            val p = tuck.open.value
            if (p > SHOWN)
                card.placeWithLayer(topLeft.x.roundToInt(), topLeft.y.roundToInt()) {
                    // Drawn into Puff-Puff: the card shrinks towards Puff-Puff's spot in its
                    // header and fades as it arrives.
                    val s = CARD_TUCKED_SCALE + (1f - CARD_TUCKED_SCALE) * p
                    scaleX = s
                    scaleY = s
                    alpha = (p * CARD_FADE).coerceIn(0f, 1f)
                    transformOrigin =
                        TransformOrigin(
                            geo.mascotLocal.x / card.width,
                            geo.mascotLocal.y / card.height,
                        )
                }
            if (p < 1f - SHOWN) {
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
                    val s =
                        (1f - (1f - PUFF_IN_CARD / PUFF_TUCKED) * t) *
                            (1f + GULP_SWELL * tuck.gulp.value)
                    scaleX = s
                    scaleY = s
                }
            }
        }
    }
}

/**
 * Moves the guide by dragging its header or the tucked Puff-Puff, and brings it to the front. Let
 * go and it stays exactly where the finger left it: no snapping to an edge, no settle afterwards.
 */
private fun Modifier.guideDrag(model: LabSession, moveBy: (Offset) -> Unit): Modifier =
    bringsToFront {
        model.workspace.front = Panel.Guide
    }
    .pointerInput(model) {
        detectDragGestures(onDragEnd = model::panelMoved, onDragCancel = model::panelMoved) {
            change,
            delta ->
            change.consume()
            moveBy(delta)
        }
    }

/** How small the card gets as it vanishes into Puff-Puff, and how fast it fades. */
private const val CARD_TUCKED_SCALE = .06f
private const val CARD_FADE = 2.4f
/** How much Puff-Puff swells as it gulps. */
private const val GULP_SWELL = .14f

/** Below this much open, the card is not drawn; above one minus it, the bubble is not. */
private const val SHOWN = .001f
