package com.wanadolabs.ui.mascot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateOffsetAsState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.wanadolabs.ui.components.rememberIllustration
import com.wanadolabs.ui.theme.tweenOver
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

/*
 * Puff-Puff's eye rig: layers drawn over a face of the sprite sheet so its eyes can blink and look
 * about. The rig's atlas ([EYE_RIG_FILE]) has a row for each face with eyes (calm, focus, concern)
 * and five columns: the skin the lids are cut from, then each eye's white and its iris, left eye
 * first. Every cell is the size of a face in the sprite sheet, and lines up with it.
 */

/**
 * Where Puff-Puff looks, in root coordinates, or null to look ahead. A function, so a target that
 * moves every frame (a part being dragged) recomposes only Puff-Puff, not the screen providing it.
 */
internal val LocalPuffGazeTarget = compositionLocalOf<() -> Offset?> { { null } }

/**
 * The eye rig for [sheet], or null while it loads, or if it does not fit the sheet (a different
 * sheet would put the eyes in the wrong place): Puff-Puff then keeps the sheet's still eyes.
 */
@Composable
internal fun rememberEyeRig(sheet: ImageBitmap): ImageBitmap? {
    if (sheet.width != CELL * SHEET_SIDE || sheet.height != CELL * SHEET_SIDE) return null
    return rememberIllustration(EYE_RIG_FILE)?.takeIf {
        it.width == CELL * RIG_COLUMNS && it.height == CELL * RIG_ROWS
    }
}

/** Whether [this] face has open eyes the rig can move. */
internal val PuffPose.hasRiggedEyes: Boolean
    get() = rigRow != null

private val PuffPose.rigRow: Int?
    get() =
        when (this) {
            PuffPose.Calm -> 0
            PuffPose.Focus -> 1
            PuffPose.Concern -> 2
            PuffPose.Cheer -> null
        }

/**
 * How far the irises move to look from [centre] towards [target], in sheet pixels, both in root
 * coordinates. A target close by moves them less, so the eyes don't dart about near the face.
 */
internal fun puffGaze(target: Offset?, centre: Offset?): Offset {
    if (target == null || centre == null) return Offset.Zero
    val delta = target - centre
    if (!delta.x.isFinite() || !delta.y.isFinite()) return Offset.Zero
    val distance = delta.getDistance()
    if (distance < GAZE_DEAD_ZONE) return Offset.Zero
    val reach = distance.coerceAtLeast(GAZE_FULL_DISTANCE)
    return Offset(delta.x / reach * GAZE_REACH_X, delta.y / reach * GAZE_REACH_Y)
}

/**
 * How closed Puff-Puff's eyes are, from 0 (open) to 1 (shut). While [enabled] it blinks now and
 * then, after pauses of uneven length so it doesn't look mechanical.
 */
@Composable
internal fun rememberPuffBlink(enabled: Boolean): State<Float> {
    val blink = remember { Animatable(0f) }
    LaunchedEffect(enabled) {
        blink.snapTo(0f)
        if (!enabled) return@LaunchedEffect
        while (true) {
            for (pause in BLINK_PAUSES) {
                delay(pause)
                blink.animateTo(1f, tweenOver(BLINK_CLOSES))
                delay(BLINK_HOLD)
                blink.animateTo(0f, tweenOver(BLINK_OPENS))
            }
        }
    }
    return blink.asState()
}

/**
 * [pose]'s face from [sheet] with its eyes drawn from [rig]: looking towards [LocalPuffGazeTarget]
 * and closed [blink] of the way.
 */
@Composable
internal fun RiggedPuff(
    pose: PuffPose,
    sheet: ImageBitmap,
    rig: ImageBitmap,
    modifier: Modifier,
    tint: ColorFilter?,
    blink: State<Float>,
) {
    val target = LocalPuffGazeTarget.current
    var centre by remember { mutableStateOf<Offset?>(null) }
    val gaze by animateOffsetAsState(puffGaze(target(), centre), tweenOver(GAZE_MOVE))
    val eyes = remember(pose) { eyesOf(pose) }
    val lids = remember { LidPaths() }
    val row = requireNotNull(pose.rigRow) { "$pose has no eyes the rig can move" }
    Canvas(
        modifier.onGloballyPositioned {
            centre = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
        }
    ) {
        val fit = minOf(size.width / CELL, size.height / CELL)
        if (fit <= 0f || !fit.isFinite()) return@Canvas
        translate((size.width - CELL * fit) / 2f, (size.height - CELL * fit) / 2f) {
            scale(fit, fit, pivot = Offset.Zero) {
                drawCell(sheet, CELL_SIZE.cellAt(pose), tint)
                // The moved iris fades in with the distance it moves, so a tiny gaze never shows
                // the rig's seams.
                val shown = (maxOf(abs(gaze.x), abs(gaze.y)) / GAZE_SHOWN_FROM).coerceIn(0f, 1f)
                for (index in eyes.indices) {
                    val eye = eyes[index]
                    if (shown > MIN_VISIBLE) {
                        drawRigCell(rig, whiteColumn(index), row, tint, shown)
                        clipPath(eye.outline) {
                            translate(gaze.x, gaze.y) {
                                drawRigCell(rig, irisColumn(index), row, tint, shown)
                            }
                        }
                    }
                    if (blink.value > MIN_VISIBLE) drawLids(rig, row, eye, blink.value, tint, lids)
                }
            }
        }
    }
}

private fun whiteColumn(eye: Int) = 1 + eye * 2

private fun irisColumn(eye: Int) = 2 + eye * 2

