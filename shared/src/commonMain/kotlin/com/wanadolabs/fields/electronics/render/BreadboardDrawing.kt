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
import com.wanadolabs.core.json.get
import com.wanadolabs.fields.electronics.sim.Breadboard
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint

/*
 * The breadboard: its body, holes, rails and printed labels.
 */

/**
 * A half-size solderless breadboard in white ABS: a moulded top with a visible edge, the recessed
 * channel down the middle, printed rails and labels, and square holes with a glint of the spring
 * clip inside.
 */
internal fun DrawScope.drawBoard(cam: Camera, ctx: RenderCtx, s: Float) {
    val tl = cam.toPx(0.0, 0.0)
    val size = Size(Breadboard.WIDTH.toFloat() * s, Breadboard.HEIGHT.toFloat() * s)
    val r = CornerRadius(1.6f * s)
    softShadow(tl, size, 1.6f * s, 6f, s)
    drawRoundRect(BOARD.shade(.20f), tl + Offset(0f, 1.6f * s), size, r)
    drawRoundRect(
        Brush.verticalGradient(
            listOf(BOARD.tint(.45f), BOARD, BOARD.shade(.035f)),
            tl.y,
            tl.y + size.height,
        ),
        tl,
        size,
        r,
    )
    drawRoundRect(
        Color.White.copy(alpha = .55f),
        tl + Offset(.2f * s, .2f * s),
        Size(size.width - .4f * s, size.height - .4f * s),
        r,
        style = Stroke(.3f * s),
    )
    // The centre channel: a groove, shadowed at its upper wall and lit along its lower lip.
    val g = cam.toPx(0.0, 26.3)
    val gh = 2.4f * s
    drawRect(
        Brush.verticalGradient(
            listOf(BOARD.shade(.24f), BOARD.shade(.11f), BOARD.shade(.05f)),
            g.y,
            g.y + gh,
        ),
        g,
        Size(size.width, gh),
    )
    drawLine(
        Color.White.copy(alpha = .7f),
        Offset(g.x, g.y + gh),
        Offset(g.x + size.width, g.y + gh),
        .25f * s,
    )
    fun rail(y: Double, color: Color) =
        drawLine(
            color,
            cam.toPx(Breadboard.colX(2) - 1.0, y),
            cam.toPx(Breadboard.colX(30) + 1.0, y),
            0.42f * s,
            StrokeCap.Round,
        )
    rail(2.9, RAIL_RED)
    rail(8.7, RAIL_BLUE)
    rail(46.3, RAIL_RED)
    rail(52.1, RAIL_BLUE)
    val outer = 1.46f * s
    val inner = 1.0f * s
    for (socket in Breadboard.all()) {
        val p = cam.toPx(Breadboard.pos(socket)!!)
        drawRect(HOLE_RIM, Offset(p.x - outer / 2, p.y - outer / 2), Size(outer, outer))
        drawRect(HOLE, Offset(p.x - inner / 2, p.y - inner / 2), Size(inner, inner))
        drawRect(
            HOLE_CLIP,
            Offset(p.x - inner * .32f, p.y + inner * .14f),
            Size(inner * .64f, inner * .26f),
        )
    }
    if (s > 3.2f) {
        for (c in listOf(1, 5, 10, 15, 20, 25, 30)) {
            label(
                ctx,
                c.toString(),
                cam.toPx(Breadboard.colX(c), 10.9),
                1.7f * s,
                PRINT,
                FontWeight.Medium,
            )
            label(
                ctx,
                c.toString(),
                cam.toPx(Breadboard.colX(c), 44.1),
                1.7f * s,
                PRINT,
                FontWeight.Medium,
            )
        }
        for (row in Breadboard.UPPER + Breadboard.LOWER) {
            val y = Breadboard.ROW_Y.getValue(row)
            label(ctx, row, cam.toPx(1.7, y), 1.7f * s, PRINT, FontWeight.Medium)
            label(
                ctx,
                row,
                cam.toPx(Breadboard.WIDTH - 1.7, y),
                1.7f * s,
                PRINT,
                FontWeight.Medium,
            )
        }
        label(ctx, "+", cam.toPx(1.9, 4.53), 2.2f * s, RAIL_RED)
        label(ctx, "−", cam.toPx(1.9, 7.07), 2.2f * s, RAIL_BLUE)
        label(ctx, "+", cam.toPx(1.9, 47.93), 2.2f * s, RAIL_RED)
        label(ctx, "−", cam.toPx(1.9, 50.47), 2.2f * s, RAIL_BLUE)
    }
}
