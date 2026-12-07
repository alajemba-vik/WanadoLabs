package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import com.wanadolabs.ui.screens.lab.GUIDE_MARGIN
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.screens.lab.Panel
import com.wanadolabs.ui.screens.lab.Workspace
import com.wanadolabs.ui.screens.lab.puffPuffOn
import com.wanadolabs.ui.screens.lab.tuckGuide
import com.wanadolabs.ui.screens.lab.untuckGuide
import com.wanadolabs.ui.theme.Dim
import kotlin.math.max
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
    onCardHeight: (Dp) -> Unit = {},
) {
    var review by remember(session) { mutableStateOf<Int?>(null) }
    // Which step was showing when the card was tucked away, so Puff-Puff can show a dot for
    // anything new; null while it has not been tucked.
    var seenStep by remember(session) { mutableStateOf(if (session.guideTucked) ui.step else null) }
    val tuck = remember(session) { TuckMotion(session.guideTucked) }
    val geometry = remember(session) { GuideGeometry() }
    val scope = rememberCoroutineScope()
    if (!visible) return

    val workspace = session.workspace
    val density = LocalDensity.current
    val px = { length: Dp -> with(density) { length.toPx() } }
    val margin = px(GUIDE_MARGIN)
    // The card may go anywhere below the top bar, over the organiser or the reading if the
    // learner wants it there.
    val bounds =
        Rect(
            margin,
            margin,
            (px(maxWidth) - margin).coerceAtLeast(margin),
            (px(maxHeight) - margin).coerceAtLeast(margin),
        )
    // On a wide screen the whole card is drawn bigger, text and answers included, like the rack
    // and the reading: it gets a denser LocalDensity, so its own dp are [chrome] times larger.
    val chrome = puffChrome()
    val mascotInCard =
        Offset(
            px(HEADER_START + PUFF_IN_CARD / 2) * chrome,
            px(HEADER_TOP + HANDLE_STRIP + Dim.touch / 2) * chrome,
        )
    val bubbleRadius = px(PUFF_DISC * chrome) / 2f
    val lift = px(homeLift)
    geometry.update(bounds, mascotInCard, bubbleRadius, lift)
    val roomWidth = with(density) { bounds.width.coerceAtLeast(0f).toDp() }
    val roomHeight = with(density) { bounds.height.coerceAtLeast(0f).toDp() }
    // A size the learner chose wins over the screen's default, as long as the card still fits on
    // the bench.
    val chosen = workspace.guideSize
    val fixedHeight = chosen?.height?.let { minOf(it, roomHeight) }
    val outer =
        GuideFrame(
            width = minOf(chosen?.width ?: maxCardWidth, roomWidth),
            cardMax =
                fixedHeight
                    ?: guideCardMax(
                        maxCardHeight,
                        roomHeight,
                        homeLift,
                        question = ui.options.isNotEmpty(),
                    ),
            fixedHeight = fixedHeight,
        )
    // The same frame in the card's own, bigger dp.
    val frame =
        GuideFrame(outer.width / chrome, outer.cardMax / chrome, outer.fixedHeight?.div(chrome))
    val cardDensity = Density(density.density * chrome, density.fontScale)
    val resize = guideResize(workspace, geometry, DpSize(roomWidth, roomHeight))

    val tuckIn: () -> Unit = {
        workspace.guidePin = geometry.mascotCentre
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
                workspace.guidePin = geometry.mascotCentre
                workspace.save()
            }
        }
    }
    // Moves the card (or the tucked Puff-Puff) with the finger, never past the edges of the bench.
    val moveBy by
        rememberUpdatedState<(Offset) -> Unit>({ delta ->
            val from = workspace.guidePin ?: geometry.mascotCentre
            workspace.guidePin =
                if (session.guideTucked) geometry.clampBubble(from + delta)
                else geometry.clampPin(from + delta)
        })
    val drag = Modifier.guideDrag(session) { moveBy(it) }
    val moveActions = guideMoveActions(workspace, geometry)

    Layout(
        content = {
            CompositionLocalProvider(LocalDensity provides cardDensity) {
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
            }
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
        geometry.update(bounds, mascotInCard, bubbleRadius, lift)
        val cardWidth = outer.width.roundToPx()
        val card =
            measurables[0].measure(
                Constraints(
                    minWidth = cardWidth,
                    maxWidth = cardWidth,
                    maxHeight = outer.cardMax.roundToPx(),
                )
            )
        val puff = measurables[1].measure(Constraints())
        onCardHeight(card.height.toDp())
        layout(constraints.maxWidth, constraints.maxHeight) {
            geometry.cardSize = Size(card.width.toFloat(), card.height.toFloat())
            val topLeft = geometry.cardTopLeft(workspace.guidePin)
            geometry.mascotCentre = topLeft + geometry.mascotInCard
            val open = tuck.open.value
            if (open > SHOWN) placeCard(card, topLeft, geometry, open)
            if (open < 1f - SHOWN) placeBubble(puff, geometry, workspace.guidePin, open, tuck)
        }
    }
}

/**
 * The most the guide card may grow to in [room], the bench's height inside its margins. It never
 * runs past the top of the organiser's home ([homeLift]), even when the organiser is enlarged or
 * the room is short: the card's content scrolls instead. A question may use all the height above
 * the organiser, so its answers show without scrolling inside the card; the card is still only as
 * tall as what it holds. Other steps keep the screen's default ([layoutMax]) where it is smaller.
 * On a bench too short for even [GUIDE_FLOOR] above the organiser, the card keeps that much.
 */
