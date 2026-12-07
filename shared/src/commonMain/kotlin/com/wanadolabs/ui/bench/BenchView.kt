package com.wanadolabs.ui.bench

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.lab.targetsOf
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.nudgeSelected
import com.wanadolabs.ui.screens.lab.pickHighlight
import com.wanadolabs.ui.screens.lab.setViewport
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Motion
import kotlin.math.sin

/**
 * However much the guide takes at the bottom, this much height (dp) is left to frame the work in.
 */
private const val MIN_FRAMED_HEIGHT = 64f

/** The margin (dp) the camera keeps round the framed work. */
private const val FRAME_PAD = 16f

/** How far (dp) name tags stay below the area reserved at the top. */
private const val TAG_GAP = 4f

/**
 * The bench's safe area in pixels: [start], [end] and [bottom] insets, [top] (the safe area or the
 * height reserved for the lab's top bar, whichever is more) and [safeTop], the safe area alone.
 */
private class BenchInsets(
    val start: Float,
    val end: Float,
    val bottom: Float,
    val top: Float,
    val safeTop: Float,
)

/**
 * The workbench: draws the scene and turns touches into lab actions. It works for any field; the
 * field's renderer supplies the drawing and layout, and the LabSession carries out the actions.
 * Touches are handled in BenchGestures, and what is drawn over the parts in BenchOverlays.
 */
@Composable
fun BenchView(
    session: LabSession,
    modifier: Modifier = Modifier,
    guideBottomReserved: Dp = 0.dp,
    sideGuideWidth: Dp = 0.dp,
    safe: PaddingValues = PaddingValues(0.dp),
    topReserved: Dp = 0.dp,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val drag = remember(session) { DragState() }
    // The bench takes the keyboard (Ctrl or Cmd+Z undoes the last move) from the start, and again
    // whenever it is pressed.
    val keys = remember { FocusRequester() }
    LaunchedEffect(session) { runCatching { keys.requestFocus() } }
    val dp = density.density
    val chrome = if (LocalExpanded.current) Dim.LAB_CHROME_WIDE else 1f
    val trayPx = with(density) { Dim.tray.toPx() } * chrome
    val sidePx = with(density) { TRAY_SIDE_WIDTH.toPx() } * chrome

    // The bench fills the whole screen so parts can be dragged right to its edges, under the notch
    // and home indicator. Only the rack and the camera's framing stay inside the safe area.
    val startPx = with(density) { safe.calculateStartPadding(LayoutDirection.Ltr).toPx() }
    val endPx = with(density) { safe.calculateEndPadding(LayoutDirection.Ltr).toPx() }
    val bottomPx = with(density) { safe.calculateBottomPadding().toPx() }
    val safeTopPx = with(density) { safe.calculateTopPadding().toPx() }
    val topPx = with(density) { maxOf(topReserved, safe.calculateTopPadding()).toPx() }
    // The touch handlers live as long as the lab, so they read the insets through this, not the
    // values from the first frame: a stale top inset put the rack's touch targets far from where it
    // is drawn.
    val insets = rememberUpdatedState(BenchInsets(startPx, endPx, bottomPx, topPx, safeTopPx))
    // [home] gives the organiser where it starts, at its standard size: the camera frames the
    // experiment around that, once, so moving or resizing the organiser later never moves or
    // rescales the equipment.
    fun trayFor(size: Size, home: Boolean = false): Tray {
        val inset = insets.value
        val inner = Size(size.width - inset.end, size.height - inset.bottom)
        val dock =
            trayDockFor(
                ((inner.width - inset.start).coerceAtLeast(0f) / dp).dp,
                ((inner.height - inset.safeTop).coerceAtLeast(0f) / dp).dp,
            )
        val side = dock != TrayDock.Bottom
        // A bigger organiser is the same organiser drawn at a larger scale: deeper, with wider
        // drawers and bigger parts.
        val scale = if (home) 1f else session.trayScale
        return Tray(
            inner,
            dock,
            (if (side) sidePx else trayPx) * scale,
            dp * scale,
            lead = inset.top,
            inset = inset.start,
            style = session.renderer.rackStyle,
            at = if (home) null else session.trayAt,
        )
    }

    // Re-frame when the reserved top area or insets change, not only when the canvas is resized.
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(
        canvasSize,
        topPx,
        startPx,
        endPx,
        bottomPx,
        guideBottomReserved,
        sideGuideWidth,
        hasPartsStorage(session),
    ) {
        if (canvasSize.width == 0) return@LaunchedEffect
        val tray =
            trayFor(Size(canvasSize.width.toFloat(), canvasSize.height.toFloat()), home = true)
        val work = if (hasPartsStorage(session)) tray.work else tray.size
        val guideSpace =
            (guideBottomReserved.value * dp).coerceIn(
                0f,
                (work.height - topPx - MIN_FRAMED_HEIGHT * dp).coerceAtLeast(0f),
            )
        // The guide's column (sideways on a phone, or the panel on a desktop) is kept clear of the
        // framed work.
        val sideInset = sideGuideWidth.value * dp
        session.setViewport(
            (work.width - sideInset - startPx).coerceAtLeast(0f),
            (work.height - guideSpace - topPx).coerceAtLeast(0f),
            FRAME_PAD * dp,
            sideInset + startPx,
            topPx,
        )
    }
    Canvas(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { canvasSize = it }
            .onGloballyPositioned { session.bench.benchInRoot = it.positionInRoot() }
            .benchWheel(session, drag, { trayFor(it) }, dp)
            .benchKeys(session, keys)
            .benchGestures(session, drag, { trayFor(it) }, dp, haptics)
    ) {
        session.frame // redraw every frame
        val ctx =
            RenderCtx(
                session.runner.facts,
                session.images,
                session.time,
                measurer,
                session.lab.hideValues,
                dp,
            )
        drawBench(session, drag, trayFor(size), ctx, tagTop = topPx + TAG_GAP * dp)
    }
}

