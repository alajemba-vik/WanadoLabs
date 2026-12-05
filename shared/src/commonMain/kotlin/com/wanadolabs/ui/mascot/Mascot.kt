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
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.mascot_get_hint
import wanadolabs.shared.generated.resources.mascot_named
import wanadolabs.shared.generated.resources.mascot_say_hello
import wanadolabs.shared.generated.resources.mascot_waving

private enum class PuffPose(val slot: Int) {
    Calm(0),
    Focus(1),
    Cheer(2),
    Concern(3),
}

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
            } catch (ignored: Exception) {
                // Puff's speech and actions are provided separately from the sprite.
            }
        }
    }
    image?.let { atlas ->
        // A change of face cross-fades with a small squash-and-settle, so Puff-Puff reacts instead
        // of
        // snapping from one expression to the next.
        val pop = remember { Animatable(1f) }
        var lastPose by remember { mutableStateOf(pose) }
        LaunchedEffect(pose) {
            if (pose != lastPose && !Motion.reduced) {
                lastPose = pose
                pop.snapTo(.9f)
                pop.animateTo(
                    1f,
                    androidx.compose.animation.core.spring(dampingRatio = .45f, stiffness = 420f),
                )
            }
        }
        androidx.compose.animation.Crossfade(
            pose,
            modifier.graphicsLayer {
                scaleX = 2f - pop.value
                scaleY = pop.value
                transformOrigin = TransformOrigin(.5f, .85f)
            },
            animationSpec = Motion.tween(180),
            label = "Puff face",
        ) { shown ->
            val painter =
                remember(atlas, shown) {
                    val cell = IntSize(atlas.width / 2, atlas.height / 2)
                    BitmapPainter(
                        atlas,
                        IntOffset(cell.width * (shown.slot % 2), cell.height * (shown.slot / 2)),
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

@Composable
fun PuffPortrait(modifier: Modifier, tint: ColorFilter? = null) {
    PuffSprite(PuffPose.Calm, modifier, tint)
}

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

private fun poseFor(key: String): PuffPose =
    when (key) {
        MascotPose.CHEER -> PuffPose.Cheer
        MascotPose.THINKING,
        MascotPose.FOCUS,
        MascotPose.POINT -> PuffPose.Focus
        MascotPose.ALARM,
        MascotPose.BURNED -> PuffPose.Concern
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
        Box(
            modifier.size(size).graphicsLayer {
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
            }
        ) {
            PuffSprite(PuffPose.Cheer, Modifier.fillMaxSize())
        }
    } else {
        val idle = rememberInfiniteTransition(label = "Puff breathing")
        val breath =
            idle.animateFloat(
                0f,
                1f,
                infiniteRepeatable(tween(1800), RepeatMode.Reverse),
                label = "Breath",
            )
        Box(
            modifier.size(size).graphicsLayer {
                translationY = -1.8.dp.toPx() * breath.value
                scaleY = 1f + .025f * breath.value
                transformOrigin = TransformOrigin(.5f, .82f)
            }
        ) {
            PuffSprite(poseFor(pose), Modifier.fillMaxSize())
        }
    }
}

/** A short lean and settle gives the hint tap a visible response at the point of interaction. */
@Composable
fun TappableMascot(
    pose: String,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = stringResource(Res.string.mascot_get_hint),
    milestone: Int = 0,
) {
    val motion = remember { Animatable(1f) }
    var taps by remember { mutableIntStateOf(0) }
    var previousMilestone by remember { mutableIntStateOf(milestone) }
    var previousTaps by remember { mutableIntStateOf(taps) }
    var celebratingStep by remember { mutableStateOf(false) }
    val reduced = Motion.reduced
    val description = stringResource(Res.string.mascot_named, label)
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
        modifier
            .size(size)
            .clickable(role = Role.Button, onClickLabel = label) {
                taps++
                onClick()
            }
            .semantics { contentDescription = description }
    ) {
        val reaction = motion.value
        val expression =
            if (!reduced && reaction in 0.12f..0.68f) {
                if (celebratingStep) MascotPose.CHEER else MascotPose.THINKING
            } else pose
        Mascot(
            expression,
            size,
            Modifier.graphicsLayer {
                if (!reduced) {
                    val t = motion.value
                    val bounce = sin((t * PI).toFloat())
                    rotationZ = -13f * sin((t * 2 * PI).toFloat()) * (1f - t)
                    translationY = -9.dp.toPx() * bounce
                    scaleX = 1f + .08f * bounce
                    scaleY = 1f - .07f * bounce
                }
            },
        )
    }
}

/**
 * Puff-Puff's welcome is a small performance rather than a repeating sticker. He notices the
 * learner, gathers himself, does one warm hello-hop, then settles into a quiet breathing pose. The
 * second welcome page is calmer and leans toward the explanation. Tapping him gets a quick wave,
 * never a distracting spin.
 */
@Composable
fun ExcitedMascot(size: Dp, modifier: Modifier = Modifier, mood: Int = 0, onTap: () -> Unit = {}) {
    val greeting = remember { Animatable(1f) }
    var taps by remember { mutableIntStateOf(0) }
    LaunchedEffect(taps) {
        if (taps > 0 && !Motion.reduced) {
            greeting.snapTo(0f)
            greeting.animateTo(
                1f,
                androidx.compose.animation.core.spring(dampingRatio = .54f, stiffness = 360f),
            )
        }
    }
    val helloLabel = stringResource(Res.string.mascot_say_hello)
    val waving = stringResource(Res.string.mascot_waving)
    val tapModifier =
        modifier
            .size(size * 1.5f)
            .clickable(role = Role.Button, onClickLabel = helloLabel) {
                taps++
                onTap()
            }
            .semantics { contentDescription = waving }
    if (Motion.reduced) {
        Box(tapModifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
            PuffSprite(PuffPose.Cheer, Modifier.size(size))
        }
        return
    }
    val loop = rememberInfiniteTransition(label = "Puff welcome")
    // A longer cycle leaves real stillness between gestures. The first moment reads as a greeting;
    // the
    // remaining time feels like a companion patiently waiting beside the learner.
    val t by
        loop.animateFloat(
            0f,
            1f,
            infiniteRepeatable(tween(4200, easing = LinearEasing)),
            label = "Welcome cycle",
        )
    Box(tapModifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
        // One short burst belongs to the hello. Repeating confetti makes an instructional surface
        // restless.
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val c = center
            val r = this.size.minDimension
            listOf(.14f to -.38f, .18f to .36f, .23f to -.1f).forEachIndexed {
                i,
                (start, angleTurns) ->
                val life = ((t - start + 1f) % 1f) / .18f
                if (life in 0f..1f) {
                    val a = (angleTurns * 2 * PI).toFloat() + i
                    val dist = r * (.36f + .1f * life)
                    val at =
                        c +
                            androidx.compose.ui.geometry.Offset(
                                kotlin.math.cos(a) * dist,
                                kotlin.math.sin(a) * dist * .8f,
                            )
                    val k = sin((life * PI).toFloat())
                    val arm = r * .05f * k
                    val color =
                        if (i % 2 == 0) com.wanadolabs.ui.theme.Ink.glow
                        else com.wanadolabs.ui.theme.Ink.brand
                    drawLine(
                        color,
                        at - androidx.compose.ui.geometry.Offset(arm, 0f),
                        at + androidx.compose.ui.geometry.Offset(arm, 0f),
                        r * .022f,
                        androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                    drawLine(
                        color,
                        at - androidx.compose.ui.geometry.Offset(0f, arm),
                        at + androidx.compose.ui.geometry.Offset(0f, arm),
                        r * .022f,
                        androidx.compose.ui.graphics.StrokeCap.Round,
                    )
                }
            }
        }
        // The cheerful face arrives with the hello, then Puff-Puff returns to a neutral, attentive
        // look.
        // The second page remains thoughtful rather than treating instruction as a celebration.
        val face =
            when (mood) {
                0 -> if (t in 0.10f..0.36f) PuffPose.Cheer else PuffPose.Calm
                else -> if (t in 0.28f..0.42f) PuffPose.Cheer else PuffPose.Calm
            }
        if (mood != 0) {
            // A calmer guide: an occasional lean and nod towards the bubble, then stillness for
            // reading.
            Box(
                Modifier.size(size).graphicsLayer {
                    val sway = sin((t * 2 * PI).toFloat())
                    val attentive = (1f - kotlin.math.abs(t - .34f) / .16f).coerceIn(0f, 1f)
                    val tap = sin((greeting.value * PI).toFloat())
                    translationY = -4.dp.toPx() * attentive - 7.dp.toPx() * tap
                    rotationZ =
                        4f + 2.5f * sway * attentive -
                            7f * sin((greeting.value * 2 * PI).toFloat()) * (1f - greeting.value)
                    scaleY = 1f + .035f * attentive - .06f * tap
                    scaleX = 1f - .02f * attentive + .07f * tap
                    transformOrigin = TransformOrigin(.5f, .85f)
                }
            ) {
                PuffSprite(face, Modifier.fillMaxSize())
            }
            return@Box
        }
        Box(
            Modifier.size(size).graphicsLayer {
                fun hop(from: Float, to: Float): Float =
                    ((t - from) / (to - from)).let {
                        if (it in 0f..1f) sin((it * PI).toFloat()) else 0f
                    }
                fun landing(at: Float): Float =
                    (1f - kotlin.math.abs(t - at) / .045f).coerceAtLeast(0f)
                val helloHop = hop(.08f, .31f)
                val settle = landing(.31f)
                val breathe = ((sin((t * 2 * PI).toFloat()) + 1f) / 2f) * if (t > .42f) 1f else 0f
                val tap = sin((greeting.value * PI).toFloat())
                translationY =
                    -20.dp.toPx() * helloHop + 2.dp.toPx() * settle -
                        7.dp.toPx() * tap -
                        1.5.dp.toPx() * breathe
                scaleX = 1f + .13f * settle - .045f * helloHop + .08f * tap
                scaleY = 1f - .15f * settle + .055f * helloHop - .07f * tap + .02f * breathe
                rotationZ =
                    -6f * helloHop +
                        4f * sin((greeting.value * 2 * PI).toFloat()) * (1f - greeting.value)
                transformOrigin = TransformOrigin(.5f, .85f)
            }
        ) {
            PuffSprite(face, Modifier.fillMaxSize())
        }
    }
}
