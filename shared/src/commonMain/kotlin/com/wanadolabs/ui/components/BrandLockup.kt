package com.wanadolabs.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.sidebar_app_name

/**
 * The app icon's mark: two plum rails meeting at an amber spark, on an ink tile. Drawn in the
 * icon's own 120-unit grid and scaled to fit.
 */
@Composable
fun BrandMark(modifier: Modifier = Modifier) {
    Canvas(modifier.size(BRAND_MARK)) {
        val factor = size.minDimension / MARK_GRID
        scale(factor, factor, Offset.Zero) {
            drawRoundRect(
                Ink.ink,
                size = Size(MARK_GRID, MARK_GRID),
                cornerRadius = CornerRadius(25f, 25f),
            )
            val rail = Stroke(15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawPath(
                Path().apply {
                    moveTo(24f, 24f)
                    lineTo(24f, 52f)
                    cubicTo(24f, 69.3333f, 32.6667f, 78f, 50f, 78f)
                    lineTo(69f, 78f)
                },
                Ink.brandLight,
                style = rail,
            )
            drawPath(
                Path().apply {
                    moveTo(96f, 96f)
                    lineTo(96f, 68f)
                    cubicTo(96f, 50.6667f, 87.3333f, 42f, 70f, 42f)
                    lineTo(51f, 42f)
                },
                Ink.brandLight,
                style = rail,
            )
            drawPath(
                Path().apply {
                    moveTo(60f, 44f)
                    lineTo(76f, 60f)
                    lineTo(60f, 76f)
                    lineTo(44f, 60f)
                    close()
                },
                Ink.apricot,
            )
        }
    }
}

private val BRAND_MARK = 32.dp

/** The side of the grid the mark is designed on. */
private const val MARK_GRID = 120f

/** The mark and the app's name side by side. */
@Composable
fun BrandLockup(modifier: Modifier = Modifier) {
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        BrandMark()
        Txt(stringResource(Res.string.sidebar_app_name), Type.title, Ink.ink, maxLines = 1)
    }
}
