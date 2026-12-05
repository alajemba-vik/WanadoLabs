package com.wanadolabs.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * Draws one [Glyph] in a square [side] long. Every coordinate and width is a share of that side, so
 * a glyph's drawing reads as its design (`line(.16f, .16f, .84f, .84f)`) and scales to any size.
 * [weight] is the glyph's usual line width.
 */
internal class GlyphPen(
    val scope: DrawScope,
    val color: Color,
    private val hole: Color?,
    val side: Float,
    private val weight: Float,
) {
    /** The glyph's usual line: [weight] wide, round ends. */
    val stroke = Stroke(side * weight, cap = StrokeCap.Round)

    fun at(x: Float, y: Float) = Offset(side * x, side * y)

    fun size(width: Float, height: Float) = Size(side * width, side * height)

    fun line(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        width: Float = weight,
        cap: StrokeCap = StrokeCap.Round,
    ) = scope.drawLine(color, at(x0, y0), at(x1, y1), side * width, cap)

    /** A stroked line through the points, given as x, y pairs. [round] also rounds the corners. */
    fun polyline(
        vararg xy: Float,
        closed: Boolean = false,
        round: Boolean = false,
    ) =
        scope.drawPath(
            path(xy, closed),
            color,
            style =
                if (round) Stroke(stroke.width, cap = StrokeCap.Round, join = StrokeJoin.Round)
                else stroke,
        )

    /** A filled shape through the points, given as x, y pairs. */
    fun fill(vararg xy: Float) = scope.drawPath(path(xy, closed = true), color)

    fun fill(path: Path) = scope.drawPath(path, color)

    fun dot(
        radius: Float,
        x: Float,
        y: Float,
    ) = scope.drawCircle(color, side * radius, at(x, y))

    fun ring(
        radius: Float,
        x: Float,
        y: Float,
    ) = scope.drawCircle(color, side * radius, at(x, y), style = stroke)

    /** A rounded outline, like a phone's body. */
    fun frame(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        corner: Float,
        line: Float,
    ) =
        scope.drawRoundRect(
            color,
            at(x, y),
            size(width, height),
            CornerRadius(side * corner),
            style = Stroke(side * line),
        )

    /** A hole: painted the background colour when known, otherwise cleared. */
    fun punch(radius: Float, center: Offset) =
        if (hole != null) scope.drawCircle(hole, radius, center)
        else scope.drawCircle(Color.Black, radius, center, blendMode = BlendMode.Clear)

    private fun path(xy: FloatArray, closed: Boolean) =
        Path().apply {
            moveTo(side * xy[0], side * xy[1])
            for (i in 2 until xy.size step 2) lineTo(side * xy[i], side * xy[i + 1])
            if (closed) close()
        }
}
