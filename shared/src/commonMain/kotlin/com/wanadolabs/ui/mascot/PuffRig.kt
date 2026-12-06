package com.wanadolabs.ui.mascot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.sqrt
import kotlinx.coroutines.delay

internal val LocalPuffTarget = compositionLocalOf<() -> Offset?> { { null } }

internal const val PUFF_RIG_FILE = "puff-eye-rig.png"
private const val CELL = 384
private const val ATLAS_COLUMNS = 5
private const val ATLAS_ROWS = 3
private val CELL_SIZE = IntSize(CELL, CELL)
private val CLOSED_LID = Color(0xFF2C2939)

internal fun ImageBitmap.validPuffRig(): Boolean =
    width == CELL * ATLAS_COLUMNS && height == CELL * ATLAS_ROWS

internal fun puffGaze(target: Offset?, centre: Offset?): Offset {
    if (target == null || centre == null) return Offset.Zero
    val delta = target - centre
    if (!delta.x.isFinite() || !delta.y.isFinite()) return Offset.Zero
    val distance = sqrt(delta.x * delta.x + delta.y * delta.y)
    if (!distance.isFinite() || distance < 1f) return Offset.Zero
    val denominator = maxOf(distance, 64f)
    return Offset(delta.x / denominator * 3.8f, delta.y / denominator * 2.8f)
}

@Composable
internal fun rememberPuffBlink(enabled: Boolean): State<Float> {
    val blink = remember { Animatable(0f) }
    LaunchedEffect(enabled) {
        blink.snapTo(0f)
        if (!enabled) return@LaunchedEffect
        val pauses = longArrayOf(3100L, 4700L, 3600L, 5200L)
        var index = 0
        while (true) {
            delay(pauses[index])
            blink.animateTo(1f, tween(90, easing = FastOutSlowInEasing))
            delay(35L)
            blink.animateTo(0f, tween(125, easing = FastOutSlowInEasing))
            index = (index + 1) % pauses.size
        }
    }
    return blink.asState()
}

@Composable
internal fun RiggedPuff(
    pose: PuffPose,
    sheet: ImageBitmap,
    rig: ImageBitmap,
    modifier: Modifier,
    tint: ColorFilter?,
    blink: State<Float>,
) {
    val target = LocalPuffTarget.current
    var centre by remember { mutableStateOf<Offset?>(null) }
    val desired = puffGaze(target(), centre)
    val gazeX = animateFloatAsState(desired.x, tween(145), label = "Puff gaze X")
    val gazeY = animateFloatAsState(desired.y, tween(145), label = "Puff gaze Y")
    val eyeGeometry = remember(pose) { geometry(pose) }

    Canvas(
        modifier.onGloballyPositioned { coordinates ->
            centre =
                coordinates.positionInRoot() +
                    Offset(coordinates.size.width / 2f, coordinates.size.height / 2f)
        }
    ) {
        val fit = minOf(size.width / CELL, size.height / CELL)
        if (fit <= 0f || !fit.isFinite()) return@Canvas
        val left = (size.width - CELL * fit) / 2f
        val top = (size.height - CELL * fit) / 2f
        translate(left, top) {
            scale(fit, fit, pivot = Offset.Zero) {
                val slot = pose.ordinal
                drawCell(sheet, slot % 2, slot / 2, tint)
                val row = pose.rigRow ?: return@scale
                val dx = gazeX.value
                val dy = gazeY.value
                val amount = blink.value
                val gazeAlpha =
                    (maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) / .8f).coerceIn(0f, 1f)
                eyeGeometry.forEachIndexed { index, eye ->
                    if (gazeAlpha > .01f) {
                        drawCell(rig, index * 2 + 1, row, tint, gazeAlpha)
                        clipPath(eye.outline) {
                            translate(dx, dy) {
                                drawCell(rig, index * 2 + 2, row, tint, gazeAlpha)
                            }
                        }
                    }
                    if (amount > .001f) drawLid(rig, row, eye, amount, tint)
                }
            }
        }
    }
}

private val PuffPose.rigRow: Int?
    get() =
        when (this) {
            PuffPose.Calm -> 0
            PuffPose.Focus -> 1
            PuffPose.Cheer -> null
            PuffPose.Concern -> 2
        }

private fun DrawScope.drawCell(
    image: ImageBitmap,
    column: Int,
    row: Int,
    tint: ColorFilter?,
    alpha: Float = 1f,
) {
    drawImage(
        image = image,
        srcOffset = IntOffset(column * CELL, row * CELL),
        srcSize = CELL_SIZE,
        dstOffset = IntOffset.Zero,
        dstSize = CELL_SIZE,
        alpha = alpha,
        colorFilter = tint,
        filterQuality = FilterQuality.Medium,
    )
}

private class EyeGeometry(points: List<Offset>) {
    val left = points.minOf { it.x } - 4f
    val right = points.maxOf { it.x } + 4f
    val top = points.minOf { it.y } - 4f
    val bottom = points.maxOf { it.y } + 4f
    val middle = (left + right) / 2f
    val seam = (top + bottom) / 2f + 5f
    val outline =
        Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
            close()
        }
}

