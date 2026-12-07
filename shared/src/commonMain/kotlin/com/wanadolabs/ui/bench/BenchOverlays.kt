package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.ui.screens.lab.FLASH_LIFETIME
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.pickHighlight
import com.wanadolabs.ui.theme.Fonts
import com.wanadolabs.ui.theme.Ink
import kotlin.math.max
import kotlin.math.min

// What the bench draws over the parts: socket flashes, the selection, smoke, name tags and the
// magnifier above a finger.

/** Smoke from a burnt part: a pale grey that reads on the dark mat. */
private val Smoke = Color(0xFFBEC3C8)

/** The magnifier: its radius, how far above the finger it floats, and how much it enlarges. */
private const val LENS_RADIUS = 48f
private const val LENS_LIFT = 84f
private const val LENS_MARGIN = 56f
private const val LENS_ZOOM = 2f

/** A ring that widens and fades where a probe tapped a hole: coral when live, grey when dead. */
internal fun DrawScope.drawFlashes(session: LabSession) {
    val cam = session.camera
    for (flash in session.flashes) session.field
        .socketPos(session.runner.scene.workspace, flash.socket)
        ?.let {
            val age = (session.time - flash.at) / FLASH_LIFETIME.clockSeconds
            drawCircle(
                (if (flash.live) Ink.pop else Ink.line).copy(alpha = 1f - age),
                (1.2f + 2.5f * age) * cam.scale,
                cam.toPx(it),
            )
        }
}

/** A dashed outline round the selected or highlighted part, or round the whole board. */
internal fun DrawScope.drawSelection(session: LabSession, views: List<PartView>, dp: Float) {
    val highlight = session.pickHighlight
    fun mark(bounds: Rect) = outline(bounds, Ink.pop, 3 * dp, 8 * dp)
    for (view in views) if (
        !view.inTray && (view.part.id == session.selected || view.part.id == highlight)
    )
        mark(view.bounds)
    if (session.selected == BOARD_SELECTION)
        mark(session.camera.toPx(session.renderer.workspaceBounds))
}

/** Puffs of smoke rising from a burnt part, each growing and fading over its life. */
internal fun DrawScope.drawSmoke(session: LabSession) {
    val cam = session.camera
    for (puff in session.smoke) {
        val at = cam.toPx(puff.x.toDouble(), puff.y.toDouble())
        val radius = (1.5f + puff.age * 5f) * cam.scale
        val alpha = 0.5f * (1f - puff.age / puff.lifetime)
        if (alpha > 0)
            drawCircle(
                Brush.radialGradient(
                    listOf(Smoke.copy(alpha = alpha), Smoke.copy(alpha = 0f)),
                    at,
                    radius,
                ),
                radius,
                at,
            )
    }
}

/**
 * Names never sit on top of a part: covering the LED with "Resistor 470 Ω" hides the very thing the
 * lab is about. The smallest parts are named first, so they get the closest spot.
 */
internal fun DrawScope.drawNameTags(
    session: LabSession,
    placed: List<PartView>,
    ctx: RenderCtx,
    top: Float,
) {
    val occupied = mutableListOf<Rect>()
    val bodies = placed.map { it.bounds }
    for (view in placed.sortedBy { it.bounds.width * it.bounds.height }) {
        tag(
            session.renderer.tagName(view.part, session.lab.hideValues),
            view.bounds,
            ctx,
            occupied,
            top,
            bodies,
        )
    }
}

/**
 * On a touch screen the part in the hand is shown again, enlarged, in a lens above the finger, so
 * the fingertip never hides the hole it is going into.
 */
internal fun DrawScope.drawMagnifier(
    session: LabSession,
    drag: DragState,
    held: PartView,
    placed: List<PartView>,
    targets: List<String>,
    pulse: Float,
    ctx: RenderCtx,
) {
    val cam = session.camera
    val dp = ctx.density
    val focus =
        (drag.grab as? Grab.Pin)?.let { held.pins[it.pin] }
            // A part's legs, where they will go in.
            ?: held.pins.values
                .takeIf { drag.grab is Grab.Whole && it.isNotEmpty() }
                ?.let { legs -> legs.reduce { sum, at -> sum + at } / legs.size.toFloat() }
            ?: drag.pos
    val center =
        Offset(
            drag.pos.x.coerceIn(LENS_MARGIN * dp, size.width - LENS_MARGIN * dp),
            max(LENS_MARGIN * dp, drag.pos.y - LENS_LIFT * dp),
        )
    val radius = LENS_RADIUS * dp
    val lens =
        Camera().also {
            it.copyFrom(cam)
            it.scale = cam.scale * LENS_ZOOM
            val mm = cam.toMm(focus)
            it.cx = mm.x.toFloat()
            it.cy = mm.y.toFloat()
            it.ox = center.x
            it.oy = center.y
        }
    fun DrawScope.throughLens(view: PartView) =
        with(session.renderer) {
            drawPart(
                view.part,
                view.pins.mapValues { lens.toPx(cam.toMm(it.value)) },
                lens.scale,
                lens,
                false,
                ctx,
            )
        }
    clipPath(Path().apply { addOval(Rect(center, radius)) }) {
        drawRect(BenchMat)
        drawBenchBase(session, lens, ctx)
        for (view in placed) throughLens(view)
        throughLens(held)
        drawSocketGuidance(session, lens, targets, drag.candidatePins, pulse, dp)
    }
    drawCircle(Ink.surface, radius, center, style = Stroke(3 * dp))
}

