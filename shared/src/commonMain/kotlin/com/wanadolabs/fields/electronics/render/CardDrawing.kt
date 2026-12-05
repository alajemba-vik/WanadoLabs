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
import com.wanadolabs.fields.electronics.ElectronicsPart as Type
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.theme.Ink
import kotlin.math.max
import kotlin.math.min
import kotlinx.serialization.json.JsonElement

/*
 * The reference card beside the bench: the colour code or the circuit symbols.
 */

/** The card "type" values lab files use. */
internal const val CARD_DIAGRAM = "diagram"
internal const val CARD_COLOR_CODE = "colorcode"

/** A pick step names a symbol on the card as "symbol:<name>", e.g. "symbol:led". */
private const val SYMBOL_PREFIX = "symbol:"

/** The symbols of a diagram card laid out two to a row, each with the id a pick step taps. */
internal fun cells(card: JsonElement, rect: Rect): List<Pair<String, Rect>> {
    val symbols = card["symbols"].strings()
    val top = rect.top + rect.height * 0.16f
    val cellW = rect.width / 2
    val cellH = (rect.bottom - top) / max(1, (symbols.size + 1) / 2)
    return symbols.mapIndexed { i, symbol ->
        SYMBOL_PREFIX + symbol to
            Rect(
                rect.left + (i % 2) * cellW,
                top + (i / 2) * cellH,
                rect.left + (i % 2 + 1) * cellW,
                top + (i / 2 + 1) * cellH,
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
    val u = rect.width / 40f // the card is 40 units wide
    if (card["type"].str() == CARD_COLOR_CODE) {
        benchText(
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
            benchText(ctx, i.toString(), Offset(x + 10.5f * u, y + 2.5f * u), 4f * u, Ink.ink)
        }
        return
    }
    benchText(ctx, "CIRCUIT", Offset(rect.center.x, rect.top + 3.5f * u), 2.6f * u, Ink.muted)
    for ((id, cell) in cells(card, rect)) {
        val symbol = id.removePrefix(SYMBOL_PREFIX)
        drawSymbol(symbol, cell, ringed = id == highlight)
        benchText(
            ctx,
            symbol.uppercase(),
            Offset(cell.center.x, cell.bottom - 2.2f * min(cell.width, cell.height) / 16f),
            1.9f * min(cell.width, cell.height) / 16f,
            Ink.muted,
        )
    }
}

/**
 * One circuit symbol in [cell]. Symbols are named after the part they stand for. Drawn on a 16-unit
 * grid; [ringed] marks the one asked about.
 */
private fun DrawScope.drawSymbol(symbol: String, cell: Rect, ringed: Boolean) {
    val center = cell.center
    val unit = min(cell.width, cell.height) / 16f
    if (ringed)
        drawRoundRect(
            Ink.pop,
            cell.topLeft + Offset(unit, unit),
            Size(cell.width - 2 * unit, cell.height - 2 * unit),
            CornerRadius(2 * unit),
            style = Stroke(0.9f * unit),
        )
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(
            Ink.ink,
            center + Offset(x1 * unit, y1 * unit),
            center + Offset(x2 * unit, y2 * unit),
            0.85f * unit,
            StrokeCap.Round,
        )
    line(-6f, 0f, -3f, 0f)
    line(3f, 0f, 6f, 0f)
    when (symbol) {
        Type.BATTERY -> {
            line(-3f, 0f, -1f, 0f)
            line(1f, 0f, 3f, 0f)
            line(-1f, -3.5f, -1f, 3.5f)
            line(1f, -1.8f, 1f, 1.8f)
        }
        Type.SWITCH -> {
            line(-3f, 0f, 2.6f, -2.6f)
            drawCircle(Ink.ink, 0.6f * unit, center + Offset(-3f * unit, 0f))
            drawCircle(Ink.ink, 0.6f * unit, center + Offset(3f * unit, 0f))
        }
        Type.RESISTOR -> {
            val xs = listOf(-3f, -2.25f, -0.75f, 0.75f, 2.25f, 3f)
            val ys = listOf(0f, -2f, 2f, -2f, 2f, 0f)
            for (i in 0 until 5) line(xs[i], ys[i], xs[i + 1], ys[i + 1])
        }
        Type.LED -> {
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
}
