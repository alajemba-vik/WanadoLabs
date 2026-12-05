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
import com.wanadolabs.fields.electronics.sim.Breadboard
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.tint

/**
 * A half-size solderless breadboard in white ABS: a moulded top with a visible edge, the recessed
 * channel down the middle, printed rails and labels, and square holes with a glint of the spring
 * clip inside.
 */
internal fun DrawScope.drawBoard(
    cam: Camera,
    ctx: RenderCtx,
    s: Float,
) {
    val tl = cam.toPx(0.0, 0.0)
    val size = Size(Breadboard.WIDTH.toFloat() * s, Breadboard.HEIGHT.toFloat() * s)
    val corner = CornerRadius(1.6f * s)
    softShadow(tl, size, 1.6f * s, 6f, s)
    drawRoundRect(BOARD.shade(.20f), tl + Offset(0f, 1.6f * s), size, corner)
    drawRoundRect(
        Brush.verticalGradient(
            listOf(BOARD.tint(.45f), BOARD, BOARD.shade(.035f)),
            tl.y,
            tl.y + size.height,
        ),
        tl,
        size,
        corner,
    )
    drawRoundRect(
        Color.White.copy(alpha = .55f),
        tl + Offset(.2f * s, .2f * s),
        Size(size.width - .4f * s, size.height - .4f * s),
        corner,
        style = Stroke(.3f * s),
    )
    // The centre channel: a groove, shadowed at its upper wall and lit along its lower lip.
    val groove = cam.toPx(0.0, 26.3)
    val grooveH = 2.4f * s
    drawRect(
        Brush.verticalGradient(
            listOf(BOARD.shade(.24f), BOARD.shade(.11f), BOARD.shade(.05f)),
            groove.y,
            groove.y + grooveH,
        ),
        groove,
        Size(size.width, grooveH),
    )
    drawLine(
        Color.White.copy(alpha = .7f),
        Offset(groove.x, groove.y + grooveH),
        Offset(groove.x + size.width, groove.y + grooveH),
        .25f * s,
    )
    // The printed red and blue lines along each pair of rails.
    fun rail(y: Double, color: Color) =
        drawLine(
            color,
            cam.toPx(Breadboard.colX(2) - 1.0, y),
            cam.toPx(Breadboard.colX(Breadboard.COLUMNS) + 1.0, y),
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
        val hole = cam.toPx(checkNotNull(Breadboard.pos(socket)))
        drawRect(HOLE_RIM, Offset(hole.x - outer / 2, hole.y - outer / 2), Size(outer, outer))
        drawRect(HOLE, Offset(hole.x - inner / 2, hole.y - inner / 2), Size(inner, inner))
        drawRect(
            HOLE_CLIP,
            Offset(hole.x - inner * .32f, hole.y + inner * .14f),
            Size(inner * .64f, inner * .26f),
        )
    }
    // The printing is too small to read until the bench is zoomed in.
    if (s > READABLE_PRINT_SCALE) {
        fun print(
            text: String,
            x: Double,
            y: Double,
        ) = benchText(ctx, text, cam.toPx(x, y), 1.7f * s, PRINT, FontWeight.Medium)
        for (col in listOf(1, 5, 10, 15, 20, 25, 30)) {
            print(col.toString(), Breadboard.colX(col), 10.9)
            print(col.toString(), Breadboard.colX(col), 44.1)
        }
        for (row in Breadboard.UPPER + Breadboard.LOWER) {
            val y = Breadboard.ROW_Y.getValue(row)
            print(row, 1.7, y)
            print(row, Breadboard.WIDTH - 1.7, y)
        }
        for (rail in Breadboard.RAILS) {
            val plus = rail in Breadboard.PLUS_RAILS
            benchText(
                ctx,
                if (plus) "+" else "−",
                cam.toPx(1.9, Breadboard.ROW_Y.getValue(rail)),
                2.2f * s,
                if (plus) RAIL_RED else RAIL_BLUE,
            )
        }
    }
}
