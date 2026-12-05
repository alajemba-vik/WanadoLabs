package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.strings
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.theme.Ink
import kotlin.math.max
import kotlin.math.min
import kotlinx.serialization.json.JsonElement

/*
 * The reference card beside the bench: the colour code or the circuit symbols.
 */

internal fun cells(card: JsonElement, rect: Rect): List<Pair<String, Rect>> {
    val symbols = card["symbols"].strings()
    val top = rect.top + rect.height * 0.16f
    val cw = rect.width / 2
    val ch = (rect.bottom - top) / max(1, (symbols.size + 1) / 2)
    return symbols.mapIndexed { i, sName ->
        "symbol:$sName" to
            Rect(
                rect.left + (i % 2) * cw,
                top + (i / 2) * ch,
                rect.left + (i % 2 + 1) * cw,
                top + (i / 2 + 1) * ch,
            )
    }
}

/**
 * The paper card beside the bench: the resistor colour code, or the circuit's symbols with the one
 * asked about ([highlight]) ringed.
 */
internal fun DrawScope.drawReferenceCard(
    card: JsonElement,
    rect: Rect,
    highlight: String,
    ctx: RenderCtx,
) {
    drawRoundRect(
        Color.Black.copy(alpha = 0.3f),
        rect.topLeft + Offset(rect.width * 0.02f, rect.width * 0.035f),
        rect.size,
        CornerRadius(rect.width * 0.05f),
    )
    drawRoundRect(Ink.paper, rect.topLeft, rect.size, CornerRadius(rect.width * 0.05f))
    val u = rect.width / 40f
    if (card["type"].str() == "colorcode") {
        label(
            ctx,
            "COLOUR CODE",
            Offset(rect.center.x, rect.top + 3.5f * u),
            2.6f * u,
            Ink.muted,
        )
        for (i in 0..9) {
            val x = rect.left + (if (i < 5) 5f else 23f) * u
            val y = rect.top + (9f + (i % 5) * 7.4f) * u
            drawRoundRect(BANDS[i], Offset(x, y), Size(7f * u, 5f * u), CornerRadius(u))
            if (i == 9 || i == 4)
                drawRoundRect(
                    Ink.line,
                    Offset(x, y),
                    Size(7f * u, 5f * u),
                    CornerRadius(u),
                    style = Stroke(0.3f * u),
                )
            label(ctx, i.toString(), Offset(x + 10.5f * u, y + 2.5f * u), 4f * u, Ink.ink)
        }
        return
    }
    label(ctx, "CIRCUIT", Offset(rect.center.x, rect.top + 3.5f * u), 2.6f * u, Ink.muted)
    for ((id, r) in cells(card, rect)) {
        val c = r.center
        val k = min(r.width, r.height) / 16f
        val stroke = 0.85f * k
        if (id == highlight)
            drawRoundRect(
                Ink.pop,
                r.topLeft + Offset(k, k),
                Size(r.width - 2 * k, r.height - 2 * k),
                CornerRadius(2 * k),
                style = Stroke(0.9f * k),
            )
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(
                Ink.ink,
                c + Offset(x1 * k, y1 * k),
                c + Offset(x2 * k, y2 * k),
                stroke,
                StrokeCap.Round,
            )
        line(-6f, 0f, -3f, 0f)
        line(3f, 0f, 6f, 0f)
        when (id.substringAfter(':')) {
            "battery" -> {
                line(-3f, 0f, -1f, 0f)
                line(1f, 0f, 3f, 0f)
                line(-1f, -3.5f, -1f, 3.5f)
                line(1f, -1.8f, 1f, 1.8f)
            }
            "switch" -> {
                line(-3f, 0f, 2.6f, -2.6f)
                drawCircle(Ink.ink, 0.6f * k, c + Offset(-3f * k, 0f))
                drawCircle(Ink.ink, 0.6f * k, c + Offset(3f * k, 0f))
            }
            "resistor" -> {
                val xs = listOf(-3f, -2.25f, -0.75f, 0.75f, 2.25f, 3f)
                val ys = listOf(0f, -2f, 2f, -2f, 2f, 0f)
                for (i in 0 until 5) line(xs[i], ys[i], xs[i + 1], ys[i + 1])
            }
            "led" -> {
                line(-3f, 0f, -1.6f, 0f)
                line(1.6f, 0f, 3f, 0f)
                line(-1.6f, -2.2f, -1.6f, 2.2f)
                line(-1.6f, -2.2f, 1.6f, 0f)
                line(-1.6f, 2.2f, 1.6f, 0f)
                line(1.6f, -2.2f, 1.6f, 2.2f)
                line(0.6f, -3f, 2.2f, -4.6f)
                line(2.4f, -2.4f, 4f, -4f)
            }
        }
        label(
            ctx,
            id.substringAfter(':').uppercase(),
            Offset(c.x, r.bottom - 2.2f * k),
            1.9f * k,
            Ink.muted,
        )
    }
}
