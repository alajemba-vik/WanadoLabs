package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.sim.numberFact
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.DEFAULT_PSU_WATTS
import com.wanadolabs.fields.hardware.PcFacts
import com.wanadolabs.fields.hardware.PcKey
import com.wanadolabs.fields.hardware.PcSim
import com.wanadolabs.ui.bench.METAL_DARK
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.softShadowOval
import com.wanadolabs.ui.bench.tint
import com.wanadolabs.ui.theme.Fonts
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The power supply, the monitor and the power button.
 */

/**
 * The power supply: a black steel box with a fan grille, modular sockets, a rating label and its
 * rocker switch.
 */
internal fun DrawScope.drawPsu(
    part: Part,
    c: Offset,
    s: Float,
    ctx: RenderCtx,
) {
    block(c, 64 * s, 24 * s, Color(0xFF26292C), 2 * s, s, depth = 2f, height = 9f)
    val fanCenter = c + Offset(-14f * s, 2f * s)
    fan(fanCenter, 9 * s, runningInPlace(part, ctx), ctx, Color(0xFF3D443E))
    // Wire grille over the fan.
    for (ring in 1..3) drawCircle(
        METAL.copy(alpha = .55f),
        (9f * s) * ring / 3.4f,
        fanCenter,
        style = Stroke(.28f * s),
    )
    drawLine(
        METAL.copy(alpha = .55f),
        fanCenter - Offset(9f * s, 0f),
        fanCenter + Offset(9f * s, 0f),
        .28f * s,
    )
    drawLine(
        METAL.copy(alpha = .55f),
        fanCenter - Offset(0f, 9f * s),
        fanCenter + Offset(0f, 9f * s),
        .28f * s,
    )
    // Modular sockets on the top edge, where the cable ends plug in.
    for (socket in listOf(Case.PSU_PCIE, Case.PSU_EPS, Case.PSU_24)) {
        val at = c + socketOffset(socket, Case.at(Case.PSU_BAY), s)
        rect(at, 7f * s, 3f * s, PLUG, 0.5f * s)
        for (i in 0 until 4) drawRect(
            Color(0xFF3A3E43),
            at + Offset((-2.8f + i * 1.5f) * s, -.6f * s),
            Size(.9f * s, 1.1f * s),
        )
    }
    drawRoundRect(
        Brush.linearGradient(
            listOf(Color(0xFFEFF1F2), Color(0xFFD4D8DC)),
            c + Offset(2f * s, 0f),
            c + Offset(18f * s, 8f * s),
        ),
        c + Offset(2f * s, 0f),
        Size(16f * s, 8f * s),
        CornerRadius(.8f * s),
    )
    benchText(
        ctx,
        "${(part.numbers[PcKey.WATTS] ?: DEFAULT_PSU_WATTS).roundToInt()} W",
        c + Offset(10f * s, 4f * s),
        3.0f * s,
        SHROUD,
    )
    // Rocker switch: I (on) is lit green, O (off) is grey.
    val on = part.flag(PcKey.ON)
    rect(c + Offset(27f * s, 4f * s), 5f * s, 8f * s, PLUG, 1f * s)
    val rocker = c + Offset(27f * s, if (on) 2f * s else 6f * s)
    drawRoundRect(
        roundBrush(
            if (on) Color(0xFF52B878) else METAL_DARK,
            rocker.y - 1.8f * s,
            rocker.y + 1.8f * s,
        ),
        rocker - Offset(2f * s, 1.8f * s),
        Size(4f * s, 3.6f * s),
        CornerRadius(.8f * s),
    )
    benchText(ctx, if (on) "I" else "O", rocker, 2.4f * s, CREAM)
}

/**
 * The monitor standing on the desk beside the case, drawn at the board's scale (a 24-inch panel),
 * showing what the PC sends it: nothing, a message or the desktop. It faces the learner on its
 * stand, with a contact shadow where the foot meets the desk and its display port under the
 * right-hand end of the panel.
 */
