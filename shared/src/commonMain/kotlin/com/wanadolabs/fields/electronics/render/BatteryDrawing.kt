package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.fields.electronics.sim.Breadboard
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.softShadowOval
import com.wanadolabs.ui.bench.tint
import com.wanadolabs.ui.theme.Ink
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The 9 V battery and the snap connector that clips onto it.
 */

/**
 * A shorted battery heats up: a steady red-orange heat haze around it, drawn under the battery, so
 * the short is seen where it does harm and not only read in the panel. It does not pulse, so it
 * needs no still version.
 */
internal fun DrawScope.drawShortHeat(cam: Camera, s: Float) {
    val tl = cam.toPx(Breadboard.BATTERY_X, Breadboard.BATTERY_Y)
    val size = Size(Breadboard.BATTERY_W.toFloat() * s, Breadboard.BATTERY_H.toFloat() * s)
    val c = tl + Offset(size.width / 2, size.height / 2)
    val radius = maxOf(size.width, size.height) * .85f
    drawCircle(
        Brush.radialGradient(
            listOf(SHORT_HEAT.copy(alpha = .55f), SHORT_HEAT.copy(alpha = .25f), Color.Transparent),
            c,
            radius,
        ),
        radius,
        c,
    )
}

/** The colour of a shorted battery's heat. */
private val SHORT_HEAT = Color(0xFFFF4A1C)

/**
 * A 9 V battery lying on the mat, terminals up the screen: the small round stud is + and the larger
 * hexagonal socket is −, exactly as on a real one, so learners can tell them apart on sight.
 */
internal fun DrawScope.drawBattery(
    cam: Camera,
    ctx: RenderCtx,
    s: Float,
) {
    val tl = cam.toPx(Breadboard.BATTERY_X, Breadboard.BATTERY_Y)
    val w = Breadboard.BATTERY_W.toFloat() * s
    val h = Breadboard.BATTERY_H.toFloat() * s
    val corner = CornerRadius(2.4f * s)
    softShadow(tl, Size(w, h), 2.4f * s, 9f, s)
    drawRoundRect(BATTERY.shade(.5f), tl + Offset(0f, 2.2f * s), Size(w, h), corner)
    drawRoundRect(
        Brush.horizontalGradient(
            listOf(BATTERY.tint(.20f), BATTERY.tint(.07f), BATTERY, BATTERY.shade(.30f)),
            tl.x,
            tl.x + w,
        ),
        tl,
        Size(w, h),
        corner,
    )
    // The printed label band, wrapping the body.
    val bandTop = tl.y + h * .40f
    val bandH = h * .40f
    drawRect(
        Brush.horizontalGradient(
            listOf(
                BATTERY_LABEL.tint(.18f),
                BATTERY_LABEL,
                BATTERY_LABEL.shade(.10f),
                BATTERY_LABEL.shade(.30f),
            ),
            tl.x,
            tl.x + w,
        ),
        Offset(tl.x, bandTop),
        Size(w, bandH),
    )
    // The crimped metal top plate that carries the terminals.
    val plateH = 5.4f * s
    drawRoundRect(metalBrush(tl, tl + Offset(w, 0f)), tl, Size(w, plateH), corner)
    drawRect(
        metalBrush(tl, tl + Offset(w, 0f)),
        tl + Offset(0f, plateH * .5f),
        Size(w, plateH * .5f),
    )
    drawLine(
        Color.Black.copy(alpha = .35f),
        tl + Offset(0f, plateH),
        tl + Offset(w, plateH),
        .35f * s,
    )
    drawLine(
        Color.White.copy(alpha = .35f),
        tl + Offset(0f, plateH + .35f * s),
        tl + Offset(w, plateH + .35f * s),
        .25f * s,
    )
    // + : small round stud.
    val plus = cam.toPx(Breadboard.BATTERY_PLUS_AT)
    softShadowOval(plus, 2.1f * s, 2.1f * s, 1.2f, s)
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFF4F5F7), Color(0xFFC3C7CE), Color(0xFF7D838C)),
            plus - Offset(.7f * s, .8f * s),
            2.6f * s,
        ),
        2.05f * s,
        plus,
    )
    drawCircle(Color.Black.copy(alpha = .25f), 2.05f * s, plus, style = Stroke(.25f * s))
    // − : larger hexagonal socket.
    val minus = cam.toPx(Breadboard.BATTERY_MINUS_AT)
    val hex =
        Path().apply {
            for (i in 0 until 6) {
                val angle = (PI / 6 + i * PI / 3).toFloat()
                val corner = minus + Offset(cos(angle), sin(angle)) * (3.1f * s)
                if (i == 0) moveTo(corner.x, corner.y) else lineTo(corner.x, corner.y)
            }
            close()
        }
    softShadowOval(minus, 3f * s, 3f * s, 1.2f, s)
    drawPath(hex, metalBrush(minus - Offset(3f * s, 3f * s), minus + Offset(3f * s, 3f * s)))
    drawPath(hex, Color.Black.copy(alpha = .28f), style = Stroke(.25f * s))
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFF2C2C30), Color(0xFF55585E)),
            minus + Offset(.4f * s, .5f * s),
            1.8f * s,
        ),
        1.55f * s,
        minus,
    )
    // Polarity printed under each terminal, as real batteries carry it.
    for ((sign, terminal) in
        listOf("+" to Breadboard.BATTERY_PLUS_AT, "−" to Breadboard.BATTERY_MINUS_AT)) benchText(
        ctx,
        sign,
        cam.toPx(terminal.x, Breadboard.BATTERY_Y + 8.4),
        3.4f * s,
        Ink.paper.copy(alpha = .9f),
    )
    benchText(
        ctx,
        "9V",
        Offset(tl.x + w / 2, bandTop + bandH * .42f),
        8.5f * s,
        BATTERY,
        FontWeight.ExtraBold,
    )
    benchText(
        ctx,
        "ALKALINE",
        Offset(tl.x + w / 2, bandTop + bandH * .78f),
        2.3f * s,
        BATTERY.copy(alpha = .8f),
        FontWeight.Bold,
    )
    // A long, soft reflection down the rounded left edge.
    drawRoundRect(
        Color.White.copy(alpha = .08f),
        tl + Offset(1.5f * s, plateH + 1.5f * s),
        Size(2.2f * s, h - plateH - 4f * s),
        CornerRadius(1.1f * s),
    )
}

