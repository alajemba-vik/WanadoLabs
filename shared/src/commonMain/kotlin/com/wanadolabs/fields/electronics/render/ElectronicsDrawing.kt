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
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.sim.numberFact
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.ui.bench.METAL_DARK
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.tint
import com.wanadolabs.ui.bench.tube
import kotlin.math.max
import kotlin.math.min

/*
 * Drawing helpers shared by every electronics part: wire curves, legs, labels, lit bodies.
 */

/** A cubic Bézier from [start] to [end]; leads use its control points to aim their ends. */
internal class Curve(
    val start: Offset,
    val c1: Offset,
    val c2: Offset,
    val end: Offset,
) {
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
internal fun arc(
    from: Offset,
    to: Offset,
    s: Float,
): Curve {
    val span = to - from
    val length = max(1f, span.getDistance())
    var normal = Offset(-span.y / length, span.x / length)
    // Screen y grows downwards. Bowing down toward the bench (not up) keeps each lead's cut end
    // hidden by the socket rim, so the lead reads as pushed into the board.
    if (normal.y < 0 || (normal.y == 0f && normal.x < 0)) normal = Offset(-normal.x, -normal.y)
    // A short jumper lies nearly flat, like a pre-bent staple; a full bow made it a crumpled V.
    val flatness = (length / (FLAT_BELOW_MM * s)).coerceIn(FLATTEST, 1f)
    // At most about a column and a half: a jumper lies close to its own holes, so it never seems
    // to touch a lead plugged in beside its path.
    val lift = min(length * Cal.JUMPER_LIFT.toFloat() * flatness, MAX_BOW_MM * s)
    return Curve(from, from + span * 0.25f + normal * lift, from + span * 0.75f + normal * lift, to)
}

/** How far (mm) from its hole a seated lead's insulation collar starts: past the hole's rim. */
internal const val SEATED_SHOULDER = 1.05f

/** Where (mm) a loose lead's collar starts, past its bare tip. */
internal const val LOOSE_SHOULDER = 1.7f

/** How far (mm) from a lead's tip its wire's body starts. */
internal fun shoulderOf(seated: Boolean): Float = if (seated) SEATED_SHOULDER else LOOSE_SHOULDER

/** Spans shorter than this (mm) bow less, down to [FLATTEST] of the full bow. */
private const val FLAT_BELOW_MM = 12f
private const val FLATTEST = .25f

/** The furthest (mm) a jumper bows from the straight line between its ends. */
private const val MAX_BOW_MM = 4f

/**
 * [curve] with its ends drawn back [atStart] and [atEnd] pixels along their tangents, so the wire's
 * body stops at a lead's collar and leaves the hole it goes into in view.
 */
internal fun trimmed(
    curve: Curve,
    atStart: Float,
    atEnd: Float,
): Curve {
    fun back(
        end: Offset,
        toward: Offset,
        by: Float,
    ): Offset {
        val delta = toward - end
        val length = delta.getDistance()
        return if (length < 1e-3f) end else end + delta * (min(by, length * .8f) / length)
    }
    return Curve(
        back(curve.start, curve.c1, atStart),
        curve.c1,
        curve.c2,
        back(curve.end, curve.c2, atEnd),
    )
}

internal fun DrawScope.wire(
    curve: Curve,
    color: Color,
    width: Float,
    s: Float,
) = tube(curve.path(), color, width, s, lift = 1.4f)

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
    // Seated, the collar stops short of the hole, so the hole the lead is in stays readable.
    val shoulder = at + axis * shoulderOf(seated) * s
    if (seated) drawCircle(Color.Black.copy(alpha = 0.45f), .70f * s, at)
    tube(at, shoulder, TIN, .62f * s, s, lift = .3f)
    tube(shoulder, shoulder + axis * (1.9f * s), jacket, 1.55f * s, s, lift = .6f)
    if (seated) drawCircle(TIN, .34f * s, at)
}

/** A round body lit from above: light on top, the colour across the middle, shade underneath. */
internal fun roundLit(
    base: Color,
    top: Float,
    bottom: Float,
) =
    Brush.verticalGradient(
        listOf(base.tint(0.42f), base.tint(0.12f), base, base.shade(0.34f)),
        top,
        bottom,
    )

/** Where a lead goes into a board hole: a small dark contact, so the part reads as pushed in. */
internal fun DrawScope.seat(at: Offset, s: Float) =
    drawCircle(Color.Black.copy(alpha = 0.42f), .62f * s, at)

/** Seats every pin of [part] that is in a hole. Nothing is seated in the tray. */
internal fun DrawScope.seatPins(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    inTray: Boolean,
) {
    if (inTray) return
    for ((name, at) in pins) if (part.pins[name] != null) seat(at, s)
}

/** A component leg: bright tinned wire with a darker edge so it stays visible on the pale board. */
internal fun DrawScope.leg(path: Path, s: Float) {
    val w = Cal.LEG_WIDTH.toFloat() * s
    translate(.22f * s, .32f * s) {
        drawPath(path, Color.Black.copy(alpha = .20f), style = round(w))
    }
    drawPath(path, METAL_DARK, style = round(w * 1.7f))
    drawPath(path, METAL, style = round(w * .9f))
}

private fun round(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

internal fun DrawScope.leg(
    from: Offset,
    to: Offset,
    s: Float,
) =
    leg(
        Path().apply {
            moveTo(from.x, from.y)
            lineTo(to.x, to.y)
        },
        s,
    )

/**
 * The leg with the usual bend (an LED's anode, an RGB LED's common cathode): down from [top], a
 * knee toward [side] of [foot], then into [foot]. Returns the knee.
 */
internal fun DrawScope.bentLeg(
    top: Offset,
    foot: Offset,
    side: Float,
    s: Float,
): Offset {
    val knee = Offset(foot.x - side * LEG_BEND * s, (top.y + foot.y) / 2f)
    leg(
        Path().apply {
            moveTo(top.x, top.y)
            lineTo(knee.x, knee.y)
            lineTo(foot.x, foot.y)
        },
        s,
    )
    return knee
}

/** How far the bent leg's knee sits to one side of its foot, in millimetres. */
private const val LEG_BEND = 0.9f

internal fun mid(from: Offset, to: Offset) = (from + to) / 2f

/** The average of [points], such as a part's pin positions. */
internal fun center(points: Collection<Offset>): Offset {
    var x = 0f
    var y = 0f
    for (at in points) {
        x += at.x
        y += at.y
    }
    val count = max(1, points.size)
    return Offset(x / count, y / count)
}

/**
 * The colour an RGB LED shows for three channel brightnesses; also the target chip's colour. Green
 * looks brighter to the eye than red or blue, so it is toned down to keep the mix true.
 */
internal fun rgbLight(
    red: Float,
    green: Float,
    blue: Float,
): Color {
    val greenSeen = green * 0.9f
    val brightest = max(max(red, greenSeen), max(blue, 0.001f))
    val scale = min(1f, brightest) / brightest
    return Color(
        (red * scale).coerceIn(0f, 1f),
        (greenSeen * scale).coerceIn(0f, 1f),
        (blue * scale).coerceIn(0f, 1f),
    )
}

/** From this many pixels per millimetre, print on the board and parts is big enough to read. */
internal const val READABLE_PRINT_SCALE = 3.2f

/** A numeric fact as a float, or 0 if the solver did not report it. */
internal fun fact(ctx: RenderCtx, key: String): Float = ctx.facts.numberFact(key)?.toFloat() ?: 0f
