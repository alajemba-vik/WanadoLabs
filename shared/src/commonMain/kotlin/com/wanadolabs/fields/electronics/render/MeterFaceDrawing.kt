package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.MeterMode
import com.wanadolabs.fields.electronics.MeterText
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.tint
import com.wanadolabs.ui.theme.Fonts
import com.wanadolabs.utils.degrees
import com.wanadolabs.utils.radians
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * The multimeter's face: its LCD and its rotary selector.
 */

/** LCD: a recessed grey-green window with annunciators and seven-segment digits. */
internal fun DrawScope.drawMeterDisplay(
    cam: Camera,
    s: Float,
    ctx: RenderCtx,
    mode: MeterMode,
    reading: String,
) {
    val lcd = Cal.METER_LCD
    val lcdTl = cam.toPx(lcd.x, lcd.y)
    val lcdSize = Size(lcd.w.toFloat() * s, lcd.h.toFloat() * s)
    val glass =
        when {
            mode == MeterMode.OFF -> Color(0xFF7D8676)
            reading in MeterText.WARNINGS -> Color(0xFFD9B4A4)
            else -> Color(0xFFB9C4A6)
        }
    drawRoundRect(
        Color(0xFF050606),
        lcdTl - Offset(1.4f * s, 1.4f * s),
        Size(lcdSize.width + 2.8f * s, lcdSize.height + 2.8f * s),
        CornerRadius(2.6f * s),
    )
    drawRoundRect(
        Brush.verticalGradient(
            listOf(glass.shade(.10f), glass, glass.tint(.08f)),
            lcdTl.y,
            lcdTl.y + lcdSize.height,
        ),
        lcdTl,
        lcdSize,
        CornerRadius(1.5f * s),
    )
    drawRect(
        Color.White.copy(alpha = .10f),
        lcdTl + Offset(s, s),
        Size(lcdSize.width - 2 * s, lcdSize.height * .28f),
    )
    if (mode != MeterMode.OFF) {
        benchText(
            ctx,
            if (mode == MeterMode.CONTINUITY) CONTINUITY_MARK else "DC",
            cam.toPx(lcd.x + 5.5, lcd.y + 3.6),
            3.2f * s,
            LCD_INK,
            FontWeight.Bold,
        )
        if (reading.isNotEmpty() && reading.all { it in '0'..'9' || it == '.' || it == '-' }) {
            meterDigits(reading, lcdTl, lcdSize, s)
            // The unit is the mode's own name, except continuity, which reads in ohms, and the
            // 2 V range, which reads in volts.
            val unit =
                when (mode) {
                    MeterMode.CONTINUITY -> "Ω"
                    MeterMode.VOLTS_2 -> MeterMode.VOLTS.label
                    else -> mode.label
                }
            benchText(
                ctx,
                unit,
                cam.toPx(lcd.x + lcd.w - 5.0, lcd.y + lcd.h - 5.0),
                4.4f * s,
                LCD_INK,
                FontWeight.SemiBold,
            )
        } else
            benchText(
                ctx,
                reading,
                cam.toPx(lcd.x + lcd.w / 2, lcd.y + lcd.h / 2),
                9f * s,
                LCD_INK,
                family = Fonts.readout,
            )
    }
    val body = Cal.METER_BODY
    benchText(
        ctx,
        "DIGITAL MULTIMETER",
        cam.toPx(body.x + body.w / 2, lcd.y + lcd.h + 5.0),
        3.2f * s,
        Color.White.copy(alpha = .72f),
        FontWeight.SemiBold,
    )
}

/** Where each working mode's detent sits on the dial, in degrees, and what is printed there. */
private val DETENT_ANGLE =
    mapOf(
        MeterMode.OFF to -90f,
        MeterMode.VOLTS_2 to -132f,
        MeterMode.VOLTS to -150f,
        MeterMode.MILLIAMPS to 150f,
        MeterMode.CONTINUITY to 78f,
    )

/** How far (degrees) from a working detent a tap on the printed marks still picks it. */
private const val MARK_TAP_SPREAD = 24f

/**
 * The working detent whose printed marks a tap at [at] lands on, or null for a tap on the knob
 * itself (or nowhere near a mark). A tap on "2" (or "200m", next to it) picks the 2 V range, and a
 * tap on "20" (or "600") the 20 V range.
 */
