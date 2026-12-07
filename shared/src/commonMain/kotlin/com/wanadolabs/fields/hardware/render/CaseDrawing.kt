package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.PcPart
import com.wanadolabs.ui.bench.METAL_DARK
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint

/** The plastic front panel. */
private val BEZEL = Color(0xFF26292D)

/**
 * The tower case lying on its side with its side panel off, seen from above: an open steel box. Its
 * walls show their thickness as a folded rim where the side panel sat, the floor (the motherboard
 * tray) is shaded where the walls stand over it, and the rear wall carries the board's I/O shield
 * and the expansion-slot covers. The plastic front panel, with the power button and the front-panel
 * cable, runs down the right.
 */
internal fun DrawScope.drawCase(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        val x0 = Case.REAR_OUT
        val y0 = Case.TOP_OUT
        val x1 = Case.FRONT_OUT
        val y1 = Case.BOTTOM_OUT
        // The box stands on the desk: a broad soft shadow and a dark contact line along its foot.
        softShadow(at(x0, y0), span(x1 - x0, y1 - y0), 4f * s, 14f, s)
        box(x0, y0 + 2.5, x1, y1 + 2.5, CASE_EDGE.shade(.55f), 4f)
        // The walls' top edges: the folded steel rim the side panel sat on.
        boxBrush(x0, y0, x1, y1, metalBrush(at(x0, y0), at(x1, y1), CASE_EDGE), 4f)
        drawRoundRect(
            Color.White.copy(alpha = .22f),
            at(x0 + .3, y0 + .3),
            span(x1 - x0 - .6, y1 - y0 - .6),
            CornerRadius(3.8f * s),
            style = Stroke(.35f * s),
        )
        // The inside: the motherboard tray, darker towards the walls that shade it.
        val ix0 = Case.REAR_IN
        val iy0 = Case.TOP_IN
        val ix1 = Case.FRONT_IN
        val iy1 = Case.BOTTOM_IN
        boxBrush(
            ix0,
            iy0,
            ix1,
            iy1,
            Brush.linearGradient(
                listOf(CASE.tint(.06f), CASE, CASE.shade(.10f)),
                at(ix0, iy0),
                at(ix1, iy1),
            ),
            2f,
        )
        // The inner faces of the walls: those facing the light (right and bottom) catch it, the
        // rear and top walls throw a shadow on the tray.
        boxBrush(
            ix0,
            iy0,
            ix0 + 5.0,
            iy1,
            Brush.horizontalGradient(
                listOf(Color.Black.copy(alpha = .45f), Color.Transparent),
                at(ix0, 0.0).x,
                at(ix0 + 5.0, 0.0).x,
            ),
            2f,
        )
        boxBrush(
            ix0,
            iy0,
            ix1,
            iy0 + 5.0,
            Brush.verticalGradient(
                listOf(Color.Black.copy(alpha = .40f), Color.Transparent),
                at(0.0, iy0).y,
                at(0.0, iy0 + 5.0).y,
            ),
            2f,
        )
        boxBrush(
            ix1 - 1.6,
            iy0,
            ix1,
            iy1,
            Brush.horizontalGradient(
                listOf(Color.Transparent, CASE_EDGE.tint(.25f).copy(alpha = .55f)),
                at(ix1 - 1.6, 0.0).x,
                at(ix1, 0.0).x,
            ),
            1f,
        )
        boxBrush(
            ix0,
            iy1 - 1.6,
            ix1,
            iy1,
            Brush.verticalGradient(
                listOf(Color.Transparent, CASE_EDGE.tint(.20f).copy(alpha = .5f)),
                at(0.0, iy1 - 1.6).y,
                at(0.0, iy1).y,
            ),
            1f,
        )
        drawRoundRect(
            Color.Black.copy(alpha = .55f),
            at(ix0, iy0),
            span(ix1 - ix0, iy1 - iy0),
            CornerRadius(2 * s),
            style = Stroke(.5f * s),
        )
        drawRearWall(mm, ctx)
        drawFrontPanel(mm, ctx)
        // Rubber grommets where cables pass behind the motherboard tray.
        for (y in listOf(30.0, 70.0, 110.0)) {
            box(100.6, y - 5.0, 102.6, y + 5.0, Color(0xFF15171A), 1f)
            box(100.9, y - 4.4, 101.6, y + 4.4, Color.White.copy(alpha = .06f), .5f)
        }
        // The PSU bay: a dashed outline the size of the power supply, round its socket.
        val bay = Case.at(Case.PSU_BAY)
        val (psuW, psuH) = sizeOf(PcPart.PSU)
        drawRoundRect(
            Color.White.copy(alpha = .14f),
            at(bay.x - psuW / 2, bay.y - psuH / 2),
            span(psuW, psuH),
            CornerRadius(2 * s),
            style =
                Stroke(
                    0.45f * s,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * s, 1.5f * s)),
                ),
        )
        benchText(ctx, "PSU BAY", at(bay.x, bay.y + 6.0), 2.4f * s, SILK.copy(alpha = 0.35f))
    }
}

