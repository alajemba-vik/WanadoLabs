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

/**
 * The mat's printed grid: a fine line every 10 mm and a stronger one every 50 mm, as on a real
 * cutting mat. Only the lines in view are drawn.
 */
fun DrawScope.drawMatGrid(cam: Camera) {
    val tl = cam.toMm(Offset.Zero)
    val br = cam.toMm(Offset(size.width, size.height))
    val px = cam.scale
    if (px * 10 < 6f) return // too far out to read; skip the noise
    val fine = MatLine.copy(alpha = 0.10f)
    val bold = MatLine.copy(alpha = 0.20f)
    val first = floor(tl.x / 10).toInt()
    val last = ceil(br.x / 10).toInt()
    for (i in first..last) {
        val x = cam.toPx(i * 10.0, 0.0).x
        drawLine(
            if (i % 5 == 0) bold else fine,
            Offset(x, 0f),
            Offset(x, size.height),
            if (i % 5 == 0) 1.4f else 1f,
        )
    }
    val top = floor(tl.y / 10).toInt()
    val bottom = ceil(br.y / 10).toInt()
    for (j in top..bottom) {
        val y = cam.toPx(0.0, j * 10.0).y
        drawLine(
            if (j % 5 == 0) bold else fine,
            Offset(0f, y),
            Offset(size.width, y),
            if (j % 5 == 0) 1.4f else 1f,
        )
    }
}