internal fun meterMarkAt(at: Offset, cam: Camera): MeterMode? {
    val offset = at - cam.toPx(Cal.METER_DIAL)
    if (offset.getDistance() < Cal.METER_DIAL_RADIUS.toFloat() * cam.scale) return null
    val degrees = degrees(atan2(offset.y, offset.x))
    return DETENT_ANGLE.entries
        .map { (mode, angle) -> mode to angleBetween(degrees, angle) }
        .filter { it.second <= MARK_TAP_SPREAD }
        .minByOrNull { it.second }
        ?.first
}

/**
 * The working setting whose pointer direction is nearest the direction from the dial's centre to
 * [at], for turning the dial by dragging round it; null right at the centre, which points nowhere.
 */
internal fun meterDetentToward(at: Offset, cam: Camera): MeterMode? {
    val offset = at - cam.toPx(Cal.METER_DIAL)
    if (offset.getDistance() < Cal.METER_DIAL_RADIUS.toFloat() * cam.scale * DIAL_DEAD_CENTRE)
        return null
    val degrees = degrees(atan2(offset.y, offset.x))
    return DETENT_ANGLE.entries.minByOrNull { (_, angle) -> angleBetween(degrees, angle) }?.key
}

/** The share of the dial's radius at its centre where a drag points nowhere yet. */
private const val DIAL_DEAD_CENTRE = .25f

/** The angle between two directions, in degrees, 0 to 180. */
private fun angleBetween(a: Float, b: Float): Float {
    val turn = abs(a - b) % 360f
    return if (turn > 180f) 360f - turn else turn
}

/** The sound-wave mark printed for continuity, on the dial and on the display. */
private const val CONTINUITY_MARK = "•)))"

/**
 * The rotary selector. Only five detents work here (OFF, 2 V and 20 V DC, mA, continuity); the
 * others are printed so the face reads like a real meter.
 */
internal fun DrawScope.drawMeterDial(
    cam: Camera,
    s: Float,
    ctx: RenderCtx,
    mode: MeterMode,
) {
    val dialCenter = cam.toPx(Cal.METER_DIAL)
    val dialRadius = Cal.METER_DIAL_RADIUS.toFloat() * s
    val ring = dialRadius + 6.6f * s
    fun at(degrees: Float, radius: Float = ring) =
        dialCenter + Offset(cos(radians(degrees)), sin(radians(degrees))) * radius
    val printed =
        listOf(
            -168f to "600",
            -150f to "20",
            -132f to "2",
            -114f to "200m",
            -66f to "600",
            -48f to "200",
            12f to "200",
            30f to "2k",
            48f to "20k",
            132f to "200",
            168f to "20",
        )
    for ((degrees, text) in printed) {
        drawLine(
            Color.White.copy(alpha = .55f),
            at(degrees, dialRadius * 1.04f),
            at(degrees, dialRadius * 1.16f),
            .45f * s,
        )
        benchText(
            ctx,
            text,
            at(degrees),
            3.0f * s,
            Color.White.copy(alpha = .78f),
            FontWeight.SemiBold,
        )
    }
    // Each group's heading sits in a corner of the face, clear of the numbers around the dial.
    benchText(
        ctx,
        "V⎓",
        dialCenter + Offset(-22f * s, -21f * s),
        4.4f * s,
        Color.White,
        FontWeight.Bold,
    )
    benchText(
        ctx,
        "V~",
        dialCenter + Offset(22f * s, -22f * s),
        4.4f * s,
        METER_PRINT_YELLOW,
        FontWeight.Bold,
    )
    benchText(
        ctx,
        "Ω",
        dialCenter + Offset(24f * s, 22f * s),
        4.4f * s,
        METER_PRINT_YELLOW,
        FontWeight.Bold,
    )
    benchText(
        ctx,
        "mA",
        dialCenter + Offset(-23f * s, 14f * s),
        3.8f * s,
        Color.White,
        FontWeight.Bold,
    )
    // The working detents, each lit when the knob points at it. V and mA print with the ranges.
    for ((detent, degrees) in DETENT_ANGLE) {
        val lit = detent == mode
        val name =
            when (detent) {
                MeterMode.OFF -> "OFF"
                MeterMode.CONTINUITY -> CONTINUITY_MARK
                else -> null
            }
        if (name != null)
            benchText(
                ctx,
                name,
                at(degrees),
                3.4f * s,
                if (lit) METER_PRINT_YELLOW else Color.White.copy(alpha = .82f),
                FontWeight.Bold,
            )
        if (lit) drawCircle(METER_PRINT_YELLOW, .9f * s, at(degrees, dialRadius * 1.1f))
    }
    drawKnob(dialCenter, dialRadius, s, DETENT_ANGLE.getValue(mode), ::at)
}

