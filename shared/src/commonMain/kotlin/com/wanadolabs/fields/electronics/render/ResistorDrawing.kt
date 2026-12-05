package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.wanadolabs.core.json.get
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.softShadowOval
import kotlin.math.roundToInt

/*
 * A resistor body with its colour bands.
 */

/**
 * A carbon-film resistor: a beige body with bulged end caps and a slimmer middle, and colour bands
 * that wrap round it, so they are shaded with the body. Warm-tinted when it overheats.
 */
internal fun DrawScope.drawResistorBody(part: Part, c: Offset, s: Float, ctx: RenderCtx) {
    val l = Cal.RESISTOR_BODY_L.toFloat() * s
    val d = Cal.RESISTOR_BODY_D.toFloat() * s
    val hot = ctx.facts[part.id + ".overheating"] == true
    val base = if (hot) Color(0xFFD99464) else Color(0xFFE6D0A4)
    softShadowOval(c, l * .46f, d * .42f, 1.2f, s, .55f)
    val neck = d * .80f
    val capW = l * .26f
    val body =
        Path().apply {
            addOval(Rect(c.x - l / 2, c.y - d / 2, c.x - l / 2 + capW, c.y + d / 2))
            addOval(Rect(c.x + l / 2 - capW, c.y - d / 2, c.x + l / 2, c.y + d / 2))
            addRect(
                Rect(
                    c.x - l / 2 + capW * .45f,
                    c.y - neck / 2,
                    c.x + l / 2 - capW * .45f,
                    c.y + neck / 2,
                )
            )
        }
    drawPath(body, roundLit(base, c.y - d / 2, c.y + d / 2))
    val ohms = part.num["ohms"] ?: 470.0
    var v = ohms
    var exp = 0
    while (v >= 100) {
        v /= 10
        exp++
    }
    val digits = v.roundToInt()
    val bands =
        listOf(
            BANDS[(digits / 10).coerceIn(0, 9)],
            BANDS[digits % 10],
            BANDS[exp.coerceIn(0, 9)],
            GOLD,
        )
    val bw = l * .085f
    listOf(-.34f, -.17f, -.02f, .30f).forEachIndexed { i, fx ->
        val x = c.x + fx * l
        val hh = if (kotlin.math.abs(fx) > .26f) d * .94f else neck
        drawRect(
            roundLit(bands[i], c.y - hh / 2, c.y + hh / 2),
            Offset(x - bw / 2, c.y - hh / 2),
            Size(bw, hh),
        )
    }
    drawLine(
        Color.White.copy(alpha = .38f),
        Offset(c.x - l * .40f, c.y - d * .26f),
        Offset(c.x + l * .40f, c.y - d * .26f),
        d * .12f,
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
    val a = pins["a"] ?: return
    val b = pins["b"] ?: return
    if (cam != null) {
        if (part.pins["a"] != null) seat(a, s)
        if (part.pins["b"] != null) seat(b, s)
    }
    leg(a, b, s)
    drawResistorBody(part, mid(a, b), s, ctx)
}
