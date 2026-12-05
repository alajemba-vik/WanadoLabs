package com.wanadolabs.ui.mascot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.smoothstep
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.tweenOver
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.mascot_get_hint
import wanadolabs.shared.generated.resources.mascot_named

/**
 * Puff-Puff, the lab guide, showing the face for [pose] and breathing gently. [celebrate] plays one
 * hop and spin instead, for a finished lab. Still when motion is reduced.
 */
@Composable
fun Mascot(
    pose: MascotPose,
    size: Dp,
    modifier: Modifier = Modifier,
    celebrate: Boolean = false,
) {
    when {
        Motion.reduced -> PuffSprite(pose.face, modifier.size(size))
        celebrate -> CelebratingPuff(modifier.size(size))
        else -> BreathingPuff(pose.face, modifier.size(size))
    }
}

/** One hop with a full turn and a squash on take-off, then still. */
@Composable
private fun CelebratingPuff(modifier: Modifier) {
    val timeline = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        timeline.snapTo(0f)
        timeline.animateTo(1f, tweenOver(CELEBRATE, LinearEasing))
    }
    Box(
        modifier.graphicsLayer {
            val progress = timeline.value
            val lift = sin((progress * PI).toFloat()).coerceAtLeast(0f)
            val turn = smoothstep((progress - .18f) / .64f)
            val squash = (1f - abs(progress - .13f) * 9f).coerceAtLeast(0f)
            translationY = -(24.dp.toPx() * lift) + 3.dp.toPx() * squash
            rotationY = 360f * turn
            rotationZ = 12f * sin((progress * 2 * PI).toFloat())
            scaleX = 1f + .13f * squash
            scaleY = 1f - .16f * squash
            cameraDistance = 15.dp.toPx()
            transformOrigin = TransformOrigin(.5f, .83f)
        }
    ) {
        PuffSprite(PuffPose.Cheer, Modifier.fillMaxSize())
    }
}

/** A slow rise and fall, so Puff-Puff looks alive while waiting. */
@Composable
private fun BreathingPuff(pose: PuffPose, modifier: Modifier) {
    val idle = rememberInfiniteTransition(label = "Puff breathing")
    val breath =
        idle.animateFloat(
            0f,
            1f,
            infiniteRepeatable(tweenOver(BREATH), RepeatMode.Reverse),
            label = "Breath",
        )
    Box(
        modifier.graphicsLayer {
            translationY = -1.8.dp.toPx() * breath.value
            scaleY = 1f + .025f * breath.value
            transformOrigin = TransformOrigin(.5f, .82f)
        }
    ) {
        PuffSprite(pose, Modifier.fillMaxSize())
    }
}

/**
 * Puff-Puff as a button that gives a hint. A short lean and settle answers each tap at the point of
 * interaction, and a cheer marks each new [milestone] (the step number).
 */
@Composable
fun TappableMascot(
    pose: MascotPose,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    milestone: Int = 0,
) {
    val motion = remember { Animatable(1f) }
    var taps by remember { mutableIntStateOf(0) }
    var previousMilestone by remember { mutableIntStateOf(milestone) }
    var previousTaps by remember { mutableIntStateOf(taps) }
    var celebratingStep by remember { mutableStateOf(false) }
    val reduced = Motion.reduced
    val label = stringResource(Res.string.mascot_get_hint)
    val description = stringResource(Res.string.mascot_named, label)
    LaunchedEffect(taps, milestone, reduced) {
        val advanced = milestone > previousMilestone
        val tapped = taps > previousTaps
        previousMilestone = milestone
        previousTaps = taps
        if ((advanced || tapped) && !reduced) {
            celebratingStep = advanced
            motion.snapTo(0f)
            motion.animateTo(1f, tweenOver(REACT, LinearEasing))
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
        val reacting = !reduced && motion.value in REACTING_FACE
        val expression =
            when {
                !reacting -> pose
                celebratingStep -> MascotPose.CHEER
                else -> MascotPose.THINKING
            }
        Mascot(
            expression,
            size,
            Modifier.graphicsLayer {
                if (!reduced) {
                    val progress = motion.value
                    val bounce = sin((progress * PI).toFloat())
                    rotationZ = -13f * sin((progress * 2 * PI).toFloat()) * (1f - progress)
                    translationY = -9.dp.toPx() * bounce
                    scaleX = 1f + .08f * bounce
                    scaleY = 1f - .07f * bounce
                }
            },
        )
    }
}

private val CELEBRATE = 980.milliseconds
private val BREATH = 1800.milliseconds
private val REACT = 580.milliseconds

/** The part of a tap's reaction during which Puff-Puff shows the reacting face. */
private val REACTING_FACE = .12f..0.68f