/** Keyboard nudges of a selected dial: Shift for the finest step. */
private const val FINE_STEPS = 4

/**
 * Ctrl+Z (Cmd+Z on a Mac) takes the last move on the bench back; the arrow and plus/minus keys turn
 * a selected dial in fine steps.
 */
private fun Modifier.benchKeys(session: LabSession, keys: FocusRequester): Modifier =
    focusRequester(keys)
        .onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val command = event.isCtrlPressed || event.isMetaPressed
            val fine = if (event.isShiftPressed) 1 else FINE_STEPS
            when {
                command && event.key == Key.Z && !event.isShiftPressed -> {
                    session.undo()
                    true
                }
                // A selected dial turns in fine steps, for a reading that has to be exact.
                event.key == Key.DirectionRight ||
                    event.key == Key.Plus ||
                    event.key == Key.Equals -> session.nudgeSelected(fine)
                event.key == Key.DirectionLeft || event.key == Key.Minus ->
                    session.nudgeSelected(-fine)
                else -> false
            }
        }
        .focusable()
        .pointerInput(keys) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                runCatching { keys.requestFocus() }
            }
        }

/** The mat's grid, the board and, when a lab reveals them, the joined sockets. */
internal fun DrawScope.drawBenchBase(session: LabSession, camera: Camera, ctx: RenderCtx) {
    val scene = session.runner.scene
    drawMatGrid(camera)
    with(session.renderer) {
        drawWorkspace(camera, scene, ctx)
        if (session.showNets) drawConnections(camera, scene, ctx)
    }
}

/** One frame of the bench, back to front. Name tags stay below [tagTop]. */
private fun DrawScope.drawBench(
    session: LabSession,
    drag: DragState,
    tray: Tray,
    ctx: RenderCtx,
    tagTop: Float,
) {
    val cam = session.camera
    val dp = ctx.density
    val all = buildViews(session, tray, dp, drag)
    // Tell the lab where the selected part is on screen, for its spotlight.
    session.bench.selectedScreenRect = selectedRect(session, all)
    val still = Motion.reduced
    val pulse = if (still) .55f else .55f + .4f * sin(session.time * 4f)
    val targets =
        session.runner.currentStep
            ?.takeIf { !session.runner.completed }
            ?.let { session.field.targetsOf(it, session.runner.scene) }
            .orEmpty()
            .filter { session.field.socketPos(session.runner.scene.workspace, it) != null }

    drawBenchBase(session, cam, ctx)
    with(session.renderer) {
        session.lab.card?.let { drawCard(it, cam.toPx(cardRect), session.pickHighlight, ctx) }
        session.runner.currentStep
            ?.chip
            ?.takeIf { it.isNotEmpty() }
            ?.let { drawChip(it, cam.toPx(chipPos), 4f * cam.scale, ctx) }
    }

    val held = drag.grab.partForPlacement().takeIf { drag.moved && !drag.trayScrolling }
    val placed = all.filter { !it.inTray && it.part !== held }
    // Parts lie in the order the learner last moved them, within the field's fixed layers; touches
    // take them in the reverse order, so what is drawn on top is what a press picks up.
    val layered = session.stack.order(placed, session.renderer) { it.part }
    with(session.renderer) {
        for (view in layered) drawPart(view.part, view.pins, view.pxPerMm, cam, false, ctx)
        for (view in placed) drawEffects(view.part, view.pins, view.pxPerMm, ctx)
    }

    drawFlashes(session)
    drawSelection(session, all, dp)
    if (!still) drawSmoke(session)
    if (session.namesOn) drawNameTags(session, placed, ctx, tagTop)
    drawPartsRack(session, all.filter { it.inTray && it.part !== held }, tray, drag, ctx)

    // The part in the hand is drawn last, lifted, with a magnifier above the finger on touch
    // screens.
    all.firstOrNull { held != null && it.part === held }
        ?.let { view ->
            with(session.renderer) { drawPart(view.part, view.pins, view.pxPerMm, cam, false, ctx) }
            if (drag.touch && drag.moved)
                drawMagnifier(session, drag, view, layered, targets, pulse, ctx)
        }

    drawSocketGuidance(session, cam, targets, drag.candidatePins, pulse, dp)
    drawPlacementSnap(session, drag.snap, dp, still)
}

/** Where the selected part, or the whole board, is on screen; null when nothing is selected. */
private fun selectedRect(session: LabSession, views: List<PartView>): Rect? =
    when (val id = session.selected) {
        null -> null
        BOARD_SELECTION -> session.camera.toPx(session.renderer.workspaceBounds)
        else -> views.firstOrNull { it.part.id == id && !it.inTray }?.bounds
    }
