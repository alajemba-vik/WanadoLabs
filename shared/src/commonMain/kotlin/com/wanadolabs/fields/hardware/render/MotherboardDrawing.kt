package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.DebugLight
import com.wanadolabs.fields.hardware.PcFacts
import com.wanadolabs.ui.bench.METAL_DARK
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint

/** The motherboard on its standoffs, with the rear I/O, the VRM heatsinks and the chipset. */
internal fun DrawScope.drawMotherboard(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        softShadow(p(0.0, 0.0), sz(Case.BOARD_W, Case.BOARD_H), 2f * s, 2.5f, s)
        boxBrush(
            0.0,
            0.0,
            Case.BOARD_W,
            Case.BOARD_H,
            Brush.linearGradient(
                listOf(PCB.tint(.07f), PCB, PCB.shade(.10f)),
                p(0.0, 0.0),
                p(Case.BOARD_W, Case.BOARD_H),
            ),
            2f,
        )
        for (i in 0 until 9) {
            val y = 8.0 + i * 12.5
            drawLine(PCB_LINE, p(4.0, y), p(18.0, y + 4), 0.3f * s)
            drawLine(PCB_LINE, p(18.0, y + 4), p(24.0, y + 4), 0.3f * s)
            drawLine(PCB_LINE, p(58.0, y + 2), p(92.0, y + 2), 0.3f * s)
        }
        for (hole in listOf(4.0 to 4.0, 96.0 to 4.0, 4.0 to 114.0, 96.0 to 114.0, 50.0 to 60.0)) {
            drawCircle(Color(0xFFB8A46A), 1.5f * s, p(hole.first, hole.second))
            drawCircle(
                metalBrush(p(hole.first - 1, hole.second - 1), p(hole.first + 1, hole.second + 1)),
                1.0f * s,
                p(hole.first, hole.second),
            )
            drawCircle(Color.Black.copy(alpha = .5f), .35f * s, p(hole.first, hole.second))
        }

        // Rear I/O cover with stacked USB ports above the board's own HDMI output.
        boxBrush(
            0.0,
            12.0,
            8.0,
            34.0,
            Brush.horizontalGradient(
                listOf(SHROUD.tint(.12f), SHROUD, SHROUD.shade(.2f)),
                p(0.0, 0.0).x,
                p(8.0, 0.0).x,
            ),
            1f,
        )
        for (y in listOf(15.0, 20.0, 25.0, 30.0)) {
            box(0.6, y - 1.4, 4.6, y + 1.4, METAL_DARK, .3f)
            box(1.2, y - .7, 4.0, y + .7, Color(0xFF2F5FD0), .2f)
        }
        // VRM heatsinks round the CPU socket: finned aluminium blocks.
        for ((x0, y0, x1, y1) in
            listOf(listOf(20.0, 6.0, 52.0, 12.0), listOf(14.0, 14.0, 20.0, 44.0))) {
            softShadow(p(x0, y0), sz(x1 - x0, y1 - y0), .8f * s, 2.5f, s)
            boxBrush(x0, y0, x1, y1, metalBrush(p(x0, y0), p(x1, y1), Color(0xFF6E757D)), .8f)
            val horizontal = x1 - x0 > y1 - y0
            var t = if (horizontal) x0 + 1.5 else y0 + 1.5
            while (t < (if (horizontal) x1 - 1 else y1 - 1)) {
                if (horizontal)
                    drawLine(Color.Black.copy(alpha = .35f), p(t, y0 + .8), p(t, y1 - .8), .3f * s)
                else drawLine(Color.Black.copy(alpha = .35f), p(x0 + .8, t), p(x1 - .8, t), .3f * s)
                t += 1.6
            }
        }
        // Chipset heatsink between the expansion slots.
        softShadow(p(58.0, 77.0), sz(20.0, 15.0), 1.2f * s, 2.5f, s)
        boxBrush(
            58.0,
            77.0,
            78.0,
            92.0,
            metalBrush(p(58.0, 77.0), p(78.0, 92.0), Color(0xFF7A8189)),
            1.2f,
        )
        drawRoundRect(
            Color.Black.copy(alpha = .25f),
            p(60.0, 79.0),
            sz(16.0, 11.0),
            CornerRadius(.8f * s),
            style = Stroke(.3f * s),
        )
    }
}

