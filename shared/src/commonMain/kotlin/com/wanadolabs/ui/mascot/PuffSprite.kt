package com.wanadolabs.ui.mascot

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.wanadolabs.ui.components.rememberIllustration
import com.wanadolabs.ui.theme.Motion
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

/** Puff-Puff's four faces, in reading order in the sprite sheet ([SHEET_SIDE] by [SHEET_SIDE]). */
internal enum class PuffPose {
    Calm,
    Focus,
    Cheer,
    Concern,
}

/**
 * What Puff-Puff is doing, as screens ask for it. Several moods share a [face]: the sprite sheet
 * has four.
 */
enum class MascotPose(internal val face: PuffPose) {
    Calm(PuffPose.Calm),
    Cheer(PuffPose.Cheer),
    Thinking(PuffPose.Focus),
    Focus(PuffPose.Focus),
    Point(PuffPose.Focus),
    Alarm(PuffPose.Concern),
    Burned(PuffPose.Concern),
}

/** Puff-Puff's calm face on its own, for an avatar or an icon tile. It stays still: no blinking. */
@Composable
fun PuffPortrait(modifier: Modifier, tint: ColorFilter? = null) {
    PuffSprite(PuffPose.Calm, modifier, tint, animated = false)
}

/**
 * One face from the sprite sheet. A change of face cross-fades with a small squash-and-settle, so
 * Puff-Puff reacts instead of snapping from one expression to the next. While [animated] and motion
 * is not reduced, the eyes come alive through the eye rig ([RiggedPuff]): they blink, and follow
 * what [LocalPuffGazeTarget] points at. The cheering face keeps its closed, smiling eyes.
 */
@Composable
internal fun PuffSprite(
    pose: PuffPose,
    modifier: Modifier,
    tint: ColorFilter? = null,
    animated: Boolean = true,
) {
    val sheet = rememberIllustration(PUFF_POSES_FILE) ?: return
    val still = !animated || Motion.reduced
    val rig = if (still) null else rememberEyeRig(sheet)
    val blink = rememberPuffBlink(rig != null)
    val squash = remember { Animatable(1f) }
    var lastPose by remember { mutableStateOf(pose) }
    LaunchedEffect(pose, still) {
        if (pose != lastPose && !still) {
            squash.snapTo(FACE_SQUASH)
            squash.animateTo(1f, FACE_SETTLE)
        } else {
            squash.snapTo(1f)
        }
        lastPose = pose
    }
    Crossfade(
        pose,
        modifier.graphicsLayer {
            scaleX = 2f - squash.value
            scaleY = squash.value
            transformOrigin = PUFF_FEET
        },
        animationSpec = Motion.tween(if (still) Duration.ZERO else FACE_FADE),
        label = "Puff face",
    ) { shown ->
        if (rig != null && shown.hasRiggedEyes) {
            RiggedPuff(shown, sheet, rig, Modifier.fillMaxSize(), tint, blink)
        } else {
            val painter =
                remember(sheet, shown) {
                    val cell = IntSize(sheet.width / SHEET_SIDE, sheet.height / SHEET_SIDE)
                    BitmapPainter(sheet, cell.cellAt(shown), cell)
                }
            Image(
                painter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                colorFilter = tint,
            )
        }
    }
}

/** Where [pose]'s face starts in a sheet whose faces are this size. */
internal fun IntSize.cellAt(pose: PuffPose): IntOffset =
    IntOffset(width * (pose.ordinal % SHEET_SIDE), height * (pose.ordinal / SHEET_SIDE))

/** The sprite sheet of Puff-Puff's faces, inside files/illustrations. */
internal const val PUFF_POSES_FILE = "puff-poses.png"

/** Faces across and down the sprite sheet. */
internal const val SHEET_SIDE = 2

/** Where Puff-Puff stands: the point it squashes and leans from, low in the middle of a face. */
internal val PUFF_FEET = TransformOrigin(.5f, .85f)

private val FACE_FADE = 180.milliseconds

/** A change of face squashes Puff-Puff to this height, then it springs back. Kept small: a nod. */
private const val FACE_SQUASH = .96f
private val FACE_SETTLE = spring<Float>(dampingRatio = .72f, stiffness = 420f)