private fun DrawScope.drawLid(
    rig: ImageBitmap,
    row: Int,
    eye: EyeGeometry,
    amount: Float,
    tint: ColorFilter?,
) {
    val upper = eye.top + (eye.seam - eye.top) * amount
    val lower = eye.bottom - (eye.bottom - eye.seam) * amount
    val curve = 12f * amount * (1f - amount)
    val topLid =
        Path().apply {
            moveTo(eye.left, eye.top)
            lineTo(eye.right, eye.top)
            lineTo(eye.right, upper)
            quadraticTo(eye.middle, upper + curve, eye.left, upper)
            close()
        }
    val bottomLid =
        Path().apply {
            moveTo(eye.left, eye.bottom)
            lineTo(eye.right, eye.bottom)
            lineTo(eye.right, lower)
            quadraticTo(eye.middle, lower - curve, eye.left, lower)
            close()
        }
    if (amount >= .98f) {
        val closed =
            Path().apply {
                addRect(Rect(eye.left, eye.top, eye.right, eye.bottom))
            }
        clipPath(closed) { drawCell(rig, 0, row, tint) }
    } else {
        clipPath(topLid) { drawCell(rig, 0, row, tint) }
        clipPath(bottomLid) { drawCell(rig, 0, row, tint) }
    }
    val opacity = ((amount - .72f) / .28f).coerceIn(0f, 1f)
    if (opacity > 0f) {
        val crease =
            Path().apply {
                moveTo(eye.middle - 19f, eye.seam - 2f)
                quadraticTo(eye.middle, eye.seam + 7f, eye.middle + 19f, eye.seam - 2f)
            }
        drawPath(
            crease,
            CLOSED_LID.copy(alpha = opacity),
            style = Stroke(width = 3.4f, cap = StrokeCap.Round),
            colorFilter = tint,
        )
    }
}

private fun geometry(pose: PuffPose): List<EyeGeometry> =
    when (pose) {
        PuffPose.Calm ->
            listOf(
                EyeGeometry(
                    listOf(
                        Offset(92f, 161f),
                        Offset(94f, 149f),
                        Offset(100f, 141f),
                        Offset(108f, 136f),
                        Offset(117f, 134f),
                        Offset(125f, 136f),
                        Offset(133f, 141f),
                        Offset(139f, 150f),
                        Offset(141f, 160f),
                        Offset(140f, 171f),
                        Offset(137f, 182f),
                        Offset(132f, 189f),
                        Offset(125f, 193f),
                        Offset(118f, 193f),
                        Offset(110f, 189f),
                        Offset(100f, 187f),
                        Offset(95f, 181f),
                        Offset(92f, 173f),
                    ),
                ),
                EyeGeometry(
                    listOf(
                        Offset(196f, 163f),
                        Offset(198f, 151f),
                        Offset(204f, 143f),
                        Offset(213f, 139f),
                        Offset(222f, 137f),
                        Offset(231f, 139f),
                        Offset(241f, 146f),
                        Offset(247f, 156f),
                        Offset(250f, 169f),
                        Offset(248f, 181f),
                        Offset(243f, 190f),
                        Offset(235f, 195f),
                        Offset(225f, 198f),
                        Offset(216f, 197f),
                        Offset(208f, 192f),
                        Offset(202f, 185f),
                        Offset(198f, 177f),
                    ),
                ),
            )
        PuffPose.Focus ->
            listOf(
                EyeGeometry(
                    listOf(
                        Offset(88f, 164f),
                        Offset(90f, 152f),
                        Offset(95f, 143f),
                        Offset(101f, 140f),
                        Offset(109f, 143f),
                        Offset(121f, 148f),
                        Offset(135f, 151f),
                        Offset(136f, 161f),
                        Offset(134f, 173f),
                        Offset(130f, 185f),
                        Offset(124f, 191f),
                        Offset(116f, 195f),
                        Offset(106f, 193f),
                        Offset(97f, 188f),
                        Offset(91f, 180f),
                        Offset(88f, 173f),
                    ),
                ),
                EyeGeometry(
                    listOf(
                        Offset(181f, 168f),
                        Offset(183f, 157f),
                        Offset(189f, 151f),
                        Offset(204f, 148f),
                        Offset(219f, 144f),
                        Offset(229f, 143f),
                        Offset(235f, 149f),
                        Offset(238f, 160f),
                        Offset(238f, 173f),
                        Offset(235f, 185f),
                        Offset(229f, 193f),
                        Offset(220f, 199f),
                        Offset(211f, 200f),
                        Offset(201f, 197f),
                        Offset(192f, 191f),
                        Offset(186f, 182f),
                        Offset(183f, 175f),
                    ),
                ),
            )
        PuffPose.Concern ->
            listOf(
                EyeGeometry(
                    listOf(
                        Offset(88f, 163f),
                        Offset(90f, 151f),
                        Offset(96f, 142f),
                        Offset(103f, 138f),
                        Offset(110f, 135f),
                        Offset(119f, 136f),
                        Offset(128f, 141f),
                        Offset(135f, 149f),
                        Offset(137f, 159f),
                        Offset(136f, 173f),
                        Offset(132f, 184f),
                        Offset(125f, 191f),
                        Offset(118f, 195f),
                        Offset(109f, 192f),
                        Offset(100f, 187f),
                        Offset(94f, 181f),
                        Offset(89f, 173f),
                    ),
                ),
                EyeGeometry(
                    listOf(
                        Offset(190f, 167f),
                        Offset(192f, 154f),
                        Offset(198f, 144f),
                        Offset(206f, 141f),
                        Offset(215f, 141f),
                        Offset(225f, 145f),
                        Offset(232f, 151f),
                        Offset(240f, 162f),
                        Offset(244f, 172f),
                        Offset(242f, 184f),
                        Offset(237f, 191f),
                        Offset(229f, 197f),
                        Offset(218f, 199f),
                        Offset(208f, 198f),
                        Offset(201f, 194f),
                        Offset(195f, 187f),
                        Offset(191f, 178f),
                    ),
                ),
            )
        PuffPose.Cheer -> emptyList()
    }
