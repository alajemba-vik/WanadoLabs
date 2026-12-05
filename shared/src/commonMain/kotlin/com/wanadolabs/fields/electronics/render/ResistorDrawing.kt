package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.DEFAULT_OHMS
import com.wanadolabs.fields.electronics.ElectronicsFacts
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.softShadowOval
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A carbon-film resistor: a beige body with bulged end caps and a slimmer middle, and colour bands
 * that wrap round it, so they are shaded with the body. Warm-tinted when it overheats.
 */
internal fun DrawScope.drawResistorBody(part: Part, c: Offset, s: Float, ctx: RenderCtx) {
    val length = Cal.RESISTOR_BODY_L.toFloat() * s
    val thick = Cal.RESISTOR_BODY_D.toFloat() * s
    val hot = ctx.facts[ElectronicsFacts.overheating(part.id)] == true
    val base = if (hot) Color(0xFFD99464) else Color(0xFFE6D0A4)
    softShadowOval(c, length * .46f, thick * .42f, 1.2f, s, .55f)
    val neck = thick * .80f
    val capW = length * .26f
    val body =
        Path().apply {
            addOval(
                Rect(c.x - length / 2, c.y - thick / 2, c.x - length / 2 + capW, c.y + thick / 2)
            )
            addOval(
                Rect(c.x + length / 2 - capW, c.y - thick / 2, c.x + length / 2, c.y + thick / 2)
            )
            addRect(
                Rect(
                    c.x - length / 2 + capW * .45f,
                    c.y - neck / 2,
                    c.x + length / 2 - capW * .45f,
                    c.y + neck / 2,
                )
            )
        }
    drawPath(body, roundLit(base, c.y - thick / 2, c.y + thick / 2))
    // Colour code: two significant digits, then the power of ten, then gold (5 %).
    var significant = part.numbers[PartKey.OHMS] ?: DEFAULT_OHMS
    var exponent = 0
    while (significant >= 100) {
        significant /= 10
        exponent++
    }
    val digits = significant.roundToInt()
    val bands =
        listOf(
            BANDS[(digits / 10).coerceIn(0, 9)],
            BANDS[digits % 10],
            BANDS[exponent.coerceIn(0, 9)],
            GOLD,
        )
    val bw = length * .085f
    listOf(-.34f, -.17f, -.02f, .30f).forEachIndexed { i, fx ->
        val x = c.x + fx * length
        val hh = if (abs(fx) > .26f) thick * .94f else neck
        drawRect(
            roundLit(bands[i], c.y - hh / 2, c.y + hh / 2),
            Offset(x - bw / 2, c.y - hh / 2),
            Size(bw, hh),
        )
    }
    drawLine(
        Color.White.copy(alpha = .38f),
        Offset(c.x - length * .40f, c.y - thick * .26f),
        Offset(c.x + length * .40f, c.y - thick * .26f),
        thick * .12f,
        StrokeCap.Round,
    )
}

internal fun DrawScope.drawResistor(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    cam: Camera?,
    ctx: RenderCtx,
) {
    val from = pins[Pin.A] ?: return
    val to = pins[Pin.B] ?: return
    seatPins(part, pins, s, cam)
    leg(from, to, s)
    drawResistorBody(part, mid(from, to), s, ctx)
}
