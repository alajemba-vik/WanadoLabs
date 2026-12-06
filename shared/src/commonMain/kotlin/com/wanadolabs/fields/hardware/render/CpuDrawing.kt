package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.ui.bench.METAL_DARK
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint

/*
 * The processor, the thermal paste tube and the cooler with its fan.
 */

/**
 * A desktop CPU: green carrier board, nickel-plated heat spreader, and the gold triangle that marks
 * pin 1. In the tray ([inTray]) the triangle is drawn bigger and outlined, so which way round the
 * CPU is can be seen before it goes in.
 */
internal fun DrawScope.drawCpu(
    c: Offset,
    s: Float,
    rotated: Boolean,
    ctx: RenderCtx,
    inTray: Boolean = false,
) {
    block(c, 18 * s, 18 * s, SUBSTRATE, 1.0f * s, s, depth = .5f, height = 1.5f)
    for (i in 0 until 6) drawRect(
        GOLD.copy(alpha = .7f),
        c + Offset((-7f + i * 2.6f) * s, 7.6f * s),
        Size(.9f * s, .6f * s),
    )
    val spreader = 13.6f * s // the integrated heat spreader's side
    val tl = c - Offset(spreader / 2, spreader / 2)
    softShadow(tl, Size(spreader, spreader), 1.4f * s, 1f, s)
    drawRoundRect(
        metalBrush(tl, tl + Offset(spreader, spreader), Color(0xFFCFD3D8)),
        tl,
        Size(spreader, spreader),
        CornerRadius(1.4f * s),
    )
    drawRoundRect(
        Color.White.copy(alpha = .35f),
        tl + Offset(.3f * s, .3f * s),
        Size(spreader - .6f * s, spreader - .6f * s),
        CornerRadius(1.2f * s),
        style = Stroke(.25f * s),
    )
    benchText(ctx, "CPU", c, 3.0f * s, METAL_DARK.shade(.25f))
    // Pin 1's triangle sits top left; turned round, it ends up bottom right, pointing back.
    val corner = if (rotated) c + Offset(8.6f * s, 8.6f * s) else c + Offset(-8.6f * s, -8.6f * s)
    val inward = if (rotated) -1f else 1f
    val side = (if (inTray) TRAY_MARK_MM else MARK_MM) * s
    val mark =
        Path().apply {
            moveTo(corner.x, corner.y)
            lineTo(corner.x + inward * side, corner.y)
            lineTo(corner.x, corner.y + inward * side)
            close()
        }
    drawPath(mark, GOLD)
    if (inTray) drawPath(mark, METAL_DARK.shade(.4f), style = Stroke(.35f * s))
}

/** The side (mm) of the pin-1 triangle on a CPU, and on one waiting in the tray. */
private const val MARK_MM = 3.4f
private const val TRAY_MARK_MM = 6f

/** A syringe of thermal paste: clear barrel, grey paste, white plunger. */
internal fun DrawScope.drawPasteTube(c: Offset, s: Float) {
    val tl = c + Offset(-2.2f * s, -4f * s)
    softShadow(tl, Size(4.4f * s, 11f * s), 1.4f * s, 1.5f, s)
    drawRoundRect(
        Color(0xFFF2F4F5),
        c + Offset(-1.4f * s, 6.5f * s),
        Size(2.8f * s, 2.6f * s),
        CornerRadius(.5f * s),
    )
    drawRoundRect(
        Brush.horizontalGradient(
            listOf(Color(0xFF8E959B), Color(0xFFB8BEC3), Color(0xFF6C7379)),
            tl.x,
            tl.x + 4.4f * s,
        ),
        tl + Offset(.4f * s, 3f * s),
        Size(3.6f * s, 7.6f * s),
        CornerRadius(1f * s),
    )
    drawRoundRect(
        Color.White.copy(alpha = .35f),
        tl,
        Size(4.4f * s, 11f * s),
        CornerRadius(1.4f * s),
    )
    drawRoundRect(
        Color.White.copy(alpha = .6f),
        tl,
        Size(4.4f * s, 11f * s),
        CornerRadius(1.4f * s),
        style = Stroke(.25f * s),
    )
    drawRoundRect(
        Color(0xFF9AA1A7),
        c + Offset(-.6f * s, -6.4f * s),
        Size(1.2f * s, 2.6f * s),
        CornerRadius(.4f * s),
    )
}

