package com.wanadolabs.ui.bench

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import kotlin.math.max
import kotlin.math.sin

/**
 * The workbench: draws the scene and turns touches into lab actions. It works for any field; the
 * field's renderer supplies the drawing and layout, and the LabSession carries out the actions.
 */
@Composable
fun BenchView(
    vm: LabSession,
    modifier: Modifier = Modifier,
    guideBottomReserved: Dp = 0.dp,
    sideGuideWidth: Dp = 0.dp,
    safe: androidx.compose.foundation.layout.PaddingValues =
        androidx.compose.foundation.layout.PaddingValues(0.dp),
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
    // and
    // home indicator. Only the rack and the camera's framing stay inside the safe area.
    val startPx =
        with(density) {
            safe.calculateStartPadding(androidx.compose.ui.unit.LayoutDirection.Ltr).toPx()
        }
    val endPx =
        with(density) {
            safe.calculateEndPadding(androidx.compose.ui.unit.LayoutDirection.Ltr).toPx()
        }
    val bottomPx = with(density) { safe.calculateBottomPadding().toPx() }
    val safeTopPx = with(density) { safe.calculateTopPadding().toPx() }
    val topPx = with(density) { maxOf(topReserved, safe.calculateTopPadding()).toPx() }
    // The touch handler below lives as long as the lab, so it reads the insets through this, not
    // the
    // values from the first frame: a stale top inset put the rack's touch targets far from where it
    // is drawn.
    val insets =
        androidx.compose.runtime.rememberUpdatedState(
            floatArrayOf(endPx, bottomPx, topPx, startPx, safeTopPx)
        )
    // [home] gives the organiser where it starts, at its standard size: the camera frames the
    // experiment around
    // that, once, so moving or resizing the organiser later never moves or rescales the equipment.
    fun tray(size: Size, home: Boolean = false): Tray {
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
        val k = if (home) 1f else vm.trayScale
        return Tray(
            inner,
            dock,
            (if (side) sidePx else trayPx) * k,
            dp * k,
            lead = top,
            inset = start,
            hardware = vm.field.id == "hardware",
            at = if (home) null else vm.trayAt,
        )
    }
    fun trayCount() = homes(vm).size
    fun views(size: Size): List<PartView> = buildViews(vm, tray(size), dp, drag)

    fun commit(grab: Grab, socket: String) {
        val snap = commitPlacement(vm, grab, socket) ?: return
        drag.snap = snap
        drag.placement = null
        if (vm.selected != null) vm.select(null)
        if (vm.hapticsOn && !vm.ui.completed)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    // Re-frame when the reserved top area or insets change, not only when the canvas is resized.
    var canvasSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    androidx.compose.runtime.LaunchedEffect(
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
        val t = tray(Size(canvasSize.width.toFloat(), canvasSize.height.toFloat()), home = true)
        val hasRack = homes(vm).isNotEmpty()
        val work = if (hasRack) t.work else t.size
        val guideSpace =
            (guideBottomReserved.value * dp).coerceIn(
                0f,
                (work.height - topPx - 64 * dp).coerceAtLeast(0f),
            )
        // The guide's column (sideways on a phone, or the panel on a desktop) is kept clear of the
        // framed work.
        val sideInset = sideGuideWidth.value * dp
        val startInset = startPx
        vm.setViewport(
            (work.width - sideInset - startInset).coerceAtLeast(0f),
            (work.height - guideSpace - topPx).coerceAtLeast(0f),
            16 * dp,
            sideInset + startInset,
            topPx,
        )
    }
    Canvas(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { canvasSize = it }
            // Mouse wheel and trackpad pinch (which browsers report as a wheel) zoom around the
            // pointer.
            .pointerInput(vm) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type != PointerEventType.Scroll) continue
                        // Arranging the workspace leaves the camera exactly where it is.
                        if (vm.arranging) continue
                        val change = event.changes.firstOrNull() ?: continue
                        val dy = change.scrollDelta.y
                        val dx = change.scrollDelta.x
                        val storage = tray(Size(size.width.toFloat(), size.height.toFloat()))
                        val count = trayCount()
                        if (storage.contains(change.position, count)) {
                            val delta = if (storage.side || dx == 0f) dy else dx
                            if (delta.isFinite()) {
                                drag.trayScroll =
                                    (drag.trayScroll + delta.coerceIn(-10f, 10f) * 18 * dp)
                                        .coerceIn(0f, storage.maxScroll(count))
                                change.consume()
                            }
                        } else if (dy != 0f && dy.isFinite()) {
                            vm.camera.zoomBy(
                                kotlin.math.exp(-dy.coerceIn(-10f, 10f) * 0.12f),
                                change.position,
                            )
                            change.consume()
                        }
                    }
                }
            }
            .pointerInput(vm) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val size = Size(this.size.width.toFloat(), this.size.height.toFloat())
                    val t = tray(size)
                    drag.touch = down.type == PointerType.Touch
                    drag.pos = down.position
                    drag.moved = false
                    drag.candidate = null
                    drag.candidatePins = emptyList()
                    drag.trayScrolling = false
                    val downHomes = homes(vm)
                    val inStorage = t.contains(down.position, downHomes.size)
                    val home =
                        if (inStorage)
                            downHomes.getOrNull(
                                t.slotAt(down.position, downHomes.size, drag.trayScroll)
                            )
                        else null
                    // Resizing belongs to Arrange workspace. Moving works in both modes: by the
                    // handle while learning,
                    // and anywhere on the organiser while arranging, when its parts cannot be
                    // picked up.
                    val arranging = vm.arranging
                    val resizing = arranging && t.onCorner(down.position, downHomes.size)
                    val carrying =
                        !resizing &&
                            downHomes.isNotEmpty() &&
                            (t.onGrip(down.position, downHomes.size) ||
                                arranging && t.contains(down.position, downHomes.size))
                    drag.grab =
                        if (resizing) Grab.TrayResize
                        else if (carrying) Grab.TrayMove
                        else if (arranging) null
                        else
                            hit(
                                vm,
                                views(size).filter { v ->
                                    if (inStorage)
                                        v.inTray &&
                                            v.part === home &&
                                            t.rackBounds(downHomes.size).overlaps(v.bounds)
                                    else !v.inTray
                                },
                                down.position,
                                dp,
                            )
                    if (carrying) {
                        drag.trayAtDown = t.rackOrigin(downHomes.size)
                        vm.workspace.front = com.wanadolabs.ui.screens.lab.Panel.Tray
                    }
                    if (resizing) {
                        drag.scaleAtDown = vm.trayScale
                        vm.workspace.front = com.wanadolabs.ui.screens.lab.Panel.Tray
                    }
                    if (drag.grab is Grab.Pan && t.contains(down.position, trayCount()))
                        drag.grab = Grab.TrayPan
                    if (arranging && drag.grab == null) {
                        // The experiment is set aside while arranging: a touch on the bench does
                        // nothing at all.
                        do {
                            val e = awaitPointerEvent()
                            e.changes.forEach { it.consume() }
                        } while (e.changes.any { it.pressed })
                        return@awaitEachGesture
                    }
                    drag.trayScrollAtDown = drag.trayScroll
                    (drag.grab as? Grab.Press)?.let { vm.act(it.part.id, ActionKind.PRESS, 1.0) }
                    var multi = false
                    var last = down.position
                    var lifted: Pair<Grab.Pin, String>? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            multi = true
                            vm.camera.zoomBy(event.calculateZoom(), event.calculateCentroid())
                            vm.camera.panBy(event.calculatePan())
                        } else if (!multi) {
                            val pos = pressed.first().position
                            if (!drag.moved && (pos - down.position).getDistance() > 8 * dp) {
                                drag.moved = true
                                val lead = drag.grab as? Grab.Pin
                                val socket = lead?.part?.pins?.get(lead.pin)
                                if (
                                    lead != null &&
                                        !lead.fromTray &&
                                        socket != null &&
                                        vm.setPin(lead.part.id, lead.pin, null)
                                ) {
                                    lifted = lead to socket
                                }
                            }
                            if (drag.moved) {
                                drag.pos = pos
                                when (val g = drag.grab) {
                                    is Grab.Whole -> {
                                        if (
                                            g.fromTray &&
                                                (drag.trayScrolling ||
                                                    t.isScroll(pos, down.position, trayCount()))
                                        ) {
                                            drag.trayScrolling = true
                                            drag.trayScroll =
                                                t.scrolled(
                                                    drag.trayScrollAtDown,
                                                    pos,
                                                    down.position,
                                                    trayCount(),
                                                )
                                            last = pos
                                            continue
                                        }
                                        val near =
                                            nearestSocket(vm, pos + g.anchorOffset, 22 * dp) {
                                                vm.runner.fit(g.part.id, it) != null
                                            }
                                        drag.candidate = near
                                        drag.candidatePins =
                                            near?.let { vm.runner.fit(g.part.id, it)?.values }
                                                ?: emptyList()
                                    }
                                    is Grab.Pin -> {
                                        if (
                                            g.fromTray &&
                                                (drag.trayScrolling ||
                                                    t.isScroll(pos, down.position, trayCount()))
                                        ) {
                                            drag.trayScrolling = true
                                            drag.trayScroll =
                                                t.scrolled(
                                                    drag.trayScrollAtDown,
                                                    pos,
                                                    down.position,
                                                    trayCount(),
                                                )
                                            last = pos
                                            continue
                                        }
                                        val near =
                                            nearestSocket(
                                                vm,
                                                pos,
                                                24 * dp,
                                                extra =
                                                    if (g.pin == "cap") listOf("BAT")
                                                    else emptyList(),
                                            ) {
                                                vm.runner.canSetPin(g.part.id, g.pin, it)
                                            }
                                        drag.candidate = near
                                        drag.candidatePins = listOfNotNull(near)
                                    }
                                    is Grab.Turn ->
                                        vm.act(
                                            g.part.id,
                                            ActionKind.TURN,
                                            (g.start + (pos.x - down.position.x) / (150 * dp))
                                                .coerceIn(0.0, 1.0),
                                        )
                                    is Grab.Pan,
                                    null -> vm.camera.panBy(pos - last)
                                    Grab.TrayPan ->
                                        drag.trayScroll =
                                            t.scrolled(
                                                drag.trayScrollAtDown,
                                                pos,
                                                down.position,
                                                trayCount(),
                                            )
                                    Grab.TrayResize -> {
                                        val base = t.thickness / vm.trayScale * drag.scaleAtDown
                                        vm.scaleTray(
                                            drag.scaleAtDown * (base + t.grow(down.position, pos)) /
                                                base,
                                            save = false,
                                        )
                                    }
                                    // The organiser follows the finger anywhere on the bench, kept
                                    // whole and below the top bar.
                                    Grab.TrayMove ->
                                        vm.trayAt =
                                            t.clamp(
                                                drag.trayAtDown + (pos - down.position),
                                                trayCount(),
                                            )
                                    else -> {}
                                }
                            }
                            last = pos
                        }
                        event.changes.forEach { it.consume() }
                    }
                    val g = drag.grab
                    if (g === Grab.TrayResize) {
                        vm.scaleTray(vm.trayScale)
                        drag.grab = null
                        drag.moved = false
                        return@awaitEachGesture
                    }
                    if (g === Grab.TrayMove) {
                        if (drag.moved) vm.panelMoved()
                        drag.grab = null
                        drag.moved = false
                        return@awaitEachGesture
                    }
                    (g as? Grab.Press)?.let { vm.act(it.part.id, ActionKind.PRESS, 0.0) }
                    if (multi) {
                        lifted?.let { (lead, socket) -> vm.setPin(lead.part.id, lead.pin, socket) }
                    } else {
                        if (!drag.moved) {
                            val armed = drag.currentPlacement(vm)
                            val sameLead =
                                armed is Grab.Pin &&
                                    g is Grab.Pin &&
                                    armed.part === g.part &&
                                    armed.pin == g.pin
                            // A probe can land beside an existing lead, even when that lead's hit
                            // target is wider than the hole.
                            val probeTarget =
                                armed is Grab.Pin &&
                                    armed.part.type == "meter" &&
                                    g is Grab.Pin &&
                                    g.part !== armed.part
                            val socket =
                                if (
                                    armed != null &&
                                        !t.contains(down.position, trayCount()) &&
                                        (g is Grab.Pan ||
                                            g is Grab.Fixed ||
                                            sameLead ||
                                            probeTarget)
                                )
                                    placementSocket(vm, armed, down.position, 25 * dp)
                                else null
                            if (armed != null && socket != null) {
                                commit(armed, socket)
                            } else {
                                val dialClicked = tap(vm, g, down.position, t, dp)
                                if (dialClicked && vm.hapticsOn) {
                                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                }
                                drag.placement =
                                    when {
                                        vm.runner.completed ||
                                            vm.runner.currentStep?.kind in
                                                listOf("pick", "probe") -> null
                                        g is Grab.Whole && g.fromTray && vm.selected == g.part.id ->
                                            g
                                        g is Grab.Pin && vm.selected == g.part.id -> g
                                        else -> null
                                    }
                                drag.placementStep = vm.runner.stepIndex
                            }
                        } else if (!drag.trayScrolling)
                            when (g) {
                                is Grab.Whole -> {
                                    val c = drag.candidate
                                    val overRack = t.canDrop(drag.pos, trayCount())
                                    when {
                                        overRack && !g.fromTray -> putAway(vm, g.part, t, drag)
                                        overRack -> {}
                                        c != null -> commit(g, c)
                                        // Nowhere to plug in: it is put down on the bench where it
                                        // was let go.
                                        else -> restWhole(vm, g, drag.pos)
                                    }
                                }
                                is Grab.Pin -> {
                                    val c = drag.candidate
                                    val overRack = t.canDrop(drag.pos, trayCount())
                                    when {
                                        overRack && !g.fromTray && g.part.type != "meter" -> {
                                            if (!putAway(vm, g.part, t, drag))
                                                lifted?.let { (lead, socket) ->
                                                    vm.setPin(lead.part.id, lead.pin, socket)
                                                }
                                        }
                                        overRack || t.contains(drag.pos, trayCount()) ->
                                            lifted?.let { (lead, socket) ->
                                                vm.setPin(lead.part.id, lead.pin, socket)
                                            }
                                        c != null -> commit(g, c)
                                        else -> restLead(vm, g, drag.pos)
                                    }
                                }
                                else -> {}
                            }
                    }
                    drag.grab = null
                    drag.candidate = null
                    drag.candidatePins = emptyList()
                    drag.moved = false
                    drag.trayScrolling = false
                }
            }
    ) {
        vm.frame // redraw every frame
        val cam = vm.camera
        val scene = vm.runner.scene
        val ctx = RenderCtx(vm.runner.facts, vm.images, vm.time, measurer, vm.lab.hideValues, dp)
        val all = views(size)
        // Tell the lab where the selected part is on screen, for its spotlight.
        vm.selectedScreenRect =
            when (val id = vm.selected) {
                null -> null
                "breadboard" ->
                    vm.renderer.workspaceBounds.let { w ->
                        Rect(
                            cam.toPx(w.x, w.y),
                            Size(w.w.toFloat() * cam.scale, w.h.toFloat() * cam.scale),
                        )
                    }
                else -> all.firstOrNull { it.part.id == id && !it.inTray }?.bounds
            }
        val still = Motion.reduced
        val pulse = if (still) .55f else .55f + .4f * sin(vm.time * 4f)
        val target =
            vm.runner.currentStep
                ?.pointAt
                ?.takeIf { it.isNotEmpty() && !vm.runner.completed }
                ?.takeIf { vm.field.socketPos(scene.workspace, it) != null }

        fun drawBase(camera: Camera) {
            drawMatGrid(camera)
            with(vm.renderer) {
                drawWorkspace(camera, scene, ctx)
                if (vm.showNets) drawConnections(camera, scene, ctx)
            }
        }
        drawBase(cam)

        vm.lab.card?.let { card ->
            with(vm.renderer) { drawCard(card, cardRect(vm, cam), vm.pickHighlight, ctx) }
        }
        vm.runner.currentStep
            ?.chip
            ?.takeIf { it.isNotEmpty() }
            ?.let {
                with(vm.renderer) {
                    drawChip(it, cam.toPx(vm.renderer.chipPos), 4f * cam.scale, ctx)
                }
            }

        val held = drag.grab.partForPlacement().takeIf { drag.moved && !drag.trayScrolling }
        val placed = all.filter { !it.inTray && it.part !== held }
        // Scene order records when a part was added; it is not a physical z-index. Rendering by a
        // field-defined layer keeps leads behind the things plugged into the same board holes.
        val renderLayers = placed.map { vm.renderer.partRenderLayer(it.part) }.distinct().sorted()
        with(vm.renderer) {
            for (layer in renderLayers) {
                for (v in placed) if (partRenderLayer(v.part) == layer)
                    drawPart(v.part, v.pins, v.s, cam, ctx)
            }
            for (v in placed) drawEffects(v.part, v.pins, v.s, ctx)
        }

        for (f in vm.flashes) vm.field.socketPos(scene.workspace, f.socket)?.let {
            val age = (vm.time - f.at) / 0.9f
            drawCircle(
                (if (f.live) Ink.pop else Ink.line).copy(alpha = 1f - age),
                (1.2f + 2.5f * age) * cam.scale,
                cam.toPx(it),
            )
        }
        val highlight = vm.pickHighlight
        for (v in all) if (!v.inTray && (v.part.id == vm.selected || v.part.id == highlight))
            outline(v.bounds, Ink.pop, 3 * dp, 8 * dp)
        if (vm.selected == "breadboard")
            vm.renderer.workspaceBounds.let { b ->
                outline(
                    Rect(
                        cam.toPx(b.x, b.y),
                        Size(b.w.toFloat() * cam.scale, b.h.toFloat() * cam.scale),
                    ),
                    Ink.pop,
                    3 * dp,
                    8 * dp,
                )
            }

        // Smoke
        if (!still)
            for (p in vm.smoke) {
                val at = cam.toPx(p.x.toDouble(), p.y.toDouble())
                val r = (1.5f + p.life * 5f) * cam.scale
                val a = 0.5f * (1f - p.life / p.max)
                if (a > 0)
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color(0xFFBEC3C8).copy(alpha = a), Color(0x00BEC3C8)),
                            at,
                            r,
                        ),
                        r,
                        at,
                    )
            }

        if (vm.namesOn) {
            val occupied = mutableListOf<Rect>()
            // Names never sit on top of a part: covering the LED with "Resistor 470 Ω" hides the
            // very
            // thing the lab is about. The smallest parts are named first, so they get the closest
            // spot.
            val bodies = placed.map { it.bounds }
            for (v in placed.sortedBy { it.bounds.width * it.bounds.height }) {
                tag(
                    vm.renderer.tagName(v.part, vm.lab.hideValues),
                    v.bounds,
                    ctx,
                    dp,
                    occupied,
                    topPx + 4 * dp,
                    bodies,
                )
            }
        }

        val trayParts = all.filter { it.inTray && it.part !== held }
        drawPartsRack(vm, trayParts, tray(size), drag, ctx)

        // The part in the hand is drawn last, lifted, with a magnifier above the finger on touch
        // screens.
        if (held != null)
            all.firstOrNull { it.part === held }
                ?.let { v ->
                    with(vm.renderer) { drawPart(v.part, v.pins, v.s, cam, ctx) }
                    if (drag.touch && drag.moved) {
                        val focus =
                            (drag.grab as? Grab.Pin)?.let { v.pins[it.pin] }
                                ?: (drag.grab as? Grab.Whole)?.let { v.pins[it.anchorPin] }
                                ?: drag.pos
                        val center =
                            Offset(
                                drag.pos.x.coerceIn(56 * dp, size.width - 56 * dp),
                                max(56 * dp, drag.pos.y - 84 * dp),
                            )
                        val radius = 48 * dp
                        val lens =
                            Camera().also {
                                it.copyFrom(cam)
                                it.scale = cam.scale * 2f
                                val mm = cam.toMm(focus)
                                it.cx = mm.x.toFloat()
                                it.cy = mm.y.toFloat()
                                it.ox = center.x
                                it.oy = center.y
                            }
                        clipPath(Path().apply { addOval(Rect(center, radius)) }) {
                            drawRect(BenchMat)
                            drawBase(lens)
                            with(vm.renderer) {
                                for (layer in renderLayers) for (o in placed) if (
                                    partRenderLayer(o.part) == layer
                                ) {
                                    drawPart(
                                        o.part,
                                        o.pins.mapValues { lens.toPx(cam.toMm(it.value)) },
                                        lens.scale,
                                        lens,
                                        ctx,
                                    )
                                }
                                drawPart(
                                    v.part,
                                    v.pins.mapValues { lens.toPx(cam.toMm(it.value)) },
                                    lens.scale,
                                    lens,
                                    ctx,
                                )
                            }
                            drawSocketGuidance(vm, lens, target, drag.candidatePins, pulse, dp)
                        }
                        drawCircle(Ink.surface, radius, center, style = Stroke(3 * dp))
                    }
                }

        drawSocketGuidance(vm, cam, target, drag.candidatePins, pulse, dp)
        drawPlacementSnap(vm, drag.snap, dp, still)
    }
}