/** The knob: a ridged black disc with a raised yellow pointer at [degrees]. */
private fun DrawScope.drawKnob(
    dialCenter: Offset,
    dialRadius: Float,
    s: Float,
    degrees: Float,
    at: (Float, Float) -> Offset,
) {
    drawCircle(
        Color.Black.copy(alpha = .45f),
        dialRadius * 1.02f,
        dialCenter + Offset(.6f * s, 1.2f * s),
    )
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFF3A3F3C), Color(0xFF101211)),
            dialCenter - Offset(dialRadius * .3f, dialRadius * .3f),
            dialRadius * 1.3f,
        ),
        dialRadius,
        dialCenter,
    )
    for (i in 0 until 24) {
        val ridge = i * 15f
        drawLine(
            Color.White.copy(alpha = .07f),
            at(ridge, dialRadius * .86f),
            at(ridge, dialRadius * .98f),
            .5f * s,
        )
    }
    val dir = Offset(cos(radians(degrees)), sin(radians(degrees)))
    val normal = Offset(-dir.y, dir.x)
    val tip = dialCenter + dir * (dialRadius * .88f)
    val tail = dialCenter - dir * (dialRadius * .62f)
    val shoulder = dialCenter + dir * (dialRadius * .40f)
    val pointer =
        Path().apply {
            moveTo(tip.x, tip.y)
            for (corner in
                listOf(
                    shoulder + normal * (dialRadius * .30f),
                    shoulder + normal * (dialRadius * .13f),
                    tail + normal * (dialRadius * .13f),
                    tail - normal * (dialRadius * .13f),
                    shoulder - normal * (dialRadius * .13f),
                    shoulder - normal * (dialRadius * .30f),
                )) lineTo(corner.x, corner.y)
            close()
        }
    translate(.4f * s, .8f * s) { drawPath(pointer, Color.Black.copy(alpha = .5f)) }
    drawPath(
        pointer,
        Brush.linearGradient(
            listOf(METER_PRINT_YELLOW.tint(.25f), METER_PRINT_YELLOW.shade(.12f)),
            tail,
            tip,
        ),
    )
}

/** Which of the seven segments (bit 0 top, clockwise, bit 6 middle) light for each digit. */
private val DIGIT_SEGMENTS = intArrayOf(63, 6, 91, 79, 102, 109, 125, 7, 127, 111)
private const val MINUS_SEGMENTS = 64

/** Draws [reading] in seven-segment digits across the LCD; a '.' takes a third of a digit. */
private fun DrawScope.meterDigits(
    reading: String,
    origin: Offset,
    lcd: Size,
    s: Float,
) {
    val slots = reading.sumOf { if (it == '.') 0.36 else 1.0 }.toFloat()
    val step = min(7.5f * s, (lcd.width - 15f * s) / slots)
    val y = origin.y + 5f * s
    val height = 12f * s
    var x = origin.x + (lcd.width - 8f * s - step * slots) / 2
    for (char in reading) {
        if (char == '.') {
            drawCircle(LCD_INK, .9f * s, Offset(x, y + height))
            x += step * .36f
            continue
        }
        val w = step * .66f
        val middle = y + height / 2
        val bottom = y + height
        val bits = if (char == '-') MINUS_SEGMENTS else DIGIT_SEGMENTS[char - '0']
        fun segment(
            bit: Int,
            from: Offset,
            to: Offset,
        ) {
            if ((bits and (1 shl bit)) != 0) drawLine(LCD_INK, from, to, 1.5f * s, StrokeCap.Round)
        }
        segment(0, Offset(x, y), Offset(x + w, y))
        segment(1, Offset(x + w, y), Offset(x + w, middle))
        segment(2, Offset(x + w, middle), Offset(x + w, bottom))
        segment(3, Offset(x, bottom), Offset(x + w, bottom))
        segment(4, Offset(x, middle), Offset(x, bottom))
        segment(5, Offset(x, y), Offset(x, middle))
        segment(6, Offset(x, middle), Offset(x + w, middle))
        x += step
    }
}
