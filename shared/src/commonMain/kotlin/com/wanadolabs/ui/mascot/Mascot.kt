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
        // A change of face cross-fades with a small squash-and-settle, so Puff-Puff reacts instead of
        // snapping from one expression to the next.
        val pop = remember { Animatable(1f) }
        var lastPose by remember { mutableStateOf(pose) }
        LaunchedEffect(pose) {
            if (pose != lastPose && !Motion.reduced) {
                lastPose = pose
                pop.snapTo(.9f)
                pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = .45f, stiffness = 420f))
            }
        }
        androidx.compose.animation.Crossfade(
            pose, modifier.graphicsLayer { scaleX = 2f - pop.value; scaleY = pop.value; transformOrigin = TransformOrigin(.5f, .85f) },
            animationSpec = tween(if (Motion.reduced) 0 else 180), label = "Puff face"
        ) { shown ->
            val painter = remember(atlas, shown) {
                val cell = IntSize(atlas.width / 2, atlas.height / 2)
                BitmapPainter(atlas, IntOffset(cell.width * (shown.slot % 2), cell.height * (shown.slot / 2)), cell)
            }
            Image(painter, contentDescription = null, modifier = Modifier.fillMaxSize(), colorFilter = tint)
        }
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

/**
 * Puff-Puff thrilled to see you, for welcome moments: two happy hops with a squash on each landing, a
 * wiggle, and sparkles popping around him, on a loop. Tapping him makes him spin. With reduced motion he
 * simply holds his cheer pose.
 */
@Composable
fun ExcitedMascot(size: Dp, modifier: Modifier = Modifier, mood: Int = 0, onTap: () -> Unit = {}) {
    val spin = remember { Animatable(0f) }
    var taps by remember { mutableIntStateOf(0) }
    LaunchedEffect(taps) { if (taps > 0 && !Motion.reduced) { spin.snapTo(0f); spin.animateTo(1f, tween(700)) } }
    val tapModifier = modifier.size(size * 1.5f).clickable(role = Role.Button, onClickLabel = "Say hello") { taps++; onTap() }
        .semantics { contentDescription = "Puff-Puff, waving hello" }
    if (Motion.reduced) {
        Box(tapModifier, contentAlignment = androidx.compose.ui.Alignment.Center) { PuffSprite(PuffPose.Cheer, Modifier.size(size)) }
        return
    }
    val loop = rememberInfiniteTransition(label = "Puff excited")
    // One 1.6 s cycle: hop, land, hop, land, wiggle, rest.
    val t by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "Excited cycle")
    Box(tapModifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        // Sparkles: four little stars that pop and fade at different moments in the cycle.
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val c = center
            val r = this.size.minDimension
            listOf(0f to -.38f, .25f to .36f, .5f to -.1f, .75f to .62f).forEachIndexed { i, (start, angleTurns) ->
                val life = ((t - start + 1f) % 1f) / .35f
                if (life in 0f..1f) {
                    val a = (angleTurns * 2 * PI).toFloat() + i
                    val dist = r * (.36f + .1f * life)
                    val at = c + androidx.compose.ui.geometry.Offset(kotlin.math.cos(a) * dist, kotlin.math.sin(a) * dist * .8f)
                    val k = sin((life * PI).toFloat())
                    val arm = r * .05f * k
                    val color = if (i % 2 == 0) com.wanadolabs.ui.theme.Ink.glow else com.wanadolabs.ui.theme.Ink.brand
                    drawLine(color, at - androidx.compose.ui.geometry.Offset(arm, 0f), at + androidx.compose.ui.geometry.Offset(arm, 0f), r * .022f, androidx.compose.ui.graphics.StrokeCap.Round)
                    drawLine(color, at - androidx.compose.ui.geometry.Offset(0f, arm), at + androidx.compose.ui.geometry.Offset(0f, arm), r * .022f, androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        }
        // His face changes through the cycle: beaming in the air, a happy rest between, and on the second
        // page a curious look towards his speech bubble, so he never holds one expression.
        val face = when (mood) {
            0 -> if (t < .5f || t in .5f..0.8f) PuffPose.Cheer else PuffPose.Calm
            else -> when { t < .35f -> PuffPose.Calm; t < .7f -> PuffPose.Focus; else -> PuffPose.Cheer }
        }
        if (mood != 0) {
            // A calmer guide: sways, leans towards the bubble and nods, rather than bouncing.
            Box(Modifier.size(size).graphicsLayer {
                val sway = sin((t * 2 * PI).toFloat())
                val nod = (sin((t * 4 * PI).toFloat()).coerceAtLeast(0f))
                translationY = -4.dp.toPx() * nod
                rotationZ = 5f + 4f * sway
                scaleY = 1f + .04f * nod
                scaleX = 1f - .02f * nod
                rotationY = 360f * spin.value
                cameraDistance = 14.dp.toPx()
                transformOrigin = TransformOrigin(.5f, .85f)
            }) { PuffSprite(face, Modifier.fillMaxSize()) }
            return@Box
        }
        Box(Modifier.size(size).graphicsLayer {
            fun hop(from: Float, to: Float): Float = ((t - from) / (to - from)).let { if (it in 0f..1f) sin((it * PI).toFloat()) else 0f }
            fun land(at: Float): Float = (1f - kotlin.math.abs(t - at) / .05f).coerceAtLeast(0f)
            val lift = hop(0f, .22f) * 22f + hop(.26f, .46f) * 14f
            val squash = land(.22f) + land(.46f) * .7f
            val wiggle = if (t in 0.5f..0.8f) sin(((t - .5f) / .3f * 4 * PI).toFloat()) * (1f - (t - .5f) / .3f) else 0f
            translationY = -lift.dp.toPx() + 2.dp.toPx() * squash
            scaleX = 1f + .14f * squash - .04f * (lift / 22f)
            scaleY = 1f - .16f * squash + .06f * (lift / 22f)
            rotationZ = 10f * wiggle
            rotationY = 360f * spin.value
            cameraDistance = 14.dp.toPx()
            transformOrigin = TransformOrigin(.5f, .85f)
        }) {
            PuffSprite(face, Modifier.fillMaxSize())
        }
    }
}
