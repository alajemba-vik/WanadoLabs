package com.wanadolabs.ui.mascot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.wanadolabs.bundledBytes
import com.wanadolabs.data.decodeImage
import com.wanadolabs.ui.theme.Motion
import kotlinx.coroutines.CancellationException
import kotlin.math.PI
import kotlin.math.sin

private enum class PuffPose(val slot: Int) { Calm(0), Focus(1), Cheer(2), Concern(3) }

private var cachedAtlas: ImageBitmap? = null

@Composable
private fun PuffSprite(pose: PuffPose, modifier: Modifier, tint: ColorFilter? = null) {
    var image by remember { mutableStateOf(cachedAtlas) }
    LaunchedEffect(Unit) {
        if (image == null) {
            try {
                image = decodeImage(bundledBytes("files/illustrations/puff-poses.png"))
                cachedAtlas = image
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Puff's speech and actions are provided separately from the sprite.
            }
        }
    }
    image?.let { atlas ->
        val painter = remember(atlas, pose) {
            val cell = IntSize(atlas.width / 2, atlas.height / 2)
            BitmapPainter(atlas, IntOffset(cell.width * (pose.slot % 2), cell.height * (pose.slot / 2)), cell)
        }
        Image(painter, contentDescription = null, modifier = modifier, colorFilter = tint)
    }
}

@Composable
fun PuffPortrait(modifier: Modifier, tint: ColorFilter? = null) {
    PuffSprite(PuffPose.Calm, modifier, tint)
}

private fun poseFor(key: String): PuffPose = when (key) {
    "cheer" -> PuffPose.Cheer
    "thinking", "focus", "point" -> PuffPose.Focus
    "alarm", "burned" -> PuffPose.Concern
    else -> PuffPose.Calm
}

@Composable
fun Mascot(pose: String, size: Dp, modifier: Modifier = Modifier, celebrate: Boolean = false) {
    if (Motion.reduced) {
        PuffSprite(poseFor(pose), modifier.size(size))
        return
    }
    val timeline = remember { Animatable(0f) }
    if (celebrate) {
        LaunchedEffect(Unit) {
            timeline.snapTo(0f)
            timeline.animateTo(1f, tween(980, easing = LinearEasing))
        }
        Box(modifier.size(size).graphicsLayer {
            val t = timeline.value
            val lift = sin((t * PI).toFloat()).coerceAtLeast(0f)
            val turn = ((t - .18f) / .64f).coerceIn(0f, 1f)
            val squash = (1f - kotlin.math.abs(t - .13f) * 9f).coerceAtLeast(0f)
            translationY = -(24.dp.toPx() * lift) + 3.dp.toPx() * squash
            rotationY = 360f * turn * turn * (3f - 2f * turn)
            rotationZ = 12f * sin((t * 2 * PI).toFloat())
            scaleX = 1f + .13f * squash
            scaleY = 1f - .16f * squash
            cameraDistance = 15.dp.toPx()
            transformOrigin = TransformOrigin(.5f, .83f)
        }) {
            PuffSprite(PuffPose.Cheer, Modifier.fillMaxSize())
        }
    } else {
        val idle = rememberInfiniteTransition(label = "Puff breathing")
        val breath = idle.animateFloat(0f, 1f, infiniteRepeatable(tween(1800), RepeatMode.Reverse), label = "Breath")
        Box(modifier.size(size).graphicsLayer {
            translationY = -1.8.dp.toPx() * breath.value
            scaleY = 1f + .025f * breath.value
            transformOrigin = TransformOrigin(.5f, .82f)
        }) {
            PuffSprite(poseFor(pose), Modifier.fillMaxSize())
        }
    }
}

/** A short lean and settle gives the hint tap a visible response at the point of interaction. */
@Composable
fun TappableMascot(pose: String, size: Dp, onClick: () -> Unit, modifier: Modifier = Modifier, label: String = "Get a hint", milestone: Int = 0) {
    val motion = remember { Animatable(1f) }
    var taps by remember { mutableIntStateOf(0) }
    var previousMilestone by remember { mutableIntStateOf(milestone) }
    var previousTaps by remember { mutableIntStateOf(taps) }
    var celebratingStep by remember { mutableStateOf(false) }
    val reduced = Motion.reduced
    LaunchedEffect(taps, milestone, reduced) {
        val advanced = milestone > previousMilestone
        val tapped = taps > previousTaps
        previousMilestone = milestone
        previousTaps = taps
        if ((advanced || tapped) && !reduced) {
            celebratingStep = advanced
            motion.snapTo(0f)
            motion.animateTo(1f, tween(580, easing = LinearEasing))
        } else {
            motion.snapTo(1f)
        }
    }
    Box(
        modifier.size(size).clickable(role = Role.Button, onClickLabel = label) {
            taps++
            onClick()
        }.semantics { contentDescription = "Puff-Puff, $label" }
    ) {
        val reaction = motion.value
        val expression = if (!reduced && reaction in 0.12f..0.68f) {
            if (celebratingStep) "cheer" else "thinking"
        } else pose
        Mascot(expression, size, Modifier.graphicsLayer {
            if (!reduced) {
                val t = motion.value
                val bounce = sin((t * PI).toFloat())
                rotationZ = -13f * sin((t * 2 * PI).toFloat()) * (1f - t)
                translationY = -9.dp.toPx() * bounce
                scaleX = 1f + .08f * bounce
                scaleY = 1f - .07f * bounce
            }
        })
    }
}