/**
 * The rear wall: the I/O shield round the board's ports (USB above, HDMI below) and a slot cover
 * for each expansion slot, which a graphics card's bracket replaces. Display cables plug into these
 * from outside the case.
 */
private fun DrawScope.drawRearWall(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        val x0 = Case.REAR_OUT + .6
        val x1 = Case.REAR_IN
        boxBrush(
            x0,
            Case.IO_TOP,
            x1,
            Case.IO_BOTTOM,
            metalBrush(at(x0, Case.IO_TOP), at(x1, Case.IO_BOTTOM), Color(0xFF8A9199)),
            .6f,
        )
        for (y in listOf(15.0, 20.0, 25.0, 30.0)) {
            box(x0 + .5, y - 1.5, x1 - .4, y + 1.5, METAL_DARK, .3f)
            box(x0 + 1.0, y - .8, x1 - .9, y + .8, Color(0xFF2F5FD0), .2f)
        }
        val hdmi = Case.at(Case.MB_HDMI)
        drawPort(mm, hdmi.x, hdmi.y)
        benchText(ctx, "HDMI", at(hdmi.x, hdmi.y + 3.8), 1.6f * s, SILK)
        for (slot in Case.EXPANSION_SLOTS) {
            val y = Case.at(slot.display).y
            boxBrush(
                x0,
                y - 11.0,
                x1,
                y + 11.0,
                metalBrush(at(x0, y - 11.0), at(x1, y + 11.0), Color(0xFF7C838B)),
                .5f,
            )
            // Vent slots punched in the cover.
            for (i in 0 until 5) box(
                x0 + 1.3,
                y - 8.5 + i * 3.6,
                x1 - 1.3,
                y - 7.3 + i * 3.6,
                Color.Black.copy(alpha = .45f),
                .3f,
            )
        }
        benchText(ctx, "REAR", at(Case.REAR_PORTS_X, 140.0), 2.0f * s, SILK.copy(alpha = .45f))
    }
}

/** An HDMI port seen in a metal plate, its opening facing out of the case. */
internal fun DrawScope.drawPort(mm: Mm, x: Double, y: Double) {
    with(mm) {
        boxBrush(
            x - 1.8,
            y - 2.6,
            x + 1.8,
            y + 2.6,
            metalBrush(at(x - 1.8, y - 2.6), at(x + 1.8, y + 2.6)),
            .5f,
        )
        box(x - 1.0, y - 2.0, x + 1.0, y + 2.0, PLUG, .3f)
    }
}

