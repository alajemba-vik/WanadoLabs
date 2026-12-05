package com.wanadolabs.ui.bench

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Motion
import kotlin.math.sin

/**
 * The workbench: draws the scene and turns touches into lab actions. It works for any field; the
 * field's renderer supplies the drawing and layout, and the LabSession carries out the actions.
 * Touches are handled in BenchGestures, and what is drawn over the parts in BenchOverlays.
 */
@Composable
fun BenchView(
    vm: LabSession,
    modifier: Modifier = Modifier,
    guideBottomReserved: Dp = 0.dp,
    sideGuideWidth: Dp = 0.dp,
    safe: PaddingValues = PaddingValues(0.dp),
    topReserved: Dp = 0.dp,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val drag = remember(vm) { DragState() }
    val dp = density.density
    val trayPx = with(density) { Dim.tray.toPx() }
    val sidePx = with(density) { TRAY_SIDE_WIDTH.toPx() }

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
    val insets = rememberUpdatedState(floatArrayOf(endPx, bottomPx, topPx, startPx, safeTopPx))
    // [home] gives the organiser where it starts, at its standard size: the camera frames the
    // experiment around that, once, so moving or resizing the organiser later never moves or
    // rescales the equipment.
    fun trayFor(size: Size, home: Boolean = false): Tray {
        val (end, bottom, top, start, safeTop) = insets.value
        val inner = Size(size.width - end, size.height - bottom)
        val dock =
            trayDockFor(
                ((inner.width - start).coerceAtLeast(0f) / dp).dp,
                ((inner.height - safeTop).coerceAtLeast(0f) / dp).dp,
            )
        val side = dock != TrayDock.Bottom
        // A bigger organiser is the same organiser drawn at a larger scale: deeper, with wider
        // drawers and bigger parts.
        val scale = if (home) 1f else vm.trayScale
        return Tray(
            inner,
            dock,
            (if (side) sidePx else trayPx) * scale,
            dp * scale,
            lead = top,
            inset = start,
            hardware = vm.field.id == HardwareField.ID,
            at = if (home) null else vm.trayAt,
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
        homes(vm).isNotEmpty(),
    ) {
        if (canvasSize.width == 0) return@LaunchedEffect
        val tray =
            trayFor(Size(canvasSize.width.toFloat(), canvasSize.height.toFloat()), home = true)
        val work = if (homes(vm).isNotEmpty()) tray.work else tray.size
        val guideSpace =
            (guideBottomReserved.value * dp).coerceIn(
                0f,
                (work.height - topPx - 64 * dp).coerceAtLeast(0f),
            )
        // The guide's column (sideways on a phone, or the panel on a desktop) is kept clear of the
        // framed work.
        val sideInset = sideGuideWidth.value * dp
        vm.setViewport(
            (work.width - sideInset - startPx).coerceAtLeast(0f),
            (work.height - guideSpace - topPx).coerceAtLeast(0f),
            16 * dp,
            sideInset + startPx,
            topPx,
        )
    }
    Canvas(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { canvasSize = it }
            .benchWheel(vm, drag, { trayFor(it) }, dp)
            .benchGestures(vm, drag, { trayFor(it) }, dp, haptics)
    ) {
        vm.frame // redraw every frame
        val ctx = RenderCtx(vm.runner.facts, vm.images, vm.time, measurer, vm.lab.hideValues, dp)
        drawBench(vm, drag, trayFor(size), ctx, tagTop = topPx + 4 * dp)
    }
}

/** The mat's grid, the board and, when a lab reveals them, the joined sockets. */
internal fun DrawScope.drawBenchBase(vm: LabSession, camera: Camera, ctx: RenderCtx) {
    val scene = vm.runner.scene
    drawMatGrid(camera)
    with(vm.renderer) {
        drawWorkspace(camera, scene, ctx)
        if (vm.showNets) drawConnections(camera, scene, ctx)
    }
}

/** One frame of the bench, back to front. Name tags stay below [tagTop]. */
private fun DrawScope.drawBench(
    vm: LabSession,
    drag: DragState,
    tray: Tray,
    ctx: RenderCtx,
    tagTop: Float,
) {
    val cam = vm.camera
    val dp = ctx.density
    val all = buildViews(vm, tray, dp, drag)
    // Tell the lab where the selected part is on screen, for its spotlight.
    vm.selectedScreenRect = selectedRect(vm, all)
    val still = Motion.reduced
    val pulse = if (still) .55f else .55f + .4f * sin(vm.time * 4f)
    val target =
        vm.runner.currentStep
            ?.pointAt
            ?.takeIf { it.isNotEmpty() && !vm.runner.completed }
            ?.takeIf { vm.field.socketPos(vm.runner.scene.workspace, it) != null }

    drawBenchBase(vm, cam, ctx)
    with(vm.renderer) {
        vm.lab.card?.let { drawCard(it, cam.toPx(cardRect), vm.pickHighlight, ctx) }
        vm.runner.currentStep
            ?.chip
            ?.takeIf { it.isNotEmpty() }
            ?.let { drawChip(it, cam.toPx(chipPos), 4f * cam.scale, ctx) }
    }

    val held = drag.grab.partForPlacement().takeIf { drag.moved && !drag.trayScrolling }
    val placed = all.filter { !it.inTray && it.part !== held }
    // Scene order records when a part was added; it is not a physical z-index. Rendering by a
    // field-defined layer keeps leads behind the things plugged into the same board holes.
    val layered = placed.sortedBy { vm.renderer.partRenderLayer(it.part) }
    with(vm.renderer) {
        for (view in layered) drawPart(view.part, view.pins, view.s, cam, ctx)
        for (view in placed) drawEffects(view.part, view.pins, view.s, ctx)
    }

    drawFlashes(vm)
    drawSelection(vm, all, dp)
    if (!still) drawSmoke(vm)
    if (vm.namesOn) drawNameTags(vm, placed, ctx, tagTop)
    drawPartsRack(vm, all.filter { it.inTray && it.part !== held }, tray, drag, ctx)

    // The part in the hand is drawn last, lifted, with a magnifier above the finger on touch
    // screens.
    all.firstOrNull { held != null && it.part === held }
        ?.let { view ->
            with(vm.renderer) { drawPart(view.part, view.pins, view.s, cam, ctx) }
            if (drag.touch && drag.moved) drawMagnifier(vm, drag, view, layered, target, pulse, ctx)
        }

    drawSocketGuidance(vm, cam, target, drag.candidatePins, pulse, dp)
    drawPlacementSnap(vm, drag.snap, dp, still)
}

/** Where the selected part, or the whole board, is on screen; null when nothing is selected. */
private fun selectedRect(vm: LabSession, views: List<PartView>): Rect? =
    when (val id = vm.selected) {
        null -> null
        BOARD_SELECTION -> vm.camera.toPx(vm.renderer.workspaceBounds)
        else -> views.firstOrNull { it.part.id == id && !it.inTray }?.bounds
    }
