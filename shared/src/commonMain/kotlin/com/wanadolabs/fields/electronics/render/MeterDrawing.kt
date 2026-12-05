package com.wanadolabs.fields.electronics.render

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
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.str
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * The digital multimeter: holster, face, display, dial, jacks and probe leads.
 */

/**
 * A handheld digital multimeter as it sits on a real bench: a yellow rubber holster around a black
 * face, a grey LCD, a rotary selector with its ranges printed around it, and four jacks along the
 * bottom (10A, mA, COM, VΩ). The red lead moves to the mA jack when the dial is on mA, as it must
 * on a real meter.
 */
internal fun DrawScope.drawMeter(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    cam: Camera,
    ctx: RenderCtx,
) {
    val b = Cal.METER_BODY
    val tl = cam.toPx(b.x, b.y)
    val size = Size(b.w.toFloat() * s, b.h.toFloat() * s)
    val bumper = CornerRadius(9f * s)
    softShadow(tl, size, 9f * s, 10f, s)
    // Holster: a darker underside, the moulded yellow rubber, a highlight along the lit edge.
    drawRoundRect(HOLSTER.shade(.42f), tl + Offset(0f, 1.8f * s), size, bumper)
    drawRoundRect(
        Brush.linearGradient(
            listOf(HOLSTER.tint(.28f), HOLSTER, HOLSTER.shade(.20f)),
            tl,
            tl + Offset(size.width, size.height),
        ),
        tl,
        size,
        bumper,
    )
    drawRoundRect(
        Color.White.copy(alpha = .22f),
        tl + Offset(.8f * s, .8f * s),
        Size(size.width - 1.6f * s, size.height - 1.6f * s),
        CornerRadius(8f * s),
        style = Stroke(.6f * s),
    )
    for (side in listOf(1.8, b.w - 1.8)) for (i in 0 until 6) {
        val grip = cam.toPx(b.x + side, b.y + 44.0 + i * 3.2)
        drawLine(
            HOLSTER.shade(.32f),
            grip - Offset(.9f * s, 0f),
            grip + Offset(.9f * s, 0f),
            .7f * s,
            StrokeCap.Round,
        )
    }
    // The black face, set into the holster.
    val face = tl + Offset(4f * s, 4.5f * s)
    val faceSize = Size(size.width - 8f * s, size.height - 9f * s)
    drawRoundRect(
        Color(0xFF0B0D0C),
        face - Offset(.5f * s, .5f * s),
        Size(faceSize.width + s, faceSize.height + s),
        CornerRadius(6.5f * s),
    )
    drawRoundRect(
        Brush.verticalGradient(
            listOf(Color(0xFF2A2E2C), METER_FACE),
            face.y,
            face.y + faceSize.height,
        ),
        face,
        faceSize,
        CornerRadius(6f * s),
    )

    // LCD: a recessed grey-green window with annunciators and seven-segment digits.
    val lcd = Cal.METER_LCD
    val lcdTl = cam.toPx(lcd.x, lcd.y)
    val lcdSize = Size(lcd.w.toFloat() * s, lcd.h.toFloat() * s)
    val mode = part.str["mode"] ?: "OFF"
    val reading = (ctx.facts[part.id + ".text"] as? String).orEmpty()
    val glass =
        when {
            mode == "OFF" -> Color(0xFF7D8676)
            reading in listOf("FUSE", "OVER", "PWR") -> Color(0xFFD9B4A4)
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
    if (mode != "OFF") {
        val ink = Color(0xFF1C211B)
        label(
            ctx,
            if (mode == "CONT") "•)))" else "DC",
            cam.toPx(lcd.x + 5.5, lcd.y + 3.6),
            3.2f * s,
            ink,
            FontWeight.Bold,
        )
        if (reading.isNotEmpty() && reading.all { it in '0'..'9' || it == '.' || it == '-' }) {
            meterDigits(reading, lcdTl, lcdSize, s)
            val unit =
                when (mode) {
                    "V" -> "V"
                    "mA" -> "mA"
                    else -> "Ω"
                }
            label(
                ctx,
                unit,
                cam.toPx(lcd.x + lcd.w - 5.0, lcd.y + lcd.h - 5.0),
                4.4f * s,
                ink,
                FontWeight.SemiBold,
            )
        } else
            label(
                ctx,
                reading,
                cam.toPx(lcd.x + lcd.w / 2, lcd.y + lcd.h / 2),
                9f * s,
                ink,
                mono = true,
            )
    }
    label(
        ctx,
        "DIGITAL MULTIMETER",
        cam.toPx(b.x + b.w / 2, lcd.y + lcd.h + 5.0),
        3.2f * s,
        Color.White.copy(alpha = .72f),
        FontWeight.SemiBold,
    )

    // The ranges printed around the selector. Only four detents work here (OFF, V DC, mA,
    // continuity);
    // the other ranges are printed so the face reads like a real meter.
    val dc = cam.toPx(Cal.METER_DIAL)
    val dr = Cal.METER_DIAL_R.toFloat() * s
    val ring = dr + 6.6f * s
    fun at(deg: Float, r: Float = ring) =
        dc + Offset(cos(deg * PI.toFloat() / 180f), sin(deg * PI.toFloat() / 180f)) * r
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
    for ((deg, text) in printed) {
        drawLine(
            Color.White.copy(alpha = .55f),
            at(deg, dr * 1.04f),
            at(deg, dr * 1.16f),
            .45f * s,
        )
        label(ctx, text, at(deg), 3.0f * s, Color.White.copy(alpha = .78f), FontWeight.SemiBold)
    }
    // Each group's heading sits in a corner of the face, clear of the numbers around the dial.
    label(ctx, "V⎓", dc + Offset(-22f * s, -21f * s), 4.4f * s, Color.White, FontWeight.Bold)
    label(
        ctx,
        "V~",
        dc + Offset(22f * s, -22f * s),
        4.4f * s,
        METER_PRINT_YELLOW,
        FontWeight.Bold,
    )
    label(
        ctx,
        "Ω",
        dc + Offset(24f * s, 22f * s),
        4.4f * s,
        METER_PRINT_YELLOW,
        FontWeight.Bold,
    )
    label(ctx, "mA", dc + Offset(-23f * s, 14f * s), 3.8f * s, Color.White, FontWeight.Bold)
    // The working detents, each lit when the knob points at it.
    val modes = listOf("OFF", "V", "mA", "CONT")
    val angles = listOf(-90f, -150f, 150f, 78f)
    val names = listOf("OFF", "20", "200", "•)))")
    val index = modes.indexOf(mode).coerceAtLeast(0)
    modes.indices.forEach { i ->
        val lit = i == index
        if (i == 0 || i == 3)
            label(
                ctx,
                names[i],
                at(angles[i]),
                3.4f * s,
                if (lit) METER_PRINT_YELLOW else Color.White.copy(alpha = .82f),
                FontWeight.Bold,
            )
        if (lit) drawCircle(METER_PRINT_YELLOW, .9f * s, at(angles[i], dr * 1.1f))
    }

    // The knob: a ridged black disc with a raised yellow pointer.
    drawCircle(Color.Black.copy(alpha = .45f), dr * 1.02f, dc + Offset(.6f * s, 1.2f * s))
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFF3A3F3C), Color(0xFF101211)),
            dc - Offset(dr * .3f, dr * .3f),
            dr * 1.3f,
        ),
        dr,
        dc,
    )
    for (i in 0 until 24) {
        val g = i * 15f
        drawLine(Color.White.copy(alpha = .07f), at(g, dr * .86f), at(g, dr * .98f), .5f * s)
    }
    val angle = angles[index]
    val dir = Offset(cos(angle * PI.toFloat() / 180f), sin(angle * PI.toFloat() / 180f))
    val normal = Offset(-dir.y, dir.x)
    val tip = dc + dir * (dr * .88f)
    val tail = dc - dir * (dr * .62f)
    val pointer =
        Path().apply {
            moveTo(tip.x, tip.y)
            val shoulder = dc + dir * (dr * .40f)
            lineTo((shoulder + normal * (dr * .30f)).x, (shoulder + normal * (dr * .30f)).y)
            lineTo((shoulder + normal * (dr * .13f)).x, (shoulder + normal * (dr * .13f)).y)
            lineTo((tail + normal * (dr * .13f)).x, (tail + normal * (dr * .13f)).y)
            lineTo((tail - normal * (dr * .13f)).x, (tail - normal * (dr * .13f)).y)
            lineTo((shoulder - normal * (dr * .13f)).x, (shoulder - normal * (dr * .13f)).y)
            lineTo((shoulder - normal * (dr * .30f)).x, (shoulder - normal * (dr * .30f)).y)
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

    // The jacks: 10A and mA (fused), COM, and VΩ, each labelled above.
    val redJack = if (mode == "mA") Cal.METER_SOCKET_MA else Cal.METER_SOCKET_RED
    for ((mm, name, red) in
        listOf(
            Triple(Cal.METER_SOCKET_10A, "10A", true),
            Triple(Cal.METER_SOCKET_MA, "mA", true),
            Triple(Cal.METER_SOCKET_BLACK, "COM", false),
            Triple(Cal.METER_SOCKET_RED, "VΩ", true),
        )) {
        val c = cam.toPx(mm)
        label(ctx, name, cam.toPx(mm.x, mm.y - 7.5), 3.4f * s, Color.White, FontWeight.Bold)
        drawCircle(if (red) Color(0xFFB8322A) else Color(0xFF3A3D3B), 4.0f * s, c)
        drawCircle(Color(0xFF070808), 2.7f * s, c)
        drawCircle(metalBrush(c - Offset(s, s), c + Offset(s, s)), 1.0f * s, c)
        if (mm == Cal.METER_SOCKET_10A || mm == Cal.METER_SOCKET_MA)
            label(
                ctx,
                "FUSED",
                cam.toPx(mm.x, mm.y + 6.4),
                2.6f * s,
                Color.White.copy(alpha = .6f),
                FontWeight.SemiBold,
            )
    }

    // The test leads: a shrouded plug in its jack, the cable, and the probe in the hand or at
    // rest.
    for ((pin, socketMm, color) in
        listOf(
            Triple("red", redJack, WIRES.getValue("red")),
            Triple("black", Cal.METER_SOCKET_BLACK, Color(0xFF16181B)),
        )) {
        val socket = cam.toPx(socketMm)
        val tipAt = pins[pin] ?: continue
        val d = socket - tipAt
        val len = max(1f, d.getDistance())
        val u = d / len
        val handleEnd = tipAt + u * min(len * 0.7f, Cal.PROBE_HANDLE.toFloat() * s)
        wire(arc(handleEnd, socket, s), color, 1.6f * s, s)
        // Plug shroud standing in the jack.
        drawCircle(color.shade(.35f), 3.3f * s, socket)
        drawCircle(color, 2.6f * s, socket)
        drawCircle(Color.White.copy(alpha = .25f), 1.0f * s, socket - Offset(.8f * s, .8f * s))
        val fingerGuard = tipAt + u * min(5f * s, len * .35f)
        drawLine(METAL, tipAt, fingerGuard, 0.84f * s, StrokeCap.Round)
        drawLine(color.shade(.3f), fingerGuard, handleEnd, 4.2f * s, StrokeCap.Round)
        drawLine(color, fingerGuard, handleEnd, 3.4f * s, StrokeCap.Round)
        drawCircle(color, 2.7f * s, fingerGuard)
        drawLine(
            Color.White.copy(alpha = .26f),
            fingerGuard,
            handleEnd,
            .7f * s,
            StrokeCap.Round,
        )
    }
}

internal val DIGIT_SEGMENTS = intArrayOf(63, 6, 91, 79, 102, 109, 125, 7, 127, 111)

internal fun DrawScope.meterDigits(reading: String, origin: Offset, lcd: Size, s: Float) {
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
        val bits = if (char == '-') 64 else DIGIT_SEGMENTS[char - '0']
        fun segment(bit: Int, a: Offset, b: Offset) {
            if ((bits and (1 shl bit)) != 0) drawLine(LCD_INK, a, b, 1.5f * s, StrokeCap.Round)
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
