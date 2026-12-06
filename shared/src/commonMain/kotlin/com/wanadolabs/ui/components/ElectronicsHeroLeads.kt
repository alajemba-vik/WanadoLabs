package com.wanadolabs.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate

/*
 * The two jumper leads of Home's Electronics hero, drawn in the picture's own pixels. Where their
 * plugs are at each moment is the hero's job (ElectronicsHero); how a lead looks is this file's.
 */

/** The colours of one jumper lead, from the illustration. */
private class LeadColors(
    val shadow: Color,
    val body: Color,
    val shine: Color,
    val connector: Color,
)

/** The hero's two jumper leads: their colours and the way each cable runs to its plug. */
internal enum class HeroLead(
    private val colors: LeadColors,
    private val pathTo: (tip: Offset) -> Path,
) {
    /**
     * From battery plus over the top of the board and down to its plug. The control points follow
     * the lead in the picture.
     */
    Orange(
        LeadColors(Color(0xFF88532F), Color(0xFFE99640), Color(0xFFFFD38B), Color(0xFFB7824E)),
        { tip ->
            Path().apply {
                moveTo(733.5f, 96f)
                cubicTo(672f, -1.5f, 265.5f, 1.5f, 266.25f, 263.25f)
                val end = tip - Offset(0f, Lead.WIRE_END_ABOVE_TIP)
                cubicTo(267f, 369f, tip.x - 67.5f, tip.y - 126f, end.x, end.y)
            }
        },
    ),

    /**
     * From battery minus round the right of the board and down to its plug. The control points
     * follow the lead in the picture.
     */
    Purple(
        LeadColors(Color(0xFF432B55), Color(0xFF76538C), Color(0xFFB69BCE), Color(0xFF80618E)),
        { tip ->
            Path().apply {
                moveTo(836.25f, 133.5f)
                cubicTo(1008.75f, 105.75f, 1017.75f, 303.75f, 922.5f, 342.75f)
                val end = tip - Offset(0f, Lead.WIRE_END_ABOVE_TIP)
                cubicTo(862.5f, 369f, tip.x + 37.5f, tip.y - 108.75f, end.x, end.y)
            }
        },
    );

    /** This lead: a shadowed cable with a shine, its plug and metal pin at [tip]. */
    fun draw(
        scope: DrawScope,
        tip: Offset,
    ) =
        with(scope) {
            val path = pathTo(tip)
            drawPath(path, colors.shadow, style = Stroke(Lead.SHADOW_WIDTH, cap = StrokeCap.Round))
            drawPath(path, colors.body, style = Stroke(Lead.BODY_WIDTH, cap = StrokeCap.Round))
            translate(Lead.SHINE_SHIFT.x, Lead.SHINE_SHIFT.y) {
                drawPath(
                    path,
                    colors.shine.copy(alpha = Lead.SHINE_ALPHA),
                    style = Stroke(Lead.SHINE_WIDTH, cap = StrokeCap.Round),
                )
            }
            val plugLeft = tip.x - Lead.PLUG.width / 2f
            drawRoundRect(
                Brush.horizontalGradient(
                    listOf(colors.shadow, colors.connector, colors.shadow),
                    plugLeft,
                    plugLeft + Lead.PLUG.width,
                ),
                Offset(plugLeft, tip.y - Lead.PLUG_TOP_ABOVE_TIP),
                Lead.PLUG,
                CornerRadius(Lead.PLUG_CORNER, Lead.PLUG_CORNER),
            )
            drawLine(
                CONNECTOR_PIN,
                Offset(tip.x, tip.y - Lead.PIN_LENGTH),
                tip,
                Lead.PIN_WIDTH,
                StrokeCap.Round,
            )
        }
}

/** A jumper lead's cable, plug and pin, in the picture's pixels. */
private object Lead {
    const val SHADOW_WIDTH = 17.25f
    const val BODY_WIDTH = 13.5f
    const val SHINE_WIDTH = 3f
    const val SHINE_ALPHA = .72f
    /** The shine sits up and to the left, towards the light. */
    val SHINE_SHIFT = Offset(-1.5f, -2.25f)
    val PLUG = Size(19.5f, 30f)
    const val PLUG_CORNER = 6f
    const val PLUG_TOP_ABOVE_TIP = 39.75f
    const val PIN_LENGTH = 9.75f
    const val PIN_WIDTH = 6.75f
    /** The cable ends inside its plug, this far above the pin's tip. */
    const val WIRE_END_ABOVE_TIP = 33.75f
}

/** The leads' metal pins, the illustration's own colour. */
private val CONNECTOR_PIN = Color(0xFFC2B9BA)
