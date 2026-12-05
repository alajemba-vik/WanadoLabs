package com.wanadolabs.ui.bench

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlin.math.ceil
import kotlin.math.floor

/**
 * The worktop is a self-healing cutting mat, the surface real electronics benches use, in deep plum
 * so the bench belongs to the same product as every other screen. Its printed grid is drawn by
 * [drawMatGrid] with the bench camera, so it moves with the parts when the bench pans.
 */
internal val BenchMat = Color(0xFF4A4066)
private val MatLine = Color(0xFFE5D6F7)

/**
 * The mat, with soft light from a lamp above and to the upper left; the same surface fills behind
 * the system bars.
 */
@Composable
fun BenchSurface(modifier: Modifier) {
    Box(
        modifier.background(BenchMat).drawBehind {
            val lamp = Offset(size.width * 0.32f, size.height * 0.18f)
            drawRect(
                Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.03f),
                        Color.Black.copy(alpha = 0.18f),
                    ),
                    center = lamp,
                    radius = maxOf(size.width, size.height) * 0.95f,
                )
            )
        }
    )
}

/** The mat's grid spacing, in millimetres, and how many fine lines to each stronger one. */
private const val GRID_MM = 10
private const val BOLD_EVERY = 5

/** Below this many pixels between grid lines the grid is too fine to read, and is not drawn. */
private const val GRID_MIN_PX = 6f

/**
 * The mat's printed grid: a fine line every 10 mm and a stronger one every 50 mm, as on a real
 * cutting mat. Only the lines in view are drawn.
 */
fun DrawScope.drawMatGrid(cam: Camera) {
    if (cam.scale * GRID_MM < GRID_MIN_PX) return
    val topLeft = cam.toMm(Offset.Zero)
    val bottomRight = cam.toMm(Offset(size.width, size.height))
    val fine = MatLine.copy(alpha = 0.10f)
    val bold = MatLine.copy(alpha = 0.20f)
    fun line(index: Int, from: Offset, to: Offset) {
        val strong = index % BOLD_EVERY == 0
        drawLine(if (strong) bold else fine, from, to, if (strong) 1.4f else 1f)
    }
    for (i in floor(topLeft.x / GRID_MM).toInt()..ceil(bottomRight.x / GRID_MM).toInt()) {
        val x = cam.toPx(i * GRID_MM.toDouble(), 0.0).x
        line(i, Offset(x, 0f), Offset(x, size.height))
    }
    for (i in floor(topLeft.y / GRID_MM).toInt()..ceil(bottomRight.y / GRID_MM).toInt()) {
        val y = cam.toPx(0.0, i * GRID_MM.toDouble()).y
        line(i, Offset(0f, y), Offset(size.width, y))
    }
}
