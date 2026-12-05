package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.graphics.Color
import com.wanadolabs.fields.electronics.DEFAULT_JUMPER_COLOR
import com.wanadolabs.fields.electronics.DEFAULT_LED_COLOR

/*
 * The colours of the electronics bench: the board, the parts and their materials.
 */

internal val BOARD = Color(0xFFF3F0E8) // white ABS, a touch warm

internal val HOLE = Color(0xFF2A2522)

internal val HOLE_RIM = Color(0xFFDCD5C8) // the chamfer around each hole

internal val HOLE_CLIP = Color(0xFF9A9894).copy(alpha = .55f) // the spring clip glinting inside

internal val PRINT = Color(0xFF9A9389)

internal val RAIL_RED = Color(0xFFD04A3E)

internal val RAIL_BLUE = Color(0xFF3D63C4)

internal val TIN = Color(0xFFCDD1D6)

internal val BATTERY = Color(0xFF25282F)

internal val BATTERY_LABEL = Color(0xFFF2B53A)

internal val SNAP = Color(0xFF2A2B30)

internal val TRIMMER = Color(0xFF2F62C8)

internal val HOLSTER = Color(0xFFF2B92E) // the rubber holster of a bench multimeter

internal val LCD_INK = Color(0xFF1C211B) // segments on the meter's LCD

internal val METER_FACE = Color(0xFF161918) // the meter's black front panel

internal val METER_PRINT_YELLOW = Color(0xFFF5C518) // ranges and the selector pointer

internal val METAL = Color(0xFFC3C8D0)

internal val METAL_DARK = Color(0xFF8D949E)

internal val BODY = Color(0xFF22262D)

/** Wire insulation by the colour name lab files use. */
internal val WIRES =
    mapOf(
        "yellow" to Color(0xFFE3B622),
        "green" to Color(0xFF2F9E5B),
        "white" to Color(0xFFE8E8E8),
        "black" to Color(0xFF22262D),
        "red" to Color(0xFFD3312B),
    )

internal fun wireColor(name: String?): Color = WIRES[name] ?: WIRES.getValue(DEFAULT_JUMPER_COLOR)

/** The resistor colour code, 0 (black) to 9 (white). */
internal val BANDS =
    listOf(
        Color(0xFF141414),
        Color(0xFF7B4A2A),
        Color(0xFFD12B2B),
        Color(0xFFEF7D1A),
        Color(0xFFF2D21B),
        Color(0xFF2E9E4F),
        Color(0xFF2B5FD1),
        Color(0xFF7D3FC0),
        Color(0xFF8A8A8A),
        Color(0xFFF2F2F2),
    )

internal val GOLD = Color(0xFFC9A43A) // a resistor's tolerance band

/** LED epoxy by the colour name lab files use. */
internal val LED_COLORS =
    mapOf(
        "red" to Color(0xFFE02A22),
        "green" to Color(0xFF2FBF5B),
        "blue" to Color(0xFF2E6BFF),
        "yellow" to Color(0xFFF2D21B),
        "white" to Color(0xFFF2F2F2),
    )

internal fun ledColor(name: String?): Color =
    LED_COLORS[name] ?: LED_COLORS.getValue(DEFAULT_LED_COLOR)
