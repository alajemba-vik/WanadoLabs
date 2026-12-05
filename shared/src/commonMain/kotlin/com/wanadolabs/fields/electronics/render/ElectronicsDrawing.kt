package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.tint
import com.wanadolabs.ui.bench.tube
import com.wanadolabs.ui.theme.Fonts
import kotlin.math.max
import kotlin.math.min

/*
 * Drawing helpers shared by every electronics part: wire curves, legs, labels, lit bodies.
 */

/** A cubic Bézier from [start] to [end]; leads use its control points to aim their ends. */
internal class Curve(val start: Offset, val c1: Offset, val c2: Offset, val end: Offset) {
    fun path() =
        Path().apply {
            moveTo(start.x, start.y)
            cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
        }
}

/**
 * A wire that bows toward the near side of the board, like a jumper resting on it rather than
 * floating above it.
 */
internal fun arc(from: Offset, to: Offset, s: Float): Curve {
    val span = to - from
    val length = max(1f, span.getDistance())
    var normal = Offset(-span.y / length, span.x / length)
    // Screen y grows downwards. Bowing down toward the bench (not up) keeps each lead's cut end
    // hidden by the socket rim, so the lead reads as pushed into the board.
    if (normal.y < 0 || (normal.y == 0f && normal.x < 0)) normal = Offset(-normal.x, -normal.y)
    val lift = min(length * Cal.JUMPER_LIFT.toFloat(), 9f * s)
    return Curve(from, from + span * 0.25f + normal * lift, from + span * 0.75f + normal * lift, to)
}

internal fun DrawScope.wire(curve: Curve, color: Color, width: Float, s: Float) =
    tube(curve.path(), color, width, s, lift = 1.4f)

/**
 * The end of a solid-core jumper: a cut insulation collar and a short tinned tip. Seated, the tip
 * is down in the hole and only a glint shows; loose, the bare tip is in view.
 */
internal fun DrawScope.leadEnd(
    at: Offset,
    along: Offset,
    s: Float,
    jacket: Color,
    seated: Boolean,
) {
    val delta = along - at
    val axis = delta / delta.getDistance().coerceAtLeast(1f)
    val shoulder = at + axis * (if (seated) .45f else 1.7f) * s
    if (seated) drawCircle(Color.Black.copy(alpha = 0.45f), .70f * s, at)
    tube(at, shoulder, TIN, .62f * s, s, lift = .3f)
    tube(shoulder, shoulder + axis * (1.9f * s), jacket, 1.55f * s, s, lift = .6f)
}

/** A round body lit from above: light on top, the colour across the middle, shade underneath. */
internal fun roundLit(base: Color, top: Float, bottom: Float) =
    Brush.verticalGradient(
        listOf(base.tint(0.42f), base.tint(0.12f), base, base.shade(0.34f)),
        top,
        bottom,
    )

/** Where a lead goes into a board hole: a small dark contact, so the part reads as pushed in. */
internal fun DrawScope.seat(at: Offset, s: Float) =
    drawCircle(Color.Black.copy(alpha = 0.42f), .62f * s, at)

/** Seats every pin of [part] that is in a hole. Nothing is seated in the tray ([cam] null). */
internal fun DrawScope.seatPins(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?) {
    if (cam == null) return
    for ((name, at) in pins) if (part.pins[name] != null) seat(at, s)
}

/** A component leg: bright tinned wire with a darker edge so it stays visible on the pale board. */
internal fun DrawScope.leg(path: Path, s: Float) {
    val w = Cal.LEAD.toFloat() * s
    translate(.22f * s, .32f * s) {
        drawPath(
            path,
            Color.Black.copy(alpha = .20f),
            style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    drawPath(
        path,
        METAL_DARK,
        style = Stroke(w * 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path,
        METAL,
        style = Stroke(w * .9f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

internal fun DrawScope.leg(from: Offset, to: Offset, s: Float) =
    leg(
        Path().apply {
            moveTo(from.x, from.y)
            lineTo(to.x, to.y)
        },
        s,
    )

/** Text printed on the bench, centred on [center]. Too small to read ([px] under 5) is skipped. */
internal fun DrawScope.label(
    ctx: RenderCtx,
    text: String,
    center: Offset,
    px: Float,
    color: Color,
    weight: FontWeight = FontWeight.Bold,
    mono: Boolean = false,
) {
    if (px < 5f || text.isEmpty()) return
    val layout =
        ctx.measurer.measure(
            text,
            TextStyle(
                color = color,
                fontSize = px.toSp(),
                fontWeight = weight,
                fontFamily = if (mono) Fonts.readout else Fonts.body,
            ),
        )
    drawText(
        layout,
        topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f),
    )
}

internal fun mid(from: Offset, to: Offset) = (from + to) / 2f

/** The average of a part's pin positions. */
internal fun center(pins: Map<String, Offset>): Offset {
    var x = 0f
    var y = 0f
    for (at in pins.values) {
        x += at.x
        y += at.y
    }
    val count = max(1, pins.size)
    return Offset(x / count, y / count)
}

/** The colour an RGB LED shows for three channel brightnesses. Also used for the target chip. */
internal fun mix(red: Float, green: Float, blue: Float): Color {
    val brightest = max(max(red, green), max(blue, 0.001f))
    val scale = min(1f, brightest) / brightest
    return Color(
        (red * scale).coerceIn(0f, 1f),
        (green * scale).coerceIn(0f, 1f),
        (blue * scale).coerceIn(0f, 1f),
    )
}

/** A numeric fact as a float, or 0 if the solver did not report it. */
internal fun fact(ctx: RenderCtx, key: String): Float =
    ((ctx.facts[key] as? Number)?.toFloat()) ?: 0f