internal fun DrawScope.drawMonitor(
    c: Offset,
    s: Float,
    ctx: RenderCtx,
) {
    val screen = ctx.facts[PcFacts.SCREEN] as? String ?: ""
    val w = Case.MONITOR_W.toFloat()
    val h = Case.MONITOR_H.toFloat()
    val foot = (Case.MONITOR_FOOT_Y - Case.MONITOR.y).toFloat()
    val bottom = h / 2
    // The foot on the desk, seen from above and in front: a flat plate wider at the front.
    softShadowOval(c + Offset(0f, (foot - 4f) * s), 40f * s, 7f * s, .45f, s, 1.2f)
    val steel = Color(0xFF8E949B)
    val plate =
        Path().apply {
            moveTo(c.x - 26f * s, c.y + (foot - 11f) * s)
            lineTo(c.x + 26f * s, c.y + (foot - 11f) * s)
            quadraticTo(
                c.x + 36f * s,
                c.y + (foot - 10.5f) * s,
                c.x + 35f * s,
                c.y + (foot - 5f) * s,
            )
            quadraticTo(c.x + 34f * s, c.y + foot * s, c.x + 29f * s, c.y + foot * s)
            lineTo(c.x - 29f * s, c.y + foot * s)
            quadraticTo(c.x - 34f * s, c.y + foot * s, c.x - 35f * s, c.y + (foot - 5f) * s)
            quadraticTo(
                c.x - 36f * s,
                c.y + (foot - 10.5f) * s,
                c.x - 26f * s,
                c.y + (foot - 11f) * s,
            )
            close()
        }
    drawPath(
        plate,
        Brush.verticalGradient(
            listOf(steel.tint(.35f), steel, steel.shade(.30f)),
            c.y + (foot - 11f) * s,
            c.y + foot * s,
        ),
    )
    drawLine(
        steel.shade(.50f),
        Offset(c.x - 29f * s, c.y + (foot - .2f) * s),
        Offset(c.x + 29f * s, c.y + (foot - .2f) * s),
        .6f * s,
        StrokeCap.Round,
    )
    // The neck rises from the back of the foot to behind the panel.
    val neck =
        Path().apply {
            moveTo(c.x - 7f * s, c.y + (bottom - 6f) * s)
            lineTo(c.x + 7f * s, c.y + (bottom - 6f) * s)
            lineTo(c.x + 5.5f * s, c.y + (foot - 7f) * s)
            lineTo(c.x - 5.5f * s, c.y + (foot - 7f) * s)
            close()
        }
    drawPath(neck, metalBrush(c + Offset(-7f * s, 0f), c + Offset(7f * s, 0f), steel))
    drawLine(
        Color.Black.copy(alpha = .35f),
        Offset(c.x - 6f * s, c.y + (bottom + 1.5f) * s),
        Offset(c.x + 6f * s, c.y + (bottom + 1.5f) * s),
        1.2f * s,
    )
    // The display port faces down under the panel; the cable's plug sits in it.
    val port = c + socketOffset(Case.MON_HDMI, Case.MONITOR, s)
    rect(port + Offset(0f, -1.6f * s), 5f * s, 3.2f * s, Color(0xFF2A2D31), .6f * s)
    // The panel: a slim bezel with a deeper chin, standing well above the desk.
    softShadow(c - Offset(w / 2 * s, h / 2 * s), Size(w * s, h * s), 3f * s, 4f, s, .5f)
    rect(c, w * s, h * s, Color(0xFF16181B), 3f * s)
    drawLine(
        Color.White.copy(alpha = .14f),
        c + Offset((-w / 2 + 3f) * s, (-h / 2 + .4f) * s),
        c + Offset((w / 2 - 3f) * s, (-h / 2 + .4f) * s),
        .6f * s,
        StrokeCap.Round,
    )
    val sw = w - 3.2f
    val sh = h - 7.6f
    val sc = c + Offset(0f, -2.2f * s)
    val bg =
        when (screen) {
            "" -> Color(0xFF0D0F10)
            PcSim.DESKTOP_READY -> Color(0xFF117773)
            else -> Color(0xFF1F2B4A)
        }
    rect(sc, sw * s, sh * s, bg, 1f * s)
    val topLeft = sc - Offset(sw / 2 * s, sh / 2 * s)
    when (screen) {
        "" -> {}
        PcSim.DESKTOP_READY -> {
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFF1A9A93), Color(0xFF0E5F5B)),
                    topLeft,
                    topLeft + Offset(sw * s, sh * s),
                ),
                topLeft,
                Size(sw * s, sh * s),
            )
            rect(sc + Offset(-36f * s, -12f * s), 64f * s, 40f * s, CREAM, 3f * s)
            rect(sc + Offset(-36f * s, -29f * s), 64f * s, 6f * s, Color(0xFFE2D9BC), 3f * s)
            rect(sc + Offset(32f * s, 9f * s), 54f * s, 36f * s, Color(0xFF78C79B), 3f * s)
            rect(sc + Offset(0f, sh / 2 * s - 4.5f * s), sw * s, 9f * s, Color(0xFF0B4E4B))
            val fps = ctx.facts.numberFact(PcFacts.FPS) ?: 0.0
            if (fps > 0)
                benchText(
                    ctx,
                    "${fps.roundToInt()} FPS",
                    sc + Offset(58f * s, -38f * s),
                    7f * s,
                    GOLD,
                    family = Fonts.mono,
                )
        }
        else -> benchText(ctx, screen, sc, 8f * s, CREAM, family = Fonts.mono)
    }
    // Glass: a faint diagonal reflection.
    drawRect(
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = .06f), Color.Transparent),
            topLeft,
            sc + Offset(0f, 10f * s),
        ),
        topLeft,
        Size(sw * s, sh * s),
    )
}

/** The case's power button, ringed in light while the PC runs. */
internal fun DrawScope.drawPower(
    c: Offset,
    s: Float,
    on: Boolean,
    ctx: RenderCtx,
) {
    if (on)
        drawCircle(
            Brush.radialGradient(
                listOf(AQUA.copy(alpha = .55f), AQUA.copy(alpha = 0f)),
                c,
                7f * s,
            ),
            7f * s * (0.92f + 0.08f * sin(ctx.timeSec * 3f)),
            c,
        )
    softShadowOval(c, 4.4f * s, 4.4f * s, 1.5f, s)
    drawCircle(
        metalBrush(c - Offset(4.4f * s, 4.4f * s), c + Offset(4.4f * s, 4.4f * s)),
        4.4f * s,
        c,
    )
    drawCircle(
        Brush.radialGradient(
            listOf(Color(0xFFE6E9EC), Color(0xFFAEB4BB)),
            c - Offset(1f * s, 1.2f * s),
            4f * s,
        ),
        3.5f * s,
        c,
    )
    drawCircle(if (on) AQUA else METAL_DARK, 1.9f * s, c, style = Stroke(0.6f * s))
    drawLine(
        if (on) AQUA else METAL_DARK,
        c + Offset(0f, -2.6f * s),
        c + Offset(0f, -0.6f * s),
        0.6f * s,
        StrokeCap.Round,
    )
    benchText(ctx, "POWER", c + Offset(0f, 7f * s), 2.0f * s, SILK)
}
