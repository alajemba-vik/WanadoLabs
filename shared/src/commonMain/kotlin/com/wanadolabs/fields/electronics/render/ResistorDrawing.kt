package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.DEFAULT_OHMS
import com.wanadolabs.fields.electronics.ElectronicsFacts
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadowOval
import com.wanadolabs.ui.bench.tint
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A carbon-film resistor: a beige body with bulged end caps and a slimmer middle, and colour bands
 * that wrap round it, so they are shaded with the body. Warm-tinted when it overheats.
 *
 * It is drawn a little fatter than [Cal.RESISTOR_DIAMETER] (still clear of the neighbouring rows'
 * holes), with a darker outline and bands that keep their full colour, so it stands out against the
 * white board on a phone held upright. Touch still uses the true diameter.
 */
internal fun DrawScope.drawResistorBody(
    part: Part,
    c: Offset,
    s: Float,
    ctx: RenderCtx,
) {
    val length = Cal.RESISTOR_LENGTH.toFloat() * s
    val thick = Cal.RESISTOR_DIAMETER.toFloat() * DRAWN_THICKNESS * s
    val hot = ctx.facts[ElectronicsFacts.overheating(part.id)] == true
    val base = if (hot) Color(0xFFD99464) else Color(0xFFD9BC86) // scorched or tan lacquer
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
    val bands = colorBands(part.numbers[PartKey.OHMS] ?: DEFAULT_OHMS)
    val bandWidth = length * .10f
    // Where each band sits along the body; the outer ones wrap the wider end caps.
    listOf(-.34f, -.17f, -.02f, .30f).forEachIndexed { i, along ->
        val x = c.x + along * length
        val bandHeight = if (abs(along) > .26f) thick * .94f else neck
        drawRect(
            bandLit(bands[i], c.y - bandHeight / 2, c.y + bandHeight / 2),
            Offset(x - bandWidth / 2, c.y - bandHeight / 2),
            Size(bandWidth, bandHeight),
        )
    }
    drawLine(
        Color.White.copy(alpha = .38f),
        Offset(c.x - length * .40f, c.y - thick * .26f),
        Offset(c.x + length * .40f, c.y - thick * .26f),
        thick * .12f,
        StrokeCap.Round,
    )
    drawPath(body, OUTLINE, style = Stroke(.16f * s))
}

/** How much fatter than its true diameter the body is drawn (2.3 mm becomes 2.6 mm). */
private const val DRAWN_THICKNESS = 1.13f

/** A dark edge round the body, so it reads against the white breadboard. */
private val OUTLINE = Color(0xFF4E3A20).copy(alpha = .85f)

/**
 * A colour band, shaded with the round body but less washed out than [roundLit], so each colour of
 * the code stays easy to tell apart.
 */
private fun bandLit(
    base: Color,
    top: Float,
    bottom: Float,
) =
    Brush.verticalGradient(
        listOf(base.tint(0.22f), base, base, base.shade(0.30f)),
        top,
        bottom,
    )

/** The colour code for [ohms]: two significant digits, then the power of ten, then gold (5 %). */
private fun colorBands(ohms: Double): List<Color> {
    var significant = ohms
    var exponent = 0
    while (significant >= 100) {
        significant /= 10
        exponent++
    }
    val digits = significant.roundToInt()
    return listOf(
        BANDS[(digits / 10).coerceIn(0, 9)],
        BANDS[digits % 10],
        BANDS[exponent.coerceIn(0, 9)],
        GOLD,
    )
}

/** A resistor lying across its two holes, its legs bent down into them. */
internal fun DrawScope.drawResistor(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    inTray: Boolean,
    ctx: RenderCtx,
) {
    val from = pins[Pin.A] ?: return
    val to = pins[Pin.B] ?: return
    seatPins(part, pins, s, inTray)
    leg(from, to, s)
    drawResistorBody(part, mid(from, to), s, ctx)
}
