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
import com.wanadolabs.core.json.get
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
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

internal class Curve(val a: Offset, val c1: Offset, val c2: Offset, val b: Offset) {
    fun path() =
        Path().apply {
            moveTo(a.x, a.y)
            cubicTo(c1.x, c1.y, c2.x, c2.y, b.x, b.y)
        }
}

/**
 * A wire that bows toward the near side of the board, like a jumper resting on it rather than
 * floating above it.
 */
internal fun arc(a: Offset, b: Offset, s: Float): Curve {
    val d = b - a
    val len = max(1f, d.getDistance())
    var n = Offset(-d.y / len, d.x / len)
    // Screen y grows downwards. The previous rule forced every jumper to bow upwards, exposing
    // a
    // very obvious cut metal end at each socket. Bow them down toward the bench and cover the
    // last
    // fraction with the socket rim so the lead reads as inserted into the board.
    if (n.y < 0 || (n.y == 0f && n.x < 0)) n = Offset(-n.x, -n.y)
    val lift = min(len * Cal.JUMPER_LIFT.toFloat(), 9f * s)
    return Curve(a, a + d * 0.25f + n * lift, a + d * 0.75f + n * lift, b)
}

internal fun DrawScope.wire(c: Curve, color: Color, width: Float, s: Float) =
    tube(c.path(), color, width, s, lift = 1.4f)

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

internal fun DrawScope.leg(a: Offset, b: Offset, s: Float) =
    leg(
        Path().apply {
            moveTo(a.x, a.y)
            lineTo(b.x, b.y)
        },
        s,
    )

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

internal fun mid(a: Offset, b: Offset) = (a + b) / 2f

internal fun center(pins: Map<String, Offset>): Offset {
    var x = 0f
    var y = 0f
    for (p in pins.values) {
        x += p.x
        y += p.y
    }
    val n = max(1, pins.size)
    return Offset(x / n, y / n)
}

/** The colour an RGB LED shows for three channel brightnesses. Also used for the target chip. */
internal fun mix(r: Float, g: Float, b: Float): Color {
    val m = max(max(r, g), max(b, 0.001f))
    val k = min(1f, m) / m
    return Color((r * k).coerceIn(0f, 1f), (g * k).coerceIn(0f, 1f), (b * k).coerceIn(0f, 1f))
}

internal fun fact(ctx: RenderCtx, key: String): Float =
    ((ctx.facts[key] as? Number)?.toFloat()) ?: 0f

// ---------------------------------------------------------------- workspace