internal fun guideCardMax(layoutMax: Dp, room: Dp, homeLift: Dp, question: Boolean): Dp {
    val above = (room - homeLift).coerceAtLeast(minOf(room, GUIDE_FLOOR))
    return if (question) above else minOf(layoutMax, above)
}

/** The least height the card keeps, enough for its header and footer. */
internal val GUIDE_FLOOR = Dim.touch * 3

/**
 * The geometry the guide's layout and its gestures share. Plain fields: it is written during
 * layout.
 */
internal class GuideGeometry {
    var bounds = Rect.Zero
    var cardSize = Size.Zero
    /** Where Puff-Puff sits inside the open card, from its top-left corner. */
    var mascotInCard = Offset.Zero
    /** Puff-Puff's centre this frame, in the overlay. */
    var mascotCentre = Offset.Zero
    var bubbleRadius = 0f
    /** How far above the bottom the card's home sits, clear of the organiser's home. */
    var homeLift = 0f

    fun update(
        bounds: Rect,
        mascotInCard: Offset,
        bubbleRadius: Float,
        homeLift: Float,
    ) {
        this.bounds = bounds
        this.mascotInCard = mascotInCard
        this.bubbleRadius = bubbleRadius
        this.homeLift = homeLift
    }

    fun cardTopLeft(pin: Offset?): Offset {
        // The top of the organiser at home, along the bottom; the card keeps above it unless the
        // learner put the card on it.
        val floor = bounds.bottom - homeLift
        val raw =
            when {
                pin == null -> Offset(bounds.left, floor - cardSize.height)
                // A card above the organiser grows upwards when its step says more, not down over
                // the parts.
                homeLift > 0f && (pin - mascotInCard).y < floor ->
                    (pin - mascotInCard).let { Offset(it.x, minOf(it.y, floor - cardSize.height)) }
                else -> pin - mascotInCard
            }
        return Offset(
            raw.x.coerceIn(bounds.left, max(bounds.left, bounds.right - cardSize.width)),
            raw.y.coerceIn(bounds.top, max(bounds.top, bounds.bottom - cardSize.height)),
        )
    }

    fun clampPin(pin: Offset) = cardTopLeft(pin) + mascotInCard

    fun clampBubble(centre: Offset) =
        Offset(
            centre.x.coerceIn(
                bounds.left + bubbleRadius,
                max(bounds.left + bubbleRadius, bounds.right - bubbleRadius),
            ),
            centre.y.coerceIn(
                bounds.top + bubbleRadius,
                max(bounds.top + bubbleRadius, bounds.bottom - bubbleRadius),
            ),
        )
}

/**
 * The open card, drawn into Puff-Puff as it is tucked away: it shrinks towards Puff-Puff's spot in
 * its header and fades as it arrives. [open] is as in [TuckMotion.open].
 */
private fun Placeable.PlacementScope.placeCard(
    card: Placeable,
    topLeft: Offset,
    geometry: GuideGeometry,
    open: Float,
) {
    card.placeWithLayer(topLeft.x.roundToInt(), topLeft.y.roundToInt()) {
        val scale = CARD_TUCKED_SCALE + (1f - CARD_TUCKED_SCALE) * open
        scaleX = scale
        scaleY = scale
        alpha = (open * CARD_FADE).coerceIn(0f, 1f)
        transformOrigin =
            TransformOrigin(
                geometry.mascotInCard.x / card.width,
                geometry.mascotInCard.y / card.height,
            )
    }
}

/**
 * The tucked Puff-Puff, travelling between its own spot ([pin]) and its seat in the card's header
 * as the card goes in or comes out.
 */
private fun Placeable.PlacementScope.placeBubble(
    puff: Placeable,
    geometry: GuideGeometry,
    pin: Offset?,
    open: Float,
    tuck: TuckMotion,
) {
    val progress = open.coerceIn(0f, 1f)
    val home = geometry.clampBubble(pin ?: geometry.mascotCentre)
    val centre =
        Offset(
            home.x + (geometry.mascotCentre.x - home.x) * progress,
            home.y + (geometry.mascotCentre.y - home.y) * progress,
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
    geometry: GuideGeometry,
    room: DpSize,
): ResizeHandlers {
    val density = LocalDensity.current
    fun currentSize() =
        workspace.guideSize
            ?: with(density) {
                DpSize(geometry.cardSize.width.toDp(), geometry.cardSize.height.toDp())
            }
    fun fit(size: DpSize) =
        DpSize(
            size.width.coerceIn(minOf(GUIDE_MIN_WIDTH, room.width), room.width),
            size.height.coerceIn(minOf(GUIDE_MIN_HEIGHT, room.height), room.height),
        )
    val resizeBy by
        rememberUpdatedState<(Offset) -> Unit>({ delta ->
            if (workspace.guidePin == null) workspace.guidePin = geometry.mascotCentre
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
    geometry: GuideGeometry,
): List<CustomAccessibilityAction> {
    val moveTop = stringResource(Res.string.guide_move_top)
    val moveBottom = stringResource(Res.string.guide_move_bottom)
    return listOf(
        CustomAccessibilityAction(moveTop) {
            workspace.guidePin =
                geometry.clampPin(Offset(geometry.mascotCentre.x, Float.NEGATIVE_INFINITY))
            true
        },
        CustomAccessibilityAction(moveBottom) {
            workspace.guidePin =
                geometry.clampPin(Offset(geometry.mascotCentre.x, Float.POSITIVE_INFINITY))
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