/**
 * A 9 V battery snap in moulded black plastic. Its two press-studs line up with the battery's
 * terminals; the one over the small + stud is smaller, the one over the large − socket larger.
 */
internal fun DrawScope.drawSnap(
    c: Offset,
    w: Float,
    h: Float,
    s: Float,
) {
    val tl = c - Offset(w / 2, h / 2)
    val corner = CornerRadius(h * .42f)
    softShadow(tl, Size(w, h), h * .42f, 3.5f, s)
    drawRoundRect(SNAP.shade(.45f), tl + Offset(0f, 1.0f * s), Size(w, h), corner)
    // A flat moulded top: an even matte face with a crisp lit bevel, not a rounded capsule.
    drawRoundRect(
        Brush.linearGradient(
            listOf(SNAP.tint(.10f), SNAP, SNAP.shade(.08f)),
            tl,
            tl + Offset(w, h),
        ),
        tl,
        Size(w, h),
        corner,
    )
    drawRoundRect(
        Color.White.copy(alpha = .16f),
        tl + Offset(.25f * s, .25f * s),
        Size(w - .5f * s, h - .5f * s),
        corner,
        style = Stroke(.3f * s),
    )
    drawRoundRect(
        SNAP.shade(.25f),
        tl + Offset(1.4f * s, 1.4f * s),
        Size(w - 2.8f * s, h - 2.8f * s),
        CornerRadius(h * .30f),
        style = Stroke(.25f * s),
    )
    for ((along, radius) in listOf(-.27f to 2.2f, .25f to 2.9f)) {
        val stud = c + Offset(w * along, 0f)
        // The back of each press-stud shows as a low, slightly raised disc.
        drawCircle(Color.Black.copy(alpha = .30f), radius * s, stud + Offset(.18f * s, .26f * s))
        drawCircle(SNAP.tint(.07f), radius * s, stud)
        drawArc(
            Color.White.copy(alpha = .20f),
            180f,
            90f,
            false,
            stud - Offset(radius * s, radius * s),
            Size(2 * radius * s, 2 * radius * s),
            style = Stroke(.25f * s),
        )
    }
}
