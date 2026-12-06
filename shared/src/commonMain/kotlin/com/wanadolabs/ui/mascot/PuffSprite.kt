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

/** Puff-Puff's calm face on its own, for an avatar or an icon tile. */
@Composable
fun PuffPortrait(modifier: Modifier, tint: ColorFilter? = null) {
    PuffSprite(PuffPose.Calm, modifier, tint, animated = false)
}

/**
 * One face from the sprite sheet. A change of face cross-fades with a small squash-and-settle, so
 * Puff-Puff reacts instead of snapping from one expression to the next.
 */
@Composable
internal fun PuffSprite(
    pose: PuffPose,
    modifier: Modifier,
    tint: ColorFilter? = null,
    animated: Boolean = true,
) {
    val atlas = rememberIllustration(SPRITE_SHEET) ?: return
    val still = !animated || Motion.reduced
    val rig =
        if (still || atlas.width != 768 || atlas.height != 768) null
        else rememberIllustration(PUFF_RIG_FILE)?.takeIf { it.validPuffRig() }
    val blink = rememberPuffBlink(rig != null && !still)
    val squash = remember { Animatable(1f) }
    var lastPose by remember { mutableStateOf(pose) }
    LaunchedEffect(pose, still) {
        if (pose != lastPose && !still) {
            squash.snapTo(.96f)
            squash.animateTo(1f, spring(dampingRatio = .72f, stiffness = 420f))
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
            transformOrigin = TransformOrigin(.5f, .85f)
        },
        animationSpec = Motion.tween(if (still) 0.milliseconds else FACE_FADE),
        label = "Puff face",
    ) { shown ->
        if (rig != null && !still && shown != PuffPose.Cheer) {
            RiggedPuff(shown, atlas, rig, Modifier.fillMaxSize(), tint, blink)
        } else {
            val painter =
                remember(atlas, shown) {
                    val cell = IntSize(atlas.width / SHEET_SIDE, atlas.height / SHEET_SIDE)
                    val slot = shown.ordinal
                    BitmapPainter(
                        atlas,
                        IntOffset(
                            cell.width * (slot % SHEET_SIDE),
                            cell.height * (slot / SHEET_SIDE),
                        ),
                        cell,
                    )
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

private const val SPRITE_SHEET = "puff-poses.png"

/** Faces across and down the sprite sheet. */
private const val SHEET_SIDE = 2
private val FACE_FADE = 180.milliseconds
