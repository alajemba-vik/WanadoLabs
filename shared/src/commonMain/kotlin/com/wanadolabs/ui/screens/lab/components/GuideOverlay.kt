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
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.screens.lab.Panel
import com.wanadolabs.ui.screens.lab.Workspace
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
 * Everything hangs off one point, Puff-Puff's centre ([Workspace.guidePin]): the open card is
 * placed so its Puff-Puff sits there, and the tucked Puff-Puff sits there too. So the two states
 * always line up.
 */
@Composable
internal fun BoxWithConstraintsScope.LabGuideOverlay(
    session: LabSession,
    ui: LabUi,
    maxCardWidth: Dp,
    maxCardHeight: Dp,
    visible: Boolean,
    homeLift: Dp,
) {
    var review by remember(session) { mutableStateOf<Int?>(null) }
    // Which step was showing when the card was tucked away, so Puff-Puff can show a dot for
    // anything new.
    var seenStep by remember(session) { mutableStateOf(if (session.guideTucked) ui.step else -1) }
    val tuck = remember(session) { TuckMotion(session.guideTucked) }
    val geo = remember(session) { GuideGeometry() }
    val scope = rememberCoroutineScope()
    if (!visible) return

    val workspace = session.workspace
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
    val chosen = workspace.guideSize
    val fixedHeight = chosen?.height?.let { minOf(it, roomH) }
    val frame =
        GuideFrame(
            width = minOf(chosen?.width ?: maxCardWidth, roomW),
            cardMax = fixedHeight ?: minOf(maxCardHeight, roomH),
            fixedHeight = fixedHeight,
        )
    val resize = guideResize(workspace, geo, DpSize(roomW, roomH))

    val tuckIn: () -> Unit = {
        workspace.guidePin = geo.mascot
        workspace.save()
        session.tuckGuide()
        seenStep = ui.step
        scope.launch { tuck.tuck() }
    }
    val spitOut: () -> Unit = {
        session.untuckGuide()
        scope.launch {
            if (tuck.spitOut()) {
                // Where the card actually came to rest (it is kept on screen) is where Puff-Puff
                // now lives.
                workspace.guidePin = geo.mascot
                workspace.save()
            }
        }
    }
    // Moves the card (or the tucked Puff-Puff) with the finger, never past the edges of the bench.
    val moveBy by
        rememberUpdatedState<(Offset) -> Unit>({ delta ->
            val from = workspace.guidePin ?: geo.mascot
            workspace.guidePin =
                if (session.guideTucked) geo.clampBubble(from + delta)
                else geo.clampPin(from + delta)
        })
    val drag = Modifier.guideDrag(session) { moveBy(it) }
    val moveActions = guideMoveActions(workspace, geo)

    Layout(
        content = {
            GuideCard(
                session,
                ui,
                frame,
                review,
                { review = it },
                tuck.open,
                onTuck = tuckIn,
                resize = resize,
                dragModifier = drag.semantics { customActions = moveActions },
            )
            PuffBubble(
                pose = ui.pose,
                showMascot = session.puffPuffOn,
                unread = session.guideTucked && ui.step != seenStep,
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
            val topLeft = geo.cardTopLeft(workspace.guidePin)
            geo.mascot = topLeft + geo.mascotLocal
            val open = tuck.open.value
            if (open > SHOWN) placeCard(card, topLeft, geo, open)
            if (open < 1f - SHOWN) placeBubble(puff, geo, workspace.guidePin, open, tuck)
        }
    }
}

/**
 * The open card, drawn into Puff-Puff as it is tucked away: it shrinks towards Puff-Puff's spot in
 * its header and fades as it arrives. [open] is as in [TuckMotion.open].
 */
private fun Placeable.PlacementScope.placeCard(
    card: Placeable,
    topLeft: Offset,
    geo: GuideGeometry,
    open: Float,
) {
    card.placeWithLayer(topLeft.x.roundToInt(), topLeft.y.roundToInt()) {
        val scale = CARD_TUCKED_SCALE + (1f - CARD_TUCKED_SCALE) * open
        scaleX = scale
        scaleY = scale
        alpha = (open * CARD_FADE).coerceIn(0f, 1f)
        transformOrigin =
            TransformOrigin(geo.mascotLocal.x / card.width, geo.mascotLocal.y / card.height)
    }
}

/**
 * The tucked Puff-Puff, travelling between its own spot ([pin]) and its seat in the card's header
 * as the card goes in or comes out.
 */
private fun Placeable.PlacementScope.placeBubble(
    puff: Placeable,
    geo: GuideGeometry,
    pin: Offset?,
    open: Float,
    tuck: TuckMotion,
) {
    val progress = open.coerceIn(0f, 1f)
    val home = geo.clampBubble(pin ?: geo.mascot)
    val centre =
        Offset(
            home.x + (geo.mascot.x - home.x) * progress,
            home.y + (geo.mascot.y - home.y) * progress,
        )
    puff.placeWithLayer(
        (centre.x - puff.width / 2f).roundToInt(),
        (centre.y - puff.height / 2f).roundToInt(),
    ) {
        // Inside the card Puff-Puff is header-sized; tucked, a little bigger, with a swell as it
        // gulps.
        val scale =
            (1f - (1f - PUFF_IN_CARD / PUFF_TUCKED) * progress) *
                (1f + GULP_SWELL * tuck.gulp.value)
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Resizing the guide card from its corner grip: the card's top-left corner stays put and the
 * bottom-right follows the finger. The card never gets smaller than its minimum or bigger than the
 * [room] on the bench.
 */
@Composable
private fun guideResize(
    workspace: Workspace,
    geo: GuideGeometry,
    room: DpSize,
): ResizeHandlers {
    val density = LocalDensity.current
    fun currentSize() =
        workspace.guideSize
            ?: with(density) { DpSize(geo.cardSize.width.toDp(), geo.cardSize.height.toDp()) }
    fun fit(size: DpSize) =
        DpSize(
            size.width.coerceIn(minOf(GUIDE_MIN_WIDTH, room.width), room.width),
            size.height.coerceIn(minOf(GUIDE_MIN_HEIGHT, room.height), room.height),
        )
    val resizeBy by
        rememberUpdatedState<(Offset) -> Unit>({ delta ->
            if (workspace.guidePin == null) workspace.guidePin = geo.mascot
            val from = currentSize()
            val by = with(density) { DpSize(delta.x.toDp(), delta.y.toDp()) }
            workspace.sizeGuide(
                fit(DpSize(from.width + by.width, from.height + by.height)),
                save = false,
            )
        })
    return ResizeHandlers(
        onDrag = { resizeBy(it) },
        onStep = { bigger -> workspace.sizeGuide(fit(currentSize() * resizeStep(bigger))) },
        onEnd = { workspace.sizeGuide(workspace.guideSize) },
    )
}

/** Screen readers move the guide card to the top or the bottom of the bench in one step. */
@Composable
private fun guideMoveActions(
    workspace: Workspace,
    geo: GuideGeometry,
): List<CustomAccessibilityAction> {
    val moveTop = stringResource(Res.string.guide_move_top)
    val moveBottom = stringResource(Res.string.guide_move_bottom)
    return listOf(
        CustomAccessibilityAction(moveTop) {
            workspace.guidePin = geo.clampPin(Offset(geo.mascot.x, Float.NEGATIVE_INFINITY))
            true
        },
        CustomAccessibilityAction(moveBottom) {
            workspace.guidePin = geo.clampPin(Offset(geo.mascot.x, Float.POSITIVE_INFINITY))
            true
        },
    )
}

/**
 * Moves the guide by dragging its header or the tucked Puff-Puff, and brings it to the front. Let
 * go and it stays exactly where the finger left it: no snapping to an edge, no settle afterwards.
 */
private fun Modifier.guideDrag(session: LabSession, moveBy: (Offset) -> Unit): Modifier =
    bringsToFront {
        session.workspace.front = Panel.Guide
    }
    .pointerInput(session) {
        detectDragGestures(onDragEnd = session::panelMoved, onDragCancel = session::panelMoved) {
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
