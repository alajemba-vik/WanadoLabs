package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_like
import wanadolabs.shared.generated.resources.social_unlike

/**
 * A lab's heart and like count. The heart pops and throws a small burst each time [moment] goes up
 * (one like the reader just made), never for likes already there; with motion reduced it only
 * fills.
 */
@Composable
fun LabLikeButton(
    liked: Boolean,
    count: Int,
    moment: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val scale = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    var seen by remember { mutableIntStateOf(moment) }
    LaunchedEffect(moment, liked, Motion.reduced) {
        val fresh = moment != seen
        seen = moment
        if (!liked || Motion.reduced || !fresh) {
            scale.snapTo(1f)
            burst.snapTo(1f)
            return@LaunchedEffect
        }
        launch {
            scale.snapTo(POP_FROM)
            scale.animateTo(POP_TO, Motion.tween(POP_UP))
            scale.animateTo(1f, Motion.tween(POP_SETTLE))
        }
        burst.snapTo(0f)
        burst.animateTo(1f, Motion.tween(BURST))
    }
    val title = stringResource(if (liked) Res.string.social_unlike else Res.string.social_like)
    Row(
        Modifier.heightIn(min = Dim.iconButton)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = title
                selected = liked
            }
            .padding(horizontal = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Box(Modifier.size(Dim.iconTile), contentAlignment = Alignment.Center) {
            if (burst.value < 1f) Canvas(Modifier.matchParentSize()) { drawBurst(burst.value) }
            GlyphIcon(
                if (liked) Glyph.HeartFilled else Glyph.Heart,
                Dim.icon,
                if (liked) Ink.bad else Ink.muted,
                Modifier.graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                },
            )
        }
        Txt(count.toString(), Type.captionStrong, if (liked) Ink.bad else Ink.ink2)
    }
}

/** Dots flying out of the heart and fading, [progress] from 0 to 1. */
private fun DrawScope.drawBurst(progress: Float) {
    repeat(BURST_DOTS) { index ->
        val angle = index * 2 * PI.toFloat() / BURST_DOTS
        val radius = size.minDimension * (BURST_START + progress * BURST_TRAVEL)
        drawCircle(
            if (index % 2 == 0) Ink.pop else Ink.glow,
            radius = size.minDimension * BURST_DOT * (1f - progress),
            center = center + Offset(cos(angle) * radius, sin(angle) * radius),
            alpha = 1f - progress,
        )
    }
}

private const val POP_FROM = .86f
private const val POP_TO = 1.28f
private val POP_UP = 150.milliseconds
private val POP_SETTLE = 270.milliseconds
private val BURST = 420.milliseconds
private const val BURST_DOTS = 6

/** Where the dots start and how far they travel, as shares of the heart's tile. */
private const val BURST_START = .25f
private const val BURST_TRAVEL = .37f
private const val BURST_DOT = .065f
