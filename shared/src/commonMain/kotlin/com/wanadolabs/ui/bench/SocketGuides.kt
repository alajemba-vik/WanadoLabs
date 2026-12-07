package com.wanadolabs.ui.bench

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.theme.Ink
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit

// Where a part can go: the target socket, the sockets a carried part would land in, and the burst
// when it goes in.

/** How long the burst lasts when a part goes in; shorter, and without motion, when reduced. */
private val SNAP = 420.milliseconds
private val SNAP_STILL = 180.milliseconds

/** A duration as Float seconds, the unit of the lab's clock (`LabSession.time`). */
internal val Duration.clockSeconds: Float
    get() = toDouble(DurationUnit.SECONDS).toFloat()

/** A ring and four sparks, flying out diagonally, round each socket a part just went into. */
internal fun DrawScope.drawPlacementSnap(
    session: LabSession,
    snap: PlacementSnap?,
    dp: Float,
    still: Boolean,
) {
    if (snap == null || session.runner.scene.part(snap.part.id) !== snap.part) return
    val phase = (session.time - snap.at) / (if (still) SNAP_STILL else SNAP).clockSeconds
    if (phase !in 0f..1f) return
    val expansion = 1f - (1f - phase) * (1f - phase)
    for (socket in snap.sockets) {
        val point = session.field.socketPos(session.runner.scene.workspace, socket) ?: continue
        val at = session.camera.toPx(point)
        if (still) {
            ring(at, 8 * dp, Ink.brand, 2 * dp)
            continue
        }
        val alpha = (1f - phase) * .88f
        ring(at, (6f + 17f * expansion) * dp, Ink.brand.copy(alpha = alpha), 2 * dp)
        for (i in 0..3) {
            val angle = (PI / 4 + i * PI / 2).toFloat()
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

/** A circle outline of [width] round [at]. */
internal fun DrawScope.ring(at: Offset, radius: Float, color: Color, width: Float) =
    drawCircle(color, radius, at, style = Stroke(width))

/** Guided steps keep one marker fixed on the target. Only free placement previews other sockets. */
internal fun DrawScope.drawSocketGuidance(
    session: LabSession,
    camera: Camera,
    targets: List<String>,
    candidates: Collection<String>,
    pulse: Float,
    dp: Float,
) {
    val workspace = session.runner.scene.workspace
    if (targets.isEmpty()) {
        for (socket in candidates) session.field.socketPos(workspace, socket)?.let {
            ring(camera.toPx(it), 1.6f * camera.scale + 3 * dp, Ink.brand, 2 * dp)
        }
        return
    }
    // Every place the step still needs something glows at once (both of a meter's probes).
    for (target in targets) drawTargetRing(session, camera, target, candidates, pulse, dp)
}

/** One glowing target, brighter while the part in the hand would land on it. */
private fun DrawScope.drawTargetRing(
    session: LabSession,
    camera: Camera,
    target: String,
    candidates: Collection<String>,
    pulse: Float,
    dp: Float,
) {
    val workspace = session.runner.scene.workspace
    val at = camera.toPx(session.field.socketPos(workspace, target) ?: return)
    val radius = 2.2f * camera.scale + 4 * dp
    val ready = target in candidates
    // Coral-pink is reserved for the live placement target. It reads cleanly on both pale boards
    // and the mat, while red remains reserved for an actual electrical mistake or burnout.
    val color = Ink.pop
    val halo = Ink.pop.copy(alpha = if (ready) .28f else .15f + .16f * pulse)
    val width = (if (ready) 3f else 2.25f) * dp
    // A pale band just outside the target keeps it readable on any board colour.
    val backing = Ink.paper.copy(alpha = .96f)
    val backingGap = 1.25f * dp
    val backingWidth = 3.5f * dp
    val studs = session.renderer.studsHalfSpan(target)
    if (studs != null) {
        // A battery clip lands on both studs at once, so its target outlines the pair rather than
        // drawing a ring between them that reads as a third terminal.
        val half = studs * camera.scale + radius
        val box = Rect(at.x - half, at.y - radius, at.x + half, at.y + radius)
        drawRoundRect(
            halo,
            box.topLeft - Offset(radius * .42f, radius * .42f),
            Size(box.width + radius * .84f, box.height + radius * .84f),
            CornerRadius(radius * 1.42f),
        )
        drawRoundRect(
            backing,
            box.topLeft - Offset(backingGap, backingGap),
            Size(box.width + 2 * backingGap, box.height + 2 * backingGap),
            CornerRadius(radius + backingGap),
            style = Stroke(backingWidth),
        )
        drawRoundRect(color, box.topLeft, box.size, CornerRadius(radius), style = Stroke(width))
        return
    }
    drawCircle(halo, radius * 1.42f, at)
    ring(at, radius + backingGap, backing, backingWidth)
    ring(at, radius, color, width)
    if (ready) {
        val middle = at + Offset(-radius * .12f, radius * .29f)
        drawLine(color, at + Offset(-radius * .46f, 0f), middle, 2 * dp, StrokeCap.Round)
        drawLine(color, middle, at + Offset(radius * .48f, -radius * .38f), 2 * dp, StrokeCap.Round)
    }
}