/** A dot of thermal paste on the CPU, before the cooler spreads it. */
internal fun DrawScope.drawPasteDot(c: Offset, s: Float) {
    drawCircle(METAL_DARK, 2.4f * s, c)
    drawCircle(METAL, 1.6f * s, c + Offset(-0.4f * s, -0.4f * s))
}

/**
 * A fan seen from the front: frame, translucent swept blades and the hub. Spinning blades blur into
 * a disc.
 */
internal fun DrawScope.fan(
    c: Offset,
    r: Float,
    spin: Boolean,
    ctx: RenderCtx,
    frame: Color = SHROUD,
) {
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFF0B0C0D), Color(0xFF1B1D20)), c, r),
        r * 0.94f,
        c,
    )
    val angle = if (spin) (ctx.timeSec * 900f) % 360f else 18f
    if (spin)
        drawCircle(
            Brush.radialGradient(
                listOf(
                    Color(0xFF4A5056).copy(alpha = .55f),
                    Color(0xFF3A3F44).copy(alpha = .35f),
                    Color.Transparent,
                ),
                c,
                r * .9f,
            ),
            r * .9f,
            c,
        )
    rotate(angle, c) {
        for (i in 0 until 7) rotate(i * 360f / 7, c) {
            val blade =
                Path().apply {
                    moveTo(c.x, c.y - r * .26f)
                    cubicTo(
                        c.x + r * .30f,
                        c.y - r * .45f,
                        c.x + r * .34f,
                        c.y - r * .78f,
                        c.x + r * .10f,
                        c.y - r * .88f,
                    )
                    cubicTo(
                        c.x - r * .12f,
                        c.y - r * .70f,
                        c.x - r * .14f,
                        c.y - r * .42f,
                        c.x,
                        c.y - r * .26f,
                    )
                }
            drawPath(blade, Color(0xFF5B6268).copy(alpha = if (spin) .35f else .92f))
            drawPath(
                blade,
                Color.White.copy(alpha = if (spin) .04f else .10f),
                style = Stroke(r * .02f),
            )
        }
    }
    drawCircle(
        Brush.radialGradient(
            listOf(frame.tint(.25f), frame),
            c - Offset(r * .08f, r * .08f),
            r * .3f,
        ),
        r * 0.28f,
        c,
    )
    drawCircle(AQUA.copy(alpha = if (spin) 0.9f else 0.35f), r * 0.10f, c)
}

/** A tower cooler seen from above: its square shroud, four mounting screws and the fan. */
internal fun DrawScope.drawCooler(
    c: Offset,
    s: Float,
    spin: Boolean,
    ctx: RenderCtx,
) {
    block(c, 32 * s, 32 * s, SHROUD, 4 * s, s, depth = 1.5f, height = 7f)
    drawCircle(Color.Black.copy(alpha = .5f), 14.6f * s, c)
    for (corner in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) {
        val at = c + Offset(corner.first * 13.5f * s, corner.second * 13.5f * s)
        drawCircle(Color.Black.copy(alpha = .5f), 1.5f * s, at)
        drawCircle(metalBrush(at - Offset(s, s), at + Offset(s, s)), 1.2f * s, at)
        drawLine(
            Color.Black.copy(alpha = .4f),
            at - Offset(.6f * s, 0f),
            at + Offset(.6f * s, 0f),
            .25f * s,
        )
    }
    fan(c, 14 * s, spin, ctx)
    // Its fan lead ends in a small plug at the corner, where the fan cable starts.
    rect(c + socketOffset(Case.COOLER_FAN, Case.at(Case.COOLER), s), 3f * s, 2f * s, PLUG, 0.4f * s)
}
