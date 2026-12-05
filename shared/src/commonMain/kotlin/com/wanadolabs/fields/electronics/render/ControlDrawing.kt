package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.core.json.get
import com.wanadolabs.core.scene.Part
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.softShadowOval
import com.wanadolabs.ui.bench.tint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The controls a learner operates: the slide switch, the push button and the potentiometer.
 */

internal fun DrawScope.drawSwitch(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?) {
    val c = pins["p2"] ?: return
    if (cam != null) for ((n, p) in pins) if (part.pins[n] != null) seat(p, s)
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
        Color(0xFF1C1E22),
        slot,
        Size(5.8f * s, 1.9f * s),
        CornerRadius(.3f * s),
    )
    val knob = c + Offset(if (part.flag("pos")) 1.45f * s else -1.45f * s, 0f)
    softShadow(
        knob - Offset(1.3f * s, 1.3f * s),
        Size(2.6f * s, 2.6f * s),
        .4f * s,
        1.5f,
        s,
    )
    drawRoundRect(
        roundLit(BODY, knob.y - 1.3f * s, knob.y + 1.3f * s),
        knob - Offset(1.3f * s, 1.3f * s),
        Size(2.6f * s, 2.6f * s),
        CornerRadius(.4f * s),
    )
    for (i in -1..1) drawLine(
        Color.White.copy(alpha = .14f),
        knob + Offset(i * .65f * s, -.9f * s),
        knob + Offset(i * .65f * s, .9f * s),
        .22f * s,
    )
}

internal fun DrawScope.drawButton(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?) {
    val c = center(pins)
    if (cam != null) for ((n, p) in pins) if (part.pins[n] != null) seat(p, s)
    for (p in pins.values) leg(p, c + (p - c) * .55f, s)
    val down = part.flag("pressed")
    val base = 6.2f * s
    softShadow(c - Offset(base / 2, base / 2), Size(base, base), .6f * s, 3.5f, s)
    drawRoundRect(
        BODY.shade(.3f),
        c - Offset(base / 2, base / 2) + Offset(0f, .7f * s),
        Size(base, base),
        CornerRadius(.6f * s),
    )
    drawRoundRect(
        roundLit(BODY, c.y - base / 2, c.y + base / 2),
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
    val pr = (if (down) 1.55f else 1.85f) * s
    if (!down) softShadowOval(c, pr, pr, 1.2f, s, .8f)
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFF55504A), Color(0xFF2A2724), Color(0xFF151311)),
            c - Offset(pr * .35f, pr * .4f),
            pr * 1.5f,
        ),
        pr,
        c,
    )
    if (!down)
        drawCircle(
            Color.White.copy(alpha = .16f),
            pr * .32f,
            c - Offset(pr * .32f, pr * .36f),
        )
}

internal fun DrawScope.drawPot(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?) {
    val p2 = pins["p2"] ?: return
    if (cam != null) for ((n, p) in pins) if (part.pins[n] != null) seat(p, s)
    val c = p2 + Offset(0f, -3.2f * s)
    for (p in pins.values) leg(p, Offset(p.x, c.y + 3.6f * s), s)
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
    val rr = 3.7f * s
    softShadowOval(c, rr, rr, .8f, s, .7f)
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFFFFFFF), Color(0xFFEDEAE3), Color(0xFFC9C4BA)),
            c - Offset(rr * .3f, rr * .35f),
            rr * 1.4f,
        ),
        rr,
        c,
    )
    val ang = ((-225.0 + (part.num["p"] ?: 0.5) * 270.0) * PI / 180.0).toFloat()
    val u = Offset(cos(ang), sin(ang))
    val n = Offset(-u.y, u.x)
    drawLine(
        Color(0xFF8E887D),
        c - u * (rr * .78f),
        c + u * (rr * .78f),
        .75f * s,
        StrokeCap.Round,
    )
    drawLine(
        Color(0xFF8E887D),
        c - n * (rr * .48f),
        c + n * (rr * .48f),
        .6f * s,
        StrokeCap.Round,
    )
    drawCircle(TRIMMER.shade(.2f), .45f * s, c + u * (rr * .62f))
}
