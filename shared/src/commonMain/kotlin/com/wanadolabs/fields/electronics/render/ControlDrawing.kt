package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.DEFAULT_POT_POSITION
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.softShadowOval
import com.wanadolabs.ui.bench.tint
import com.wanadolabs.utils.radians
import kotlin.math.cos
import kotlin.math.sin

/*
 * The controls a learner operates: the slide switch, the push button and the potentiometer.
 */

/** A slide switch: a steel body with the knob at the side it joins. */
internal fun DrawScope.drawSwitch(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    inTray: Boolean,
) {
    val c = pins[Pin.P2] ?: return
    seatPins(part, pins, s, inTray)
    val w = 8.6f * s
    val h = 4.4f * s
    val tl = c - Offset(w / 2, h / 2)
    softShadow(tl, Size(w, h), .5f * s, 3f, s)
    drawRoundRect(
        METAL.shade(.42f),
        tl + Offset(0f, .8f * s),
        Size(w, h),
        CornerRadius(.5f * s),
    )
    drawRoundRect(
        metalBrush(tl, tl + Offset(w, h)),
        tl,
        Size(w, h),
        CornerRadius(.5f * s),
    )
    for (x in listOf(-3.6f, 3.6f)) drawCircle(
        Color.Black.copy(alpha = .35f),
        .38f * s,
        c + Offset(x * s, 0f),
    )
    val slot = Offset(c.x - 2.9f * s, c.y - .95f * s)
    drawRoundRect(
        Color(0xFF1C1E22), // the dark slot the knob runs in
        slot,
        Size(5.8f * s, 1.9f * s),
        CornerRadius(.3f * s),
    )
    val knob = c + Offset(if (part.flag(PartKey.SWITCH_SIDE)) 1.45f * s else -1.45f * s, 0f)
    val knobHalf = 1.3f * s
    val knobTopLeft = knob - Offset(knobHalf, knobHalf)
    val knobSize = Size(2 * knobHalf, 2 * knobHalf)
    softShadow(knobTopLeft, knobSize, .4f * s, 1.5f, s)
    drawRoundRect(
        roundLit(BLACK_PLASTIC, knob.y - knobHalf, knob.y + knobHalf),
        knobTopLeft,
        knobSize,
        CornerRadius(.4f * s),
    )
    for (i in -1..1) drawLine(
        Color.White.copy(alpha = .14f),
        knob + Offset(i * .65f * s, -.9f * s),
        knob + Offset(i * .65f * s, .9f * s),
        .22f * s,
    )
}

/** A tactile push button: four legs, a square body and a round cap that sinks when pressed. */
internal fun DrawScope.drawButton(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    inTray: Boolean,
) {
    val c = center(pins.values)
    seatPins(part, pins, s, inTray)
    for (foot in pins.values) leg(foot, c + (foot - c) * .55f, s)
    val down = part.flag(PartKey.PRESSED)
    val base = 6.2f * s
    softShadow(c - Offset(base / 2, base / 2), Size(base, base), .6f * s, 3.5f, s)
    drawRoundRect(
        BLACK_PLASTIC.shade(.3f),
        c - Offset(base / 2, base / 2) + Offset(0f, .7f * s),
        Size(base, base),
        CornerRadius(.6f * s),
    )
    drawRoundRect(
        roundLit(BLACK_PLASTIC, c.y - base / 2, c.y + base / 2),
        c - Offset(base / 2, base / 2),
        Size(base, base),
        CornerRadius(.6f * s),
    )
    val plate = 5.0f * s
    drawRoundRect(
        metalBrush(c - Offset(plate / 2, plate / 2), c + Offset(plate / 2, plate / 2)),
        c - Offset(plate / 2, plate / 2),
        Size(plate, plate),
        CornerRadius(.35f * s),
    )
    for (dx in listOf(-1.8f, 1.8f)) for (dy in listOf(-1.8f, 1.8f)) drawCircle(
        Color.Black.copy(alpha = .30f),
        .28f * s,
        c + Offset(dx * s, dy * s),
    )
    val capRadius = (if (down) 1.55f else 1.85f) * s
    if (!down) softShadowOval(c, capRadius, capRadius, 1.2f, s, .8f)
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFF55504A), Color(0xFF2A2724), Color(0xFF151311)),
            c - Offset(capRadius * .35f, capRadius * .4f),
            capRadius * 1.5f,
        ),
        capRadius,
        c,
    )
    if (!down)
        drawCircle(
            Color.White.copy(alpha = .16f),
            capRadius * .32f,
            c - Offset(capRadius * .32f, capRadius * .36f),
        )
}

/** A trimmer potentiometer: a blue square body and a white rotor turned to the wiper position. */
internal fun DrawScope.drawPot(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    inTray: Boolean,
) {
    val wiper = pins[Pin.P2] ?: return
    seatPins(part, pins, s, inTray)
    val c = wiper + Offset(0f, -Cal.POT_LIFT.toFloat() * s)
    for (foot in pins.values) leg(foot, Offset(foot.x, c.y + 3.6f * s), s)
    val w = 9.5f * s
    val tl = c - Offset(w / 2, w / 2)
    softShadow(tl, Size(w, w), .8f * s, 4f, s)
    drawRoundRect(
        TRIMMER.shade(.38f),
        tl + Offset(0f, .9f * s),
        Size(w, w),
        CornerRadius(.8f * s),
    )
    drawRoundRect(
        Brush.linearGradient(
            listOf(TRIMMER.tint(.22f), TRIMMER, TRIMMER.shade(.18f)),
            tl,
            tl + Offset(w, w),
        ),
        tl,
        Size(w, w),
        CornerRadius(.8f * s),
    )
    drawRoundRect(
        Color.White.copy(alpha = .18f),
        tl + Offset(.4f * s, .4f * s),
        Size(w - .8f * s, w - .8f * s),
        CornerRadius(.6f * s),
        style = Stroke(.25f * s),
    )
    // The white rotor with its screwdriver slot, turned to the knob position.
    val rotorRadius = 3.7f * s
    softShadowOval(c, rotorRadius, rotorRadius, .8f, s, .7f)
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFFFFFFF), Color(0xFFEDEAE3), Color(0xFFC9C4BA)),
            c - Offset(rotorRadius * .3f, rotorRadius * .35f),
            rotorRadius * 1.4f,
        ),
        rotorRadius,
        c,
    )
    // The rotor sweeps 270°, from lower left (0) to lower right (1).
    val position = part.numbers[PartKey.POSITION] ?: DEFAULT_POT_POSITION
    val angle = radians((-225.0 + position * 270.0).toFloat())
    val along = Offset(cos(angle), sin(angle))
    val across = Offset(-along.y, along.x)
    val slotColor = Color(0xFF8E887D) // the screwdriver slot's shadowed walls
    drawLine(
        slotColor,
        c - along * (rotorRadius * .78f),
        c + along * (rotorRadius * .78f),
        .75f * s,
        StrokeCap.Round,
    )
    drawLine(
        slotColor,
        c - across * (rotorRadius * .48f),
        c + across * (rotorRadius * .48f),
        .6f * s,
        StrokeCap.Round,
    )
    drawCircle(TRIMMER.shade(.2f), .45f * s, c + along * (rotorRadius * .62f))
}
