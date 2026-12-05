package com.wanadolabs.ui.mascot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.tweenOver
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.mascot_say_hello
import wanadolabs.shared.generated.resources.mascot_waving

/** How Puff-Puff behaves on a welcome page. */
enum class WelcomeMood {
    /** The first meeting: one warm hello-hop, then quiet breathing. */
    Hello,
    /** Explaining: calmer, with an occasional lean towards the words. */
    Attentive,
}

/**
 * Puff-Puff's welcome is a small performance rather than a repeating sticker. He notices the
 * learner, gathers himself and acts out his [mood], with long stillness between gestures. Tapping
 * him gets a quick wave, never a distracting spin.
 */
@Composable
fun ExcitedMascot(
    size: Dp,
    modifier: Modifier = Modifier,
    mood: WelcomeMood = WelcomeMood.Hello,
    onTap: () -> Unit = {},
) {
    val greeting = remember { Animatable(1f) }
    var taps by remember { mutableIntStateOf(0) }
    LaunchedEffect(taps) {
        if (taps > 0 && !Motion.reduced) {
            greeting.snapTo(0f)
            greeting.animateTo(1f, spring(dampingRatio = .54f, stiffness = 360f))
        }
    }
    val helloLabel = stringResource(Res.string.mascot_say_hello)
    val waving = stringResource(Res.string.mascot_waving)
    val tapModifier =
        modifier
            .size(size * STAGE)
            .clickable(role = Role.Button, onClickLabel = helloLabel) {
                taps++
                onTap()
            }
            .semantics { contentDescription = waving }
    if (Motion.reduced) {
        Box(tapModifier, contentAlignment = Alignment.Center) {
            PuffSprite(PuffPose.Cheer, Modifier.size(size))
        }
        return
    }
    // A long cycle leaves real stillness between gestures. The first moment reads as a greeting;
    // the rest feels like a companion patiently waiting beside the learner.
    val loop = rememberInfiniteTransition(label = "Puff welcome")
    val cycle =
        loop.animateFloat(
            0f,
            1f,
            infiniteRepeatable(tweenOver(WELCOME_CYCLE, LinearEasing)),
            label = "Welcome cycle",
        )
    Box(tapModifier, contentAlignment = Alignment.Center) {
        // State is read inside the drawing lambdas, so each frame redraws without recomposing.
        Canvas(Modifier.matchParentSize()) { drawHelloSparks(cycle.value) }
        when (mood) {
            WelcomeMood.Hello -> HelloHop(cycle, greeting.asState(), size)
            WelcomeMood.Attentive -> AttentiveLean(cycle, greeting.asState(), size)
        }
    }
}

/**
 * One short burst of sparks that belongs to the hello. Repeating confetti would make an
 * instructional page restless.
 */
private fun DrawScope.drawHelloSparks(cycle: Float) {
    val reach = size.minDimension
    // Each spark: when in the cycle it appears, and its direction in turns.
    listOf(.14f to -.38f, .18f to .36f, .23f to -.1f).forEachIndexed { index, (start, turns) ->
        val life = ((cycle - start + 1f) % 1f) / .18f
        if (life !in 0f..1f) return@forEachIndexed
        val angle = (turns * 2 * PI).toFloat() + index
        val distance = reach * (.36f + .1f * life)
        val at = center + Offset(cos(angle) * distance, sin(angle) * distance * .8f)
        val arm = reach * .05f * sin((life * PI).toFloat())
        val color = if (index % 2 == 0) Ink.glow else Ink.brand
        val width = reach * .022f
        drawLine(color, at - Offset(arm, 0f), at + Offset(arm, 0f), width, StrokeCap.Round)
        drawLine(color, at - Offset(0f, arm), at + Offset(0f, arm), width, StrokeCap.Round)
    }
}

/**
 * [WelcomeMood.Hello]: one hello-hop with a cheerful face, a landing squash, then quiet breathing.
 */
@Composable
private fun HelloHop(
    cycleState: State<Float>,
    greetingState: State<Float>,
    size: Dp,
) {
    val face = if (cycleState.value in 0.10f..0.36f) PuffPose.Cheer else PuffPose.Calm
    Box(
        Modifier.size(size).graphicsLayer {
            val cycle = cycleState.value
            val greeting = greetingState.value
            val helloHop = arc(cycle, .08f, .31f)
            val settle = (1f - abs(cycle - .31f) / .045f).coerceAtLeast(0f)
            val breathe =
                ((sin((cycle * 2 * PI).toFloat()) + 1f) / 2f) * if (cycle > .42f) 1f else 0f
            val tap = sin((greeting * PI).toFloat())
            translationY =
                -20.dp.toPx() * helloHop + 2.dp.toPx() * settle -
                    7.dp.toPx() * tap -
                    1.5.dp.toPx() * breathe
            scaleX = 1f + .13f * settle - .045f * helloHop + .08f * tap
            scaleY = 1f - .15f * settle + .055f * helloHop - .07f * tap + .02f * breathe
            rotationZ = -6f * helloHop + 4f * sin((greeting * 2 * PI).toFloat()) * (1f - greeting)
            transformOrigin = TransformOrigin(.5f, .85f)
        }
    ) {
        PuffSprite(face, Modifier.fillMaxSize())
    }
}

/**
 * [WelcomeMood.Attentive]: a calmer guide. An occasional lean and nod towards the bubble, then
 * stillness for reading; the face stays thoughtful rather than treating instruction as a
 * celebration.
 */
@Composable
private fun AttentiveLean(
    cycleState: State<Float>,
    greetingState: State<Float>,
    size: Dp,
) {
    val face = if (cycleState.value in 0.28f..0.42f) PuffPose.Cheer else PuffPose.Calm
    Box(
        Modifier.size(size).graphicsLayer {
            val cycle = cycleState.value
            val greeting = greetingState.value
            val sway = sin((cycle * 2 * PI).toFloat())
            val attentive = (1f - abs(cycle - .34f) / .16f).coerceIn(0f, 1f)
            val tap = sin((greeting * PI).toFloat())
            translationY = -4.dp.toPx() * attentive - 7.dp.toPx() * tap
            rotationZ =
                4f + 2.5f * sway * attentive -
                    7f * sin((greeting * 2 * PI).toFloat()) * (1f - greeting)
            scaleY = 1f + .035f * attentive - .06f * tap
            scaleX = 1f - .02f * attentive + .07f * tap
            transformOrigin = TransformOrigin(.5f, .85f)
        }
    ) {
        PuffSprite(face, Modifier.fillMaxSize())
    }
}

/** A half sine from [from] to [to] in the cycle: 0, up to 1, back to 0. Zero outside it. */
private fun arc(
    cycle: Float,
    from: Float,
    to: Float,
): Float {
    val progress = (cycle - from) / (to - from)
    return if (progress in 0f..1f) sin((progress * PI).toFloat()) else 0f
}

private val WELCOME_CYCLE = 4200.milliseconds

/**
 * Puff-Puff stands in a box this much larger than himself: it holds his sparks, and all of it is
 * tappable.
 */
private const val STAGE = 1.5f
