package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.ElectronicsFacts
import com.wanadolabs.fields.electronics.MeterMode
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.fields.electronics.WireColor
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint
import kotlin.math.max
import kotlin.math.min

/*
 * The digital multimeter: holster, face, jacks and probe leads. The display and the dial are in
 * MeterFaceDrawing.kt.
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
    val mode = MeterMode.of(part.texts[PartKey.MODE])
    drawMeterBody(cam, s)
    drawMeterDisplay(
        cam,
        s,
        ctx,
        mode,
        (ctx.facts[ElectronicsFacts.meterText(part.id)] as? String).orEmpty(),
    )
    drawMeterDial(cam, s, ctx, mode)
    drawMeterJacks(cam, s, ctx)
    drawProbeLeads(part, pins, cam, s)
}

/** The holster: a darker underside, the moulded yellow rubber with its grips, and the face. */
private fun DrawScope.drawMeterBody(cam: Camera, s: Float) {
    val body = Cal.METER_BODY
    val tl = cam.toPx(body.x, body.y)
    val size = Size(body.w.toFloat() * s, body.h.toFloat() * s)
    val bumper = CornerRadius(9f * s)
    softShadow(tl, size, 9f * s, 10f, s)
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
    for (side in listOf(1.8, body.w - 1.8)) for (i in 0 until 6) {
        val grip = cam.toPx(body.x + side, body.y + 44.0 + i * 3.2)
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
}

/** One input jack: where it is, its printed name, its collar, and whether it is fused. */
private class Jack(
    val at: PointMm,
    val name: String,
    val collar: Color,
    val fused: Boolean,
)

private val RED_COLLAR = Color(0xFFB8322A)

/** How far (mm) a test lead runs straight down out of its jack before it bends. */
private const val LEAD_DROP = 14f

private val JACKS =
    listOf(
        Jack(Cal.METER_SOCKET_10A, "10A", RED_COLLAR, fused = true),
        Jack(Cal.METER_SOCKET_MA, "mA", RED_COLLAR, fused = true),
        Jack(Cal.METER_SOCKET_BLACK, "COM", Color(0xFF3A3D3B), fused = false),
        Jack(Cal.METER_SOCKET_RED, "VΩ", RED_COLLAR, fused = false),
    )

/** The jacks: 10A and mA (fused), COM, and VΩ, each labelled above. */
private fun DrawScope.drawMeterJacks(
    cam: Camera,
    s: Float,
    ctx: RenderCtx,
) {
    for (jack in JACKS) {
        val c = cam.toPx(jack.at)
        benchText(
            ctx,
            jack.name,
            cam.toPx(jack.at.x, jack.at.y - 7.5),
            3.4f * s,
            Color.White,
            FontWeight.Bold,
        )
        drawCircle(jack.collar, 4.0f * s, c)
        drawCircle(Color(0xFF070808), 2.7f * s, c)
        drawCircle(metalBrush(c - Offset(s, s), c + Offset(s, s)), 1.0f * s, c)
        if (jack.fused)
            benchText(
                ctx,
                "FUSED",
                cam.toPx(jack.at.x, jack.at.y + 6.4),
                2.6f * s,
                Color.White.copy(alpha = .6f),
                FontWeight.SemiBold,
            )
    }
}

/** The test leads: a shrouded plug in its jack, the cable, and the probe in the hand or at rest. */
private fun DrawScope.drawProbeLeads(
    part: Part,
    pins: Map<String, Offset>,
    cam: Camera,
    s: Float,
) {
    for ((pin, color) in
        listOf(Pin.RED to wireColor(WireColor.RED), Pin.BLACK to Color(0xFF16181B))) {
        val tipAt = pins[pin] ?: continue
        val socket = cam.toPx(probeJack(part, pin))
        val toSocket = socket - tipAt
        val length = max(1f, toSocket.getDistance())
        val along = toSocket / length
        val handleEnd = probeHandleEnd(part, pin, tipAt, cam, s)
        // The cable leaves its jack straight down, off the face, so it never lies across the jack
        // names; then it swings round to the back of the probe's handle.
        val reach = min(LEAD_DROP * s, length * .5f)
        wire(
            Curve(handleEnd, handleEnd + along * reach, socket + Offset(0f, reach), socket),
            color,
            1.6f * s,
            s,
        )
        // Plug shroud standing in the jack.
        drawCircle(color.shade(.35f), 3.3f * s, socket)
        drawCircle(color, 2.6f * s, socket)
        drawCircle(Color.White.copy(alpha = .25f), 1.0f * s, socket - Offset(.8f * s, .8f * s))
        val fingerGuard = tipAt + along * min(5f * s, length * .35f)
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

/** The jack [pin]'s lead is plugged into: the red lead moves to the mA jack on the mA range. */
private fun probeJack(part: Part, pin: String): PointMm =
    when {
        pin == Pin.BLACK -> Cal.METER_SOCKET_BLACK
        MeterMode.of(part.texts[PartKey.MODE]) == MeterMode.MILLIAMPS -> Cal.METER_SOCKET_MA
        else -> Cal.METER_SOCKET_RED
    }

/**
 * Where the probe on [pin]'s lead ends, its tip being at [tipAt]: [Cal.PROBE_HANDLE_LENGTH] back
 * toward its jack, or [HANDLE_SHARE] of a lead too short for that. The drawing ends the handle
 * here, and the bench grabs a probe that is off the circuit anywhere along it.
 */
internal fun probeHandleEnd(
    part: Part,
    pin: String,
    tipAt: Offset,
    cam: Camera,
    pxPerMm: Float,
): Offset {
    val toSocket = cam.toPx(probeJack(part, pin)) - tipAt
    val length = max(1f, toSocket.getDistance())
    return tipAt +
        toSocket / length * min(length * HANDLE_SHARE, Cal.PROBE_HANDLE_LENGTH.toFloat() * pxPerMm)
}

/** The most of a lead, tip to jack, that the probe's handle takes up. */
private const val HANDLE_SHARE = 0.7f