private fun DrawScope.drawRigCell(
    rig: ImageBitmap,
    column: Int,
    row: Int,
    tint: ColorFilter?,
    alpha: Float = 1f,
) {
    drawCell(rig, IntOffset(column * CELL, row * CELL), tint, alpha)
}

/** Draws the face-sized cell of [image] at [cell] over the face. */
private fun DrawScope.drawCell(
    image: ImageBitmap,
    cell: IntOffset,
    tint: ColorFilter?,
    alpha: Float = 1f,
) {
    drawImage(
        image = image,
        srcOffset = cell,
        srcSize = CELL_SIZE,
        dstSize = CELL_SIZE,
        alpha = alpha,
        colorFilter = tint,
        filterQuality = FilterQuality.Medium,
    )
}

/**
 * The paths a blink is drawn with, reshaped in place on every frame of it rather than made anew.
 */
private class LidPaths {
    val upper = Path()
    val lower = Path()
    val crease = Path()
}

/**
 * The lids over [eye], [closed] of the way shut: the upper and lower lid, cut from the rig's skin,
 * close towards the seam, bowing as they move, and a crease shows as they meet.
 */
private fun DrawScope.drawLids(
    rig: ImageBitmap,
    row: Int,
    eye: Eye,
    closed: Float,
    tint: ColorFilter?,
    paths: LidPaths,
) {
    if (closed >= SHUT) {
        clipRect(eye.left, eye.top, eye.right, eye.bottom) {
            drawRigCell(rig, SKIN_COLUMN, row, tint)
        }
    } else {
        val upper = eye.top + (eye.seam - eye.top) * closed
        val lower = eye.bottom - (eye.bottom - eye.seam) * closed
        val bow = LID_BOW * closed * (1f - closed)
        clipPath(paths.upper.shapeLid(eye, edge = eye.top, reach = upper, bow = bow)) {
            drawRigCell(rig, SKIN_COLUMN, row, tint)
        }
        clipPath(paths.lower.shapeLid(eye, edge = eye.bottom, reach = lower, bow = -bow)) {
            drawRigCell(rig, SKIN_COLUMN, row, tint)
        }
    }
    val crease = ((closed - CREASE_FROM) / (1f - CREASE_FROM)).coerceIn(0f, 1f)
    if (crease > 0f) {
        val line =
            paths.crease.apply {
                rewind()
                moveTo(eye.middle - CREASE_HALF_WIDTH, eye.seam - CREASE_LIFT)
                quadraticTo(
                    eye.middle,
                    eye.seam + CREASE_SAG,
                    eye.middle + CREASE_HALF_WIDTH,
                    eye.seam - CREASE_LIFT,
                )
            }
        drawPath(line, CLOSED_LID, alpha = crease, style = CREASE_STROKE, colorFilter = tint)
    }
}

/**
 * This path reshaped into a lid over [eye], from the box's [edge] (its top or bottom) to [reach],
 * its free edge bowed by [bow].
 */
private fun Path.shapeLid(
    eye: Eye,
    edge: Float,
    reach: Float,
    bow: Float,
): Path = apply {
    rewind()
    moveTo(eye.left, edge)
    lineTo(eye.right, edge)
    lineTo(eye.right, reach)
    quadraticTo(eye.middle, reach + bow, eye.left, reach)
    close()
}

/** The rig's atlas, inside files/illustrations. */
private const val EYE_RIG_FILE = "puff-eye-rig.png"

/** The side of one face in the sprite sheet, and of one cell of the rig, in pixels. */
private const val CELL = 384
private val CELL_SIZE = IntSize(CELL, CELL)
private const val RIG_COLUMNS = 5
private const val RIG_ROWS = 3

/** The rig's column of skin, which the lids are cut from. */
private const val SKIN_COLUMN = 0

/** Below this a layer would not be seen, so it isn't drawn. */
private const val MIN_VISIBLE = .01f

/** How far the irises can move across and up or down, in sheet pixels: inside the eye's outline. */
private const val GAZE_REACH_X = 3.8f
private const val GAZE_REACH_Y = 2.8f

/** From this far away (in pixels) a target turns the eyes all the way; nearer, less. */
private const val GAZE_FULL_DISTANCE = 64f

/** A target nearer than this is where Puff-Puff already is: it looks ahead. */
private const val GAZE_DEAD_ZONE = 1f

/** The iris layer is fully shown once it has moved this far (in sheet pixels). */
private const val GAZE_SHOWN_FROM = .8f

private val GAZE_MOVE = 145.milliseconds

/** The pauses between blinks, in turn. */
private val BLINK_PAUSES = listOf(3100, 4700, 3600, 5200).map { it.milliseconds }
private val BLINK_CLOSES = 90.milliseconds
private val BLINK_HOLD = 35.milliseconds
private val BLINK_OPENS = 125.milliseconds

/** From this far shut the lids cover the whole eye, so no white shows at the seam. */
private const val SHUT = .98f

/** How much the lids' edges bow halfway through a blink, in sheet pixels. */
private const val LID_BOW = 12f

/** The crease between the lids shows from this far shut, and is strongest when they meet. */
private const val CREASE_FROM = .72f
private const val CREASE_HALF_WIDTH = 19f
private const val CREASE_LIFT = 2f
private const val CREASE_SAG = 7f
private val CREASE_STROKE = Stroke(width = 3.4f, cap = StrokeCap.Round)

// The illustration's own colour: the line of a closed eye.
private val CLOSED_LID = Color(0xFF2C2939)
