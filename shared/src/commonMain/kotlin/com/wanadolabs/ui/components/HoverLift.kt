package com.wanadolabs.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.theme.Motion
import kotlin.time.Duration.Companion.milliseconds

/*
 * Tiles that open something rise a little under the pointer or keyboard focus, so a desktop reader
 * sees what is clickable. Phones never hover, so there they stay still unless [sinkOnPress] is set.
 */

/**
 * How far a tile is lifted: 1 when hovered or focused, 0 at rest, and -1 while pressed when
 * [sinkOnPress] is true. Always 0 when motion is reduced.
 */
@Composable
fun rememberLift(
    interaction: MutableInteractionSource,
    sinkOnPress: Boolean = false,
): State<Float> {
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val pressed by interaction.collectIsPressedAsState()
    return animateFloatAsState(
        when {
            Motion.reduced -> 0f
            sinkOnPress && pressed -> -1f
            hovered || focused -> 1f
            else -> 0f
        },
        Motion.tween(LIFT),
    )
}

/**
 * Moves the element up by [rise] times [lift], and optionally grows it by [grow] and tilts it by
 * [tilt] degrees, so an illustration can do more than the card around it.
 */
fun Modifier.lifted(
    lift: State<Float>,
    rise: Dp = LIFT_RISE,
    grow: Float = 0f,
    tilt: Float = 0f,
): Modifier = graphicsLayer {
    val amount = lift.value
    translationY = -rise.toPx() * amount
    if (grow != 0f) {
        scaleX = 1f + grow * amount
        scaleY = scaleX
    }
    if (tilt != 0f) rotationZ = tilt * amount
}

/** Lifts the element while [interaction] is hovered or focused. */
@Composable
fun Modifier.hoverLift(interaction: MutableInteractionSource, rise: Dp = LIFT_RISE): Modifier =
    lifted(rememberLift(interaction), rise)

private val LIFT = 165.milliseconds
private val LIFT_RISE = 2.dp
