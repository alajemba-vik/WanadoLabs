package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.core.json.get
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint

/** The motherboard on its standoffs, with the rear I/O, the VRM heatsinks and the chipset. */
internal fun DrawScope.drawMotherboard(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        // Motherboard: matte black, standing on brass standoffs.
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
    with(mm) {
        // CPU socket: the steel load plate and its lever, the pin field and the gold corner mark.
        softShadow(p(23.0, 15.0), sz(26.0, 26.0), 1.5f * s, 1.5f, s)
        boxBrush(23.0, 15.0, 49.0, 41.0, metalBrush(p(23.0, 15.0), p(49.0, 41.0)), 1.5f)
        box(26.0, 18.0, 46.0, 38.0, Color(0xFF3B3F44), 1f)
        for (i in 0 until 7) for (j in 0 until 7) drawCircle(
            GOLD.copy(alpha = 0.60f),
            0.30f * s,
            p(28.5 + i * 2.5, 20.5 + j * 2.5),
        )
        drawPath(
            Path().apply {
                val a = p(26.0, 18.0)
                moveTo(a.x, a.y)
                lineTo(a.x + 4 * s, a.y)
                lineTo(a.x, a.y + 4 * s)
                close()
            },
            GOLD,
        )
        drawLine(METAL.shade(.25f), p(50.5, 17.0), p(50.5, 40.0), .9f * s, StrokeCap.Round)
        drawLine(METAL.tint(.3f), p(50.3, 17.0), p(50.3, 40.0), .35f * s, StrokeCap.Round)
        drawLine(METAL.shade(.25f), p(50.5, 40.0), p(47.5, 41.5), .9f * s, StrokeCap.Round)
        for (h in listOf(21.0 to 13.0, 51.0 to 13.0, 21.0 to 43.0, 51.0 to 43.0)) {
            drawCircle(Color.Black.copy(alpha = .5f), 1.15f * s, p(h.first, h.second))
            drawCircle(METAL, 0.8f * s, p(h.first, h.second))
        }
        text(ctx, "CPU", p(36.0, 42.6), 2.2f * s, SILK)
    }
}

/** The four memory slots, labelled, with their latches. */
internal fun DrawScope.drawMemorySlots(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        // Memory slots with their latches. Real boards colour the slots to fill first; here A2 and
        // B2.
        for ((i, name) in listOf("A1", "A2", "B1", "B2").withIndex()) {
            val x = 64.0 + i * 6
            val col = if (name.endsWith("2")) SLOT_ALT else SLOT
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
            text(ctx, name, p(x, 55.0), 2.0f * s, SILK)
        }
    }
}

/** The 24-pin, CPU 8-pin and CPU fan headers. */
internal fun DrawScope.drawPowerHeaders(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        // Power headers.
        box(93.5, 25.0, 98.5, 43.0, SLOT, 0.8f)
        for (i in 0 until 12) for (dx in listOf(95.0, 97.0)) {
            drawRect(Color.Black, p(dx - .55, 26.0 + i * 1.45 - .5), sz(1.1, 1.0))
            drawCircle(GOLD.copy(alpha = .5f), .22f * s, p(dx, 26.0 + i * 1.45))
        }
        text(ctx, "24-PIN", p(91.0, 22.0), 2.0f * s, SILK)
        box(7.5, 3.0, 16.5, 7.0, SLOT, 0.6f)
        for (i in 0 until 4) for (j in 0 until 2) drawRect(
            Color.Black,
            p(8.4 + i * 2.0, 3.6 + j * 1.8),
            sz(1.2, 1.1),
        )
        text(ctx, "CPU 8-PIN", p(12.0, 9.6), 2.0f * s, SILK)
        box(57.5, 4.0, 62.5, 6.0, Color(0xFFEDEBE6), 0.4f)
        text(ctx, "CPU_FAN", p(60.0, 8.4), 1.8f * s, SILK)
    }
}

/** The debug lights: the first stage the board got stuck at stays lit. */
internal fun DrawScope.drawDebugLights(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        // Debug lights: the first place the board got stuck stays lit.
        val led = ctx.facts["board.led"] as? String ?: ""
        for ((i, name) in listOf("CPU", "DRAM", "VGA", "BOOT").withIndex()) {
            val y = 50.0 + i * 5
            val on = led == name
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
            text(ctx, name, p(89.5, y), 1.8f * s, if (on) CREAM else SILK.copy(alpha = 0.75f))
        }
    }
}

/** The M.2 slot, the PCIe slots, the board’s HDMI port and the front-panel header. */
internal fun DrawScope.drawExpansion(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        // Storage and expansion.
        box(29.0, 54.0, 31.5, 58.0, SLOT, 0.4f)
        drawCircle(Color(0xFFB8A46A), 1.1f * s, p(52.0, 56.0))
        drawCircle(METAL, 0.7f * s, p(52.0, 56.0))
        text(ctx, "M.2", p(40.0, 60.6), 2.0f * s, SILK)
        for ((y, label) in listOf(70.0 to "PCIe x16", 98.0 to "PCIe x4")) {
            if (label == "PCIe x16")
                boxBrush(
                    12.4,
                    y - 2.3,
                    79.6,
                    y + 2.3,
                    metalBrush(p(12.4, y - 2.3), p(79.6, y + 2.3)),
                    0.7f,
                ) // steel-armoured slot
            boxBrush(
                13.0,
                y - 1.8,
                79.0,
                y + 1.8,
                Brush.verticalGradient(
                    listOf(SLOT.tint(.12f), SLOT, SLOT.shade(.3f)),
                    p(0.0, y - 1.8).y,
                    p(0.0, y + 1.8).y,
                ),
                0.6f,
            )
            drawLine(Color.Black, p(14.0, y), p(78.0, y), .5f * s)
            box(79.5, y - 1.8, 82.0, y + 1.8, SLOT_ALT, 0.4f)
            text(ctx, label, p(46.0, y + 5.4), 2.2f * s, SILK)
        }

        // The board's HDMI port and the front-panel header.
        box(1.5, 42.5, 6.0, 45.5, PLUG, 0.5f)
        boxBrush(1.2, 42.2, 6.2, 45.8, metalBrush(p(1.2, 42.2), p(6.2, 45.8)), .5f)
        box(1.9, 43.1, 5.5, 44.9, PLUG, .3f)
        text(ctx, "HDMI", p(10.0, 48.6), 1.8f * s, SILK)
        box(10.5, 111.5, 17.5, 114.5, SLOT, 0.4f)
        for (i in 0 until 5) drawCircle(GOLD, 0.35f * s, p(11.6 + i * 1.2, 113.0))
        text(ctx, "F_PANEL", p(14.0, 108.6), 1.8f * s, SILK)
    }
}
