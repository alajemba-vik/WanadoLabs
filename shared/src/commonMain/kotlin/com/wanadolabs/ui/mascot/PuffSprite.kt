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

/** The pose keys [Mascot] understands, as screens and lab content name them. */
object MascotPose {
    const val CALM = "calm"
    const val CHEER = "cheer"
    const val THINKING = "thinking"
    const val FOCUS = "focus"
    const val POINT = "point"
    const val ALARM = "alarm"
    const val BURNED = "burned"
}

/** Puff-Puff's four faces, in reading order in the 2 × 2 sprite sheet. */
internal enum class PuffPose {
    Calm,
    Focus,
    Cheer,
    Concern,
}

/** The face drawn for a [MascotPose] key. Unknown keys from lab content get the calm face. */
internal fun poseFor(key: String): PuffPose =
    when (key) {
        MascotPose.CHEER -> PuffPose.Cheer
        MascotPose.THINKING,
        MascotPose.FOCUS,
        MascotPose.POINT -> PuffPose.Focus
        MascotPose.ALARM,
        MascotPose.BURNED -> PuffPose.Concern
        else -> PuffPose.Calm
    }

/** Puff-Puff's calm face on its own, for an avatar or an icon tile. */
@Composable
fun PuffPortrait(modifier: Modifier, tint: ColorFilter? = null) {
    PuffSprite(PuffPose.Calm, modifier, tint)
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
) {
    val atlas = rememberIllustration(SPRITE_SHEET) ?: return
    val squash = remember { Animatable(1f) }
    var lastPose by remember { mutableStateOf(pose) }
    LaunchedEffect(pose) {
        if (pose != lastPose && !Motion.reduced) {
            lastPose = pose
            squash.snapTo(.9f)
            squash.animateTo(1f, spring(dampingRatio = .45f, stiffness = 420f))
        }
    }
    Crossfade(
        pose,
        modifier.graphicsLayer {
            scaleX = 2f - squash.value
            scaleY = squash.value
            transformOrigin = TransformOrigin(.5f, .85f)
        },
        animationSpec = Motion.tween(FACE_FADE_MILLIS),
        label = "Puff face",
    ) { shown ->
        val painter =
            remember(atlas, shown) {
                val cell = IntSize(atlas.width / 2, atlas.height / 2)
                val slot = shown.ordinal
                BitmapPainter(
                    atlas,
                    IntOffset(cell.width * (slot % 2), cell.height * (slot / 2)),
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

private const val SPRITE_SHEET = "puff-poses.png"
private const val FACE_FADE_MILLIS = 180