/** The CPU socket: load plate, lever, pin field and the gold corner mark. */
internal fun DrawScope.drawCpuSocket(mm: Mm, ctx: RenderCtx) {
    val (x, y) = Case.at(Case.CPU)
    with(mm) {
        softShadow(p(x - 13, y - 13), sz(26.0, 26.0), 1.5f * s, 1.5f, s)
        boxBrush(
            x - 13,
            y - 13,
            x + 13,
            y + 13,
            metalBrush(p(x - 13, y - 13), p(x + 13, y + 13)),
            1.5f,
        )
        box(x - 10, y - 10, x + 10, y + 10, Color(0xFF3B3F44), 1f)
        for (i in 0 until 7) for (j in 0 until 7) drawCircle(
            GOLD.copy(alpha = 0.60f),
            0.30f * s,
            p(x - 7.5 + i * 2.5, y - 7.5 + j * 2.5),
        )
        drawPath(
            Path().apply {
                val a = p(x - 10, y - 10)
                moveTo(a.x, a.y)
                lineTo(a.x + 4 * s, a.y)
                lineTo(a.x, a.y + 4 * s)
                close()
            },
            GOLD,
        )
        // The lever down the right-hand side, and the four screws holding the plate.
        val lever = x + 14.5
        drawLine(METAL.shade(.25f), p(lever, y - 11), p(lever, y + 12), .9f * s, StrokeCap.Round)
        drawLine(
            METAL.tint(.3f),
            p(lever - .2, y - 11),
            p(lever - .2, y + 12),
            .35f * s,
            StrokeCap.Round,
        )
        drawLine(
            METAL.shade(.25f),
            p(lever, y + 12),
            p(x + 11.5, y + 13.5),
            .9f * s,
            StrokeCap.Round,
        )
        for (dx in listOf(-15.0, 15.0)) for (dy in listOf(-15.0, 15.0)) {
            drawCircle(Color.Black.copy(alpha = .5f), 1.15f * s, p(x + dx, y + dy))
            drawCircle(METAL, 0.8f * s, p(x + dx, y + dy))
        }
        benchText(ctx, "CPU", p(x, y + 14.6), 2.2f * s, SILK)
    }
}

/** The four memory slots, labelled, with their latches. */
internal fun DrawScope.drawMemorySlots(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        // Real boards colour the slots to fill first; here A2 and B2.
        for ((name, socket) in Case.DIMMS) {
            val x = Case.at(socket).x
            val col = if (name in Case.FILL_FIRST) SLOT_ALT else SLOT
            boxBrush(
                x - 1.8,
                8.0,
                x + 1.8,
                52.0,
                Brush.horizontalGradient(
                    listOf(col.tint(.15f), col, col.shade(.25f)),
                    p(x - 1.8, 0.0).x,
                    p(x + 1.8, 0.0).x,
                ),
                0.6f,
            )
            drawLine(Color.Black.copy(alpha = .6f), p(x, 10.0), p(x, 50.0), .5f * s)
            for (y in listOf(7.0, 51.4)) boxBrush(
                x - 1.6,
                y,
                x + 1.6,
                y + 1.6,
                metalBrush(p(x - 1.6, y), p(x + 1.6, y + 1.6), Color(0xFFE4E6E8)),
                0.4f,
            )
            benchText(ctx, name, p(x, 55.0), 2.0f * s, SILK)
        }
    }
}

/** The 24-pin, CPU 8-pin and CPU fan headers. */
internal fun DrawScope.drawPowerHeaders(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        val atx = Case.at(Case.MB_24)
        box(atx.x - 2.5, atx.y - 9, atx.x + 2.5, atx.y + 9, SLOT, 0.8f)
        for (i in 0 until 12) for (dx in listOf(-1.0, 1.0)) {
            val y = atx.y - 8 + i * 1.45
            drawRect(Color.Black, p(atx.x + dx - .55, y - .5), sz(1.1, 1.0))
            drawCircle(GOLD.copy(alpha = .5f), .22f * s, p(atx.x + dx, y))
        }
        benchText(ctx, "24-PIN", p(atx.x - 5, atx.y - 12), 2.0f * s, SILK)
        val eps = Case.at(Case.MB_EPS)
        box(eps.x - 4.5, eps.y - 2, eps.x + 4.5, eps.y + 2, SLOT, 0.6f)
        for (i in 0 until 4) for (j in 0 until 2) drawRect(
            Color.Black,
            p(eps.x - 3.6 + i * 2.0, eps.y - 1.4 + j * 1.8),
            sz(1.2, 1.1),
        )
        benchText(ctx, "CPU 8-PIN", p(eps.x, eps.y + 4.6), 2.0f * s, SILK)
        val fan = Case.at(Case.CPU_FAN)
        box(fan.x - 2.5, fan.y - 1, fan.x + 2.5, fan.y + 1, Color(0xFFEDEBE6), 0.4f)
        benchText(ctx, "CPU_FAN", p(fan.x, fan.y + 3.4), 1.8f * s, SILK)
    }
}