/** The plastic front panel down the right, with the power button and the front-panel socket. */
private fun DrawScope.drawFrontPanel(mm: Mm, ctx: RenderCtx) {
    with(mm) {
        val x0 = Case.FRONT_IN + 2.0
        val x1 = Case.FRONT_OUT - .8
        boxBrush(
            x0,
            Case.TOP_OUT + .8,
            x1,
            Case.BOTTOM_OUT - .8,
            Brush.horizontalGradient(
                listOf(BEZEL.tint(.10f), BEZEL, BEZEL.shade(.25f)),
                at(x0, 0.0).x,
                at(x1, 0.0).x,
            ),
            3f,
        )
        // Mesh over the intake fans.
        for (row in 0 until 22) {
            val y = 80.0 + row * 2.4
            if (y > 112.0 && y < 128.0) continue
            for (col in 0 until 4) drawCircle(
                Color.Black.copy(alpha = .5f),
                .45f * s,
                at(x0 + 2.6 + col * 3.2 + (row % 2) * 1.6, y),
            )
        }
        val frontPanel = Case.at(Case.CASE_FP)
        benchText(ctx, "FRONT", at(Case.FRONT_X, 30.0), 2.4f * s, SILK.copy(alpha = 0.5f))
        drawCircle(PLUG, 1.4f * s, at(frontPanel.x, frontPanel.y))
    }
}

/**
 * The case's steel side panel, drawn over the open box while it is on: a pressed sheet with a
 * folded edge, a vent near the front and the two thumbscrews at the back that hold it. Off the
 * case, it lies flat in the parts tray.
 */
internal fun DrawScope.drawSidePanel(c: Offset, s: Float, inTray: Boolean) {
    val (wMm, hMm) = sizeOf(PcPart.PANEL)
    val w = (wMm * s).toFloat()
    val h = (hMm * s).toFloat()
    val topLeft = c - Offset(w / 2, h / 2)
    val sheet = Color(0xFF6E757D)
    if (!inTray) softShadow(topLeft, Size(w, h), 4f * s, 3f, s, .7f)
    drawRoundRect(
        sheet.shade(.45f),
        topLeft + Offset(0f, 1.2f * s),
        Size(w, h),
        CornerRadius(4f * s),
    )
    drawRoundRect(
        Brush.linearGradient(
            listOf(sheet.tint(.22f), sheet, sheet.shade(.10f), sheet.tint(.08f)),
            topLeft,
            topLeft + Offset(w, h),
        ),
        topLeft,
        Size(w, h),
        CornerRadius(4f * s),
    )
    // The pressed recess that stiffens the sheet, and its lit folded edge.
    drawRoundRect(
        Color.Black.copy(alpha = .18f),
        topLeft + Offset(9f * s, 9f * s),
        Size(w - 18f * s, h - 18f * s),
        CornerRadius(3f * s),
        style = Stroke(.6f * s),
    )
    drawRoundRect(
        Color.White.copy(alpha = .25f),
        topLeft + Offset(.4f * s, .4f * s),
        Size(w - .8f * s, h - .8f * s),
        CornerRadius(3.8f * s),
        style = Stroke(.5f * s),
    )
    // A vent towards the front, over where the graphics card sits.
    for (row in 0 until 7) for (col in 0 until 9) drawRoundRect(
        Color.Black.copy(alpha = .35f),
        topLeft + Offset((w - 58f * s) + col * 5.4f * s, 70f * s + row * 4.4f * s),
        Size(3.6f * s, 1.6f * s),
        CornerRadius(.8f * s),
    )
    // The two thumbscrews on the back edge.
    for (y in listOf(.12f, .88f)) {
        val screw = topLeft + Offset(4f * s, h * y)
        drawCircle(Color.Black.copy(alpha = .35f), 2.6f * s, screw + Offset(.4f * s, .5f * s))
        drawCircle(
            metalBrush(screw - Offset(2.4f * s, 2.4f * s), screw + Offset(2.4f * s, 2.4f * s)),
            2.4f * s,
            screw,
        )
        for (i in 0 until 6) {
            val a = i * kotlin.math.PI.toFloat() / 3f
            drawLine(
                Color.Black.copy(alpha = .3f),
                screw + Offset(kotlin.math.cos(a) * 1.4f * s, kotlin.math.sin(a) * 1.4f * s),
                screw + Offset(kotlin.math.cos(a) * 2.3f * s, kotlin.math.sin(a) * 2.3f * s),
                .3f * s,
            )
        }
    }
}