/** A dashed rounded outline just outside [bounds]. */
internal fun DrawScope.outline(bounds: Rect, color: Color, width: Float, radius: Float) =
    drawRoundRect(
        color,
        bounds.topLeft - Offset(width, width),
        Size(bounds.width + 2 * width, bounds.height + 2 * width),
        CornerRadius(radius),
        style =
            Stroke(
                width,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * width, 2.5f * width)),
            ),
    )

/**
 * A part's name in a dark pill joined to it by a dashed line, placed where it covers no other name
 * or part ([bodies]). [occupied] collects the names placed so far; [top] keeps names below the
 * lab's top bar.
 */
private fun DrawScope.tag(
    text: String,
    bounds: Rect,
    ctx: RenderCtx,
    occupied: MutableList<Rect>,
    top: Float,
    bodies: List<Rect>,
) {
    if (text.isEmpty() || bounds.isEmpty) return
    val dp = ctx.density
    val layout =
        ctx.measurer.measure(
            text,
            TextStyle(
                color = Ink.paper,
                fontSize = (12 * dp).toSp(),
                fontWeight = FontWeight.SemiBold,
                fontFamily = Fonts.body,
            ),
        )
    val w = layout.size.width + 14 * dp
    val h = layout.size.height + 6 * dp
    val x0 = bounds.center.x - w / 2
    // Beside a neighbour's name before above it: two of the same part side by side (a pair of RAM
    // sticks) would otherwise stack their names, one's line running through the other's.
    val xs =
        listOf(x0, x0 + w + 4 * dp, x0 - w - 4 * dp)
            .map { it.coerceIn(4 * dp, max(4 * dp, size.width - w - 4 * dp)) }
            .distinct()
    // A spot is free when it touches no other name and no part except, at its edge, its own, and
    // its line to the part crosses no other name.
    fun free(spot: Rect, below: Boolean): Boolean {
        val lineX = bounds.center.x.coerceIn(spot.left + 4 * dp, spot.right - 4 * dp)
        val line =
            Rect(
                min(lineX, bounds.center.x) - dp,
                if (below) bounds.bottom else spot.bottom,
                max(lineX, bounds.center.x) + dp,
                if (below) spot.top else bounds.top,
            )
        return occupied.none { it.inflate(2 * dp).overlaps(spot) || it.overlaps(line) } &&
            !bounds.inflate(3 * dp).overlaps(spot) &&
            bodies.none { it.overlaps(spot) }
    }
    fun freeAt(y: Float, below: Boolean): Rect? = xs.firstNotNullOfOrNull { x ->
        Rect(x, y, x + w, y + h).takeIf { free(it, below) }
    }
    // Tags stay below the lab's top bar and readout. Try above the part first, climbing past
    // anything in the way, then below it; a name with no free spot is left out rather than drawn
    // over something.
    var y = max(top, bounds.top - h - 8 * dp)
    var spot = freeAt(y, below = false)
    while (spot == null && y > top) {
        y = max(top, y - h - 3 * dp)
        spot = freeAt(y, below = false)
    }
    var below = false
    if (spot == null) {
        below = true
        y = bounds.bottom + 8 * dp
        var tries = 0
        while (y + h <= size.height) {
            spot = freeAt(y, below = true)
            if (spot != null || tries++ >= 6) break
            y += h + 3 * dp
        }
        if (spot == null) return
    }
    val label: Rect = spot
    val x = label.left
    occupied.add(label)
    val labelX = bounds.center.x.coerceIn(x + 4 * dp, x + w - 4 * dp)
    val from = if (below) Offset(labelX, y) else Offset(labelX, y + h)
    val to =
        if (below) Offset(bounds.center.x, bounds.bottom) else Offset(bounds.center.x, bounds.top)
    drawLine(
        Ink.ink.copy(alpha = 0.85f),
        from,
        to,
        1.5f * dp,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * dp, 3 * dp)),
    )
    drawRoundRect(Ink.ink.copy(alpha = 0.85f), Offset(x, y), Size(w, h), CornerRadius(h / 2))
    drawText(layout, topLeft = Offset(x + 7 * dp, y + 3 * dp))
}