/** The debug lights: the first stage the board got stuck at stays lit. */
internal fun DrawScope.drawDebugLights(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        val lit = ctx.facts[PcFacts.BOARD_LED] as? String
        for ((i, light) in DebugLight.entries.withIndex()) {
            val name = light.name
            val y = 50.0 + i * 5
            val on = lit == name
            if (on)
                drawCircle(
                    Brush.radialGradient(
                        listOf(CORAL.copy(alpha = .75f), CORAL.copy(alpha = 0f)),
                        p(96.0, y),
                        3.4f * s,
                    ),
                    3.4f * s * (0.9f + 0.1f * kotlin.math.sin(ctx.timeSec * 6f)),
                    p(96.0, y),
                )
            drawRoundRect(
                if (on) CORAL.tint(.25f) else Color(0xFF3A2724),
                p(94.6, y - 1.0),
                sz(2.8, 2.0),
                CornerRadius(0.5f * s),
            )
            drawRoundRect(
                Color.White.copy(alpha = if (on) .55f else .12f),
                p(94.9, y - .8),
                sz(1.4, .5),
                CornerRadius(.2f * s),
            )
            benchText(ctx, name, p(89.5, y), 1.8f * s, if (on) CREAM else SILK.copy(alpha = 0.75f))
        }
    }
}

/** The M.2 slot, the PCIe slots, the board’s HDMI port and the front-panel header. */
internal fun DrawScope.drawExpansion(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        val m2 = Case.at(Case.M2)
        box(m2.x - 11, m2.y - 2, m2.x - 8.5, m2.y + 2, SLOT, 0.4f)
        // The standoff the SSD's screw notch sits on.
        drawCircle(Color(0xFFB8A46A), 1.1f * s, p(m2.x + 12, m2.y))
        drawCircle(METAL, 0.7f * s, p(m2.x + 12, m2.y))
        benchText(ctx, "M.2", p(m2.x, m2.y + 4.6), 2.0f * s, SILK)
        for ((socket, label) in listOf(Case.PCIE1 to "PCIe x16", Case.PCIE2 to "PCIe x4")) {
            val (x, y) = Case.at(socket)
            if (socket == Case.PCIE1)
                boxBrush(
                    x - 33.6,
                    y - 2.3,
                    x + 33.6,
                    y + 2.3,
                    metalBrush(p(x - 33.6, y - 2.3), p(x + 33.6, y + 2.3)),
                    0.7f,
                ) // steel-armoured slot
            boxBrush(
                x - 33,
                y - 1.8,
                x + 33,
                y + 1.8,
                Brush.verticalGradient(
                    listOf(SLOT.tint(.12f), SLOT, SLOT.shade(.3f)),
                    p(0.0, y - 1.8).y,
                    p(0.0, y + 1.8).y,
                ),
                0.6f,
            )
            drawLine(Color.Black, p(x - 32, y), p(x + 32, y), .5f * s)
            box(x + 33.5, y - 1.8, x + 36, y + 1.8, SLOT_ALT, 0.4f)
            benchText(ctx, label, p(x, y + 5.4), 2.2f * s, SILK)
        }

        val hdmi = Case.at(Case.MB_HDMI)
        box(hdmi.x - 2.5, hdmi.y - 1.5, hdmi.x + 2, hdmi.y + 1.5, PLUG, 0.5f)
        boxBrush(
            hdmi.x - 2.8,
            hdmi.y - 1.8,
            hdmi.x + 2.2,
            hdmi.y + 1.8,
            metalBrush(p(hdmi.x - 2.8, hdmi.y - 1.8), p(hdmi.x + 2.2, hdmi.y + 1.8)),
            .5f,
        )
        box(hdmi.x - 2.1, hdmi.y - .9, hdmi.x + 1.5, hdmi.y + .9, PLUG, .3f)
        benchText(ctx, "HDMI", p(hdmi.x + 6, hdmi.y + 4.6), 1.8f * s, SILK)
        val panel = Case.at(Case.F_PANEL)
        box(panel.x - 3.5, panel.y - 1.5, panel.x + 3.5, panel.y + 1.5, SLOT, 0.4f)
        for (i in 0 until 5) drawCircle(GOLD, 0.35f * s, p(panel.x - 2.4 + i * 1.2, panel.y))
        benchText(ctx, "F_PANEL", p(panel.x, panel.y - 4.4), 1.8f * s, SILK)
    }
}
