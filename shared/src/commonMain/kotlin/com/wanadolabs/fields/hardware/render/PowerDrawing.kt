package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.PcFacts
import com.wanadolabs.fields.hardware.PcKey
import com.wanadolabs.fields.hardware.PcSim
import com.wanadolabs.ui.bench.METAL_DARK
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.softShadowOval
import com.wanadolabs.ui.theme.Fonts
import kotlin.math.roundToInt

/*
 * The power supply, the monitor and the power button.
 */

/**
 * The power supply: a black steel box with a fan grille, modular sockets, a rating label and its
 * rocker switch.
 */
internal fun DrawScope.drawPsu(part: Part, c: Offset, s: Float, ctx: RenderCtx) {
    block(c, 64 * s, 24 * s, Color(0xFF26292C), 2 * s, s, depth = 2f, height = 9f)
    val fc = c + Offset(-14f * s, 2f * s)
    fan(fc, 9 * s, running(ctx) && !part.inTray && !part.isLying(), ctx, Color(0xFF3D443E))
    // Wire grille over the fan.
    for (k in 1..3) drawCircle(
        METAL.copy(alpha = .55f),
        (9f * s) * k / 3.4f,
        fc,
        style = Stroke(.28f * s),
    )
    drawLine(
        METAL.copy(alpha = .55f),
        fc - Offset(9f * s, 0f),
        fc + Offset(9f * s, 0f),
        .28f * s,
    )
    drawLine(
        METAL.copy(alpha = .55f),
        fc - Offset(0f, 9f * s),
        fc + Offset(0f, 9f * s),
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
        "${(part.numbers[PcKey.WATTS] ?: PcSim.DEFAULT_PSU_WATTS).roundToInt()} W",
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

/** The monitor on its stand, showing what the PC sends it: nothing, a message or the desktop. */
internal fun DrawScope.drawMonitor(c: Offset, s: Float, ctx: RenderCtx) {
    val screen = ctx.facts[PcFacts.SCREEN] as? String ?: ""
    softShadow(c + Offset(-20f * s, -14f * s), Size(40 * s, 38 * s), 2 * s, 6f, s)
    drawRoundRect(
        metalBrush(c + Offset(-2f * s, 13f * s), c + Offset(2f * s, 23f * s)),
        c + Offset(-2f * s, 13f * s),
        Size(4f * s, 10f * s),
    )
    drawRoundRect(
        metalBrush(c + Offset(-8f * s, 20.8f * s), c + Offset(8f * s, 23.2f * s)),
        c + Offset(-8f * s, 20.8f * s),
        Size(16f * s, 2.4f * s),
        CornerRadius(1f * s),
    )
    rect(c, 40 * s, 28 * s, Color(0xFF16181B), 2 * s)
    drawRoundRect(
        Color.White.copy(alpha = .10f),
        c - Offset(19.8f * s, 13.8f * s),
        Size(39.6f * s, 27.6f * s),
        CornerRadius(2 * s),
        style = Stroke(.25f * s),
    )
    val inner = c
    val bg =
        when (screen) {
            "" -> Color(0xFF0D0F10)
            PcSim.DESKTOP_READY -> Color(0xFF117773)
            else -> Color(0xFF1F2B4A)
        }
    rect(inner, 38 * s, 25 * s, bg, .6f * s)
    when (screen) {
        "" -> {}
        PcSim.DESKTOP_READY -> {
            drawRect(
                Brush.linearGradient(
                    listOf(Color(0xFF1A9A93), Color(0xFF0E5F5B)),
                    inner - Offset(19f * s, 12.5f * s),
                    inner + Offset(19f * s, 12.5f * s),
                ),
                inner - Offset(19f * s, 12.5f * s),
                Size(38 * s, 25 * s),
            )
            rect(inner + Offset(-8f * s, -3f * s), 14f * s, 9f * s, CREAM, 1f * s)
            rect(inner + Offset(7f * s, 2f * s), 12f * s, 8f * s, Color(0xFF78C79B), 1f * s)
            rect(inner + Offset(0f, 10.5f * s), 38f * s, 3f * s, Color(0xFF0B4E4B))
            val fps = (ctx.facts["pc.fps"] as? Double) ?: 0.0
            if (fps > 0)
                benchText(
                    ctx,
                    "${fps.roundToInt()} FPS",
                    inner + Offset(11f * s, -8.5f * s),
                    2.6f * s,
                    GOLD,
                    family = Fonts.mono,
                )
        }
        else -> benchText(ctx, screen, inner, 2.6f * s, CREAM, family = Fonts.mono)
    }
    // Glass: a faint diagonal reflection.
    drawRect(
        Brush.linearGradient(
            listOf(Color.White.copy(alpha = .07f), Color.Transparent),
            inner - Offset(19f * s, 12.5f * s),
            inner + Offset(0f, 2f * s),
        ),
        inner - Offset(19f * s, 12.5f * s),
        Size(38 * s, 25 * s),
    )
    rect(c + socketOffset(Case.MON_HDMI, Case.MONITOR, s), 3f * s, 2f * s, PLUG, 0.4f * s)
}

/** The case's power button, ringed in light while the PC runs. */
internal fun DrawScope.drawPower(c: Offset, s: Float, on: Boolean, ctx: RenderCtx) {
    if (on)
        drawCircle(
            Brush.radialGradient(
                listOf(AQUA.copy(alpha = .55f), AQUA.copy(alpha = 0f)),
                c,
                7f * s,
            ),
            7f * s * (0.92f + 0.08f * kotlin.math.sin(ctx.timeSec * 3f)),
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
