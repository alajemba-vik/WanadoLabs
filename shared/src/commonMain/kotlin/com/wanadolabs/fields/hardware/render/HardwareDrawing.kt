package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.fields.hardware.PcFacts
import com.wanadolabs.fields.hardware.PcPart
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint

/*
 * Drawing helpers shared by every PC part: millimetre drawing, rectangles, raised blocks, printed
 * text, part sizes.
 */

/**
 * Draws on the bench in millimetres: [at] turns a position into pixels, [span] a size, and [box]
 * and [boxBrush] fill a rectangle given its corners, rounded by [corner] millimetres. [s] is pixels
 * per millimetre.
 */
internal class Mm(private val scope: DrawScope, private val cam: Camera) {
    val s: Float
        get() = cam.scale

    fun at(x: Double, y: Double): Offset = cam.toPx(x, y)

    fun span(w: Double, h: Double) = Size((w * s).toFloat(), (h * s).toFloat())

    fun box(
        x0: Double,
        y0: Double,
        x1: Double,
        y1: Double,
        color: Color,
        corner: Float,
    ) = scope.drawRoundRect(color, at(x0, y0), span(x1 - x0, y1 - y0), CornerRadius(corner * s))

    fun boxBrush(
        x0: Double,
        y0: Double,
        x1: Double,
        y1: Double,
        brush: Brush,
        corner: Float,
    ) = scope.drawRoundRect(brush, at(x0, y0), span(x1 - x0, y1 - y0), CornerRadius(corner * s))
}

/**
 * Where [socket] sits relative to [origin], in pixels at [s] per millimetre. Parts draw their own
 * plugs and sockets with this, so they line up with the cable ends in [Case].
 */
internal fun socketOffset(
    socket: String,
    origin: PointMm,
    s: Float,
): Offset {
    val at = Case.at(socket)
    return Offset(((at.x - origin.x) * s).toFloat(), ((at.y - origin.y) * s).toFloat())
}

/** A rectangle centred on [c], its corners rounded by [corner] pixels. */
internal fun DrawScope.rect(
    c: Offset,
    w: Float,
    h: Float,
    color: Color,
    corner: Float = 0f,
) = drawRoundRect(color, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(corner))

/**
 * A solid block lit from the upper left, standing [height] mm above the mat: a darker side face
 * showing [depth] mm below the top, and a top face with a gentle diagonal falloff and a thin lit
 * edge. [corner] is in pixels.
 */
internal fun DrawScope.block(
    c: Offset,
    w: Float,
    h: Float,
    color: Color,
    corner: Float,
    s: Float,
    depth: Float,
    height: Float,
) {
    val tl = Offset(c.x - w / 2, c.y - h / 2)
    softShadow(tl, Size(w, h), corner, height, s)
    drawRoundRect(color.shade(.42f), tl + Offset(0f, depth * s), Size(w, h), CornerRadius(corner))
    drawRoundRect(
        Brush.linearGradient(
            listOf(color.tint(.14f), color, color.shade(.12f)),
            tl,
            tl + Offset(w, h),
        ),
        tl,
        Size(w, h),
        CornerRadius(corner),
    )
    drawRoundRect(
        Color.White.copy(alpha = .10f),
        tl + Offset(.2f * s, .2f * s),
        Size(w - .4f * s, h - .4f * s),
        CornerRadius(corner),
        style = Stroke(.25f * s),
    )
}

/** Whether the PC is running, so the case's fans spin and its lights glow. */
internal fun running(ctx: RenderCtx) = ctx.facts[PcFacts.RUNNING] == true

/** Whether [part] is in place in a running PC, so its own fans spin and lights glow. */
internal fun runningInPlace(part: Part, ctx: RenderCtx) =
    running(ctx) && !part.inTray && !part.isLying()

/**
 * How a one-piece part sits on the board: its size in millimetres as drawn (for the tray and for
 * hit-testing), and where its body centre is relative to its connector.
 */
private class Footprint(
    val w: Double,
    val h: Double,
    val bodyOffset: PointMm = PointMm(0.0, 0.0),
)

private val FOOTPRINTS =
    mapOf(
        PcPart.CPU to Footprint(18.0, 18.0),
        PcPart.PASTE to Footprint(5.0, 16.0),
        PcPart.COOLER to Footprint(32.0, 32.0),
        PcPart.RAM to Footprint(3.4, 44.0),
        // A graphics card's connector is on its edge, so its body hangs below and right of it.
        PcPart.GPU to Footprint(84.0, 18.0, PointMm(4.0, 5.0)),
        PcPart.SSD to Footprint(22.0, 6.0),
        PcPart.PSU to Footprint(64.0, 24.0),
        PcPart.MONITOR to Footprint(Case.MONITOR_W, Case.MONITOR_H),
        PcPart.POWER to Footprint(10.0, 10.0),
        PcPart.PANEL to Footprint(Case.PANEL_RIGHT - Case.REAR_OUT, Case.BOTTOM_OUT - Case.TOP_OUT),
    )

private val DEFAULT_FOOTPRINT = Footprint(10.0, 10.0)

/** Size in millimetres of each one-piece part as drawn, used for the tray and for hit-testing. */
internal fun sizeOf(type: String): Pair<Double, Double> =
    (FOOTPRINTS[type] ?: DEFAULT_FOOTPRINT).let { it.w to it.h }

/** Where a one-piece part's body centre sits relative to its connector, on the board. */
internal fun bodyOffset(type: String): PointMm = (FOOTPRINTS[type] ?: DEFAULT_FOOTPRINT).bodyOffset

/** A one-piece part's only pin; cables, the monitor and the power button have none. */
internal fun mainPin(part: Part) = HardwareField.anchorPin(part.type)

/**
 * Where a one-piece part's body is drawn. The monitor and the power button are fixed to the case
 * (and never in the tray); other parts hang off their connector, which in the tray is the body
 * centre itself.
 */
internal fun centerOf(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    cam: Camera,
    inTray: Boolean,
): Offset? {
    if (part.type == PcPart.MONITOR) return if (inTray) null else cam.toPx(Case.MONITOR)
    if (part.type == PcPart.POWER) return if (inTray) null else cam.toPx(Case.POWER_BUTTON)
    val pin = pins[mainPin(part) ?: return null] ?: return null
    if (inTray) return pin
    val offset = bodyOffset(part.type)
    return pin + Offset((offset.x * s).toFloat(), (offset.y * s).toFloat())
}

/** A rounded control lit from above: light on top, shade underneath. */
internal fun roundBrush(
    base: Color,
    top: Float,
    bottom: Float,
) = Brush.verticalGradient(listOf(base.tint(.35f), base, base.shade(.30f)), top, bottom)
