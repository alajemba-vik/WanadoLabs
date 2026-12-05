package com.wanadolabs.ui.bench

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.theme.Fonts
import com.wanadolabs.ui.theme.Ink
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// Drawing helpers for the bench: socket guidance, the placement snap, outlines and name tags.
internal fun DrawScope.drawPlacementSnap(
    vm: LabSession,
    snap: PlacementSnap?,
    dp: Float,
    still: Boolean,
) {
    if (snap == null || vm.runner.scene.part(snap.part.id) !== snap.part) return
    val phase = (vm.time - snap.at) / if (still) .18f else .42f
    if (phase !in 0f..1f) return
    val expansion = 1f - (1f - phase) * (1f - phase)
    for (socket in snap.sockets) {
        val point = vm.field.socketPos(vm.runner.scene.workspace, socket) ?: continue
        val at = vm.camera.toPx(point)
        if (still) {
            ring(at, 8 * dp, Ink.forest, 2 * dp)
            continue
        }
        val alpha = (1f - phase) * .88f
        ring(at, (6f + 17f * expansion) * dp, Ink.forest.copy(alpha = alpha), 2 * dp)
        for (i in 0..3) {
            val angle = .785f + i * 1.571f
            val direction = Offset(cos(angle), sin(angle))
            val start = at + direction * ((8f + 19f * expansion) * dp)
            drawLine(
                Ink.glowDark.copy(alpha = alpha),
                start,
                start + direction * (4 * dp),
                2 * dp,
                StrokeCap.Round,
            )
        }
    }
}

internal fun DrawScope.ring(at: Offset, radius: Float, color: Color, width: Float) =
    drawCircle(color, radius, at, style = Stroke(width))

/** Guided steps keep one marker fixed on the target. Only free placement previews other sockets. */
internal fun DrawScope.drawSocketGuidance(
    vm: LabSession,
    camera: Camera,
    target: String?,
    candidates: Collection<String>,
    pulse: Float,
    dp: Float,
) {
    val workspace = vm.runner.scene.workspace
    if (target == null) {
        for (socket in candidates) vm.field.socketPos(workspace, socket)?.let {
            ring(camera.toPx(it), 1.6f * camera.scale + 3 * dp, Ink.forest, 2 * dp)
        }
        return
    }
    val at = camera.toPx(vm.field.socketPos(workspace, target) ?: return)
    val radius = 2.2f * camera.scale + 4 * dp
    val ready = target in candidates
    // Coral-pink is reserved for the live placement target. It reads cleanly on both pale boards
    // and
    // the green mat, while red remains reserved for an actual electrical mistake or burnout.
    val color = Ink.pop
    val halo = Ink.pop.copy(alpha = if (ready) .28f else .15f + .16f * pulse)
    if (target == "BAT") {
        // The battery clip lands on both studs at once, so its target outlines the pair rather than
        // drawing a ring between them that reads as a third terminal.
        val half = 6.35f * camera.scale + radius
        val box = Rect(at.x - half, at.y - radius, at.x + half, at.y + radius)
        drawRoundRect(
            halo,
            box.topLeft - Offset(radius * .42f, radius * .42f),
            Size(box.width + radius * .84f, box.height + radius * .84f),
            CornerRadius(radius * 1.42f),
        )
        drawRoundRect(
            Ink.paper.copy(alpha = .96f),
            box.topLeft - Offset(1.25f * dp, 1.25f * dp),
            Size(box.width + 2.5f * dp, box.height + 2.5f * dp),
            CornerRadius(radius + 1.25f * dp),
            style = Stroke(3.5f * dp),
        )
        drawRoundRect(
            color,
            box.topLeft,
            box.size,
            CornerRadius(radius),
            style = Stroke((if (ready) 3f else 2.25f) * dp),
        )
        return
    }
    drawCircle(halo, radius * 1.42f, at)
    ring(at, radius + 1.25f * dp, Ink.paper.copy(alpha = .96f), 3.5f * dp)
    ring(at, radius, color, (if (ready) 3f else 2.25f) * dp)
    if (ready) {
        val middle = at + Offset(-radius * .12f, radius * .29f)
        drawLine(color, at + Offset(-radius * .46f, 0f), middle, 2 * dp, StrokeCap.Round)
        drawLine(color, middle, at + Offset(radius * .48f, -radius * .38f), 2 * dp, StrokeCap.Round)
    }
}

internal fun DrawScope.outline(r: Rect, color: Color, width: Float, radius: Float) =
    drawRoundRect(
        color,
        r.topLeft - Offset(width, width),
        Size(r.width + 2 * width, r.height + 2 * width),
        CornerRadius(radius),
        style =
            Stroke(
                width,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * width, 2.5f * width)),
            ),
    )

internal fun DrawScope.tag(
    text: String,
    bounds: Rect,
    ctx: RenderCtx,
    dp: Float,
    occupied: MutableList<Rect>,
    top: Float,
    bodies: List<Rect> = emptyList(),
) {
    if (text.isEmpty() || bounds.isEmpty) return
    val l =
        ctx.measurer.measure(
            text,
            TextStyle(
                color = Ink.paper,
                fontSize = (12 * dp).toSp(),
                fontWeight = FontWeight.SemiBold,
                fontFamily = Fonts.body,
            ),
        )
    val w = l.size.width + 14 * dp
    val h = l.size.height + 6 * dp
    val x = (bounds.center.x - w / 2).coerceIn(4 * dp, max(4 * dp, size.width - w - 4 * dp))
    // A spot is free when it touches no other name and no part except, at its edge, its own.
    fun free(r: Rect) =
        occupied.none { it.inflate(2 * dp).overlaps(r) } &&
            !bounds.inflate(3 * dp).overlaps(r) &&
            bodies.none { it.overlaps(r) }
    // Tags stay below the lab's top bar and readout. Try above the part first, climbing past
    // anything in
    // the way, then below it; a name with no free spot is left out rather than drawn over
    // something.
    var y = max(top, bounds.top - h - 8 * dp)
    var label = Rect(x, y, x + w, y + h)
    while (y > top && !free(label)) {
        y = max(top, y - h - 3 * dp)
        label = Rect(x, y, x + w, y + h)
    }
    var below = false
    if (!free(label)) {
        y = bounds.bottom + 8 * dp
        label = Rect(x, y, x + w, y + h)
        var tries = 0
        while (!free(label) && tries++ < 6 && y + h < size.height) {
            y += h + 3 * dp
            label = Rect(x, y, x + w, y + h)
        }
        if (!free(label) || y + h > size.height) return
        below = true
    }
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
    drawText(l, topLeft = Offset(x + 7 * dp, y + 3 * dp))
}

internal fun cardRect(vm: LabSession, cam: Camera): Rect {
    val c = vm.renderer.cardRect
    return Rect(cam.toPx(c.x, c.y), Size(c.w.toFloat() * cam.scale, c.h.toFloat() * cam.scale))
}
