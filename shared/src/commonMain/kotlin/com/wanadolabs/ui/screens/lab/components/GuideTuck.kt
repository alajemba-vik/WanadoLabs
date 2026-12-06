package com.wanadolabs.ui.screens.lab.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.raisedShadow
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.guide_open
import wanadolabs.shared.generated.resources.guide_unread

/**
 * The card going into Puff-Puff and coming back out. [open] is 1 while the card is out and 0 while
 * it is inside Puff-Puff (the spring that brings it out may carry it a touch past 1). [gulp] is
 * Puff-Puff's swell: the gulp as the card goes in, and the wind-up before it comes back out.
 */
internal class TuckMotion(tucked: Boolean) {
    val open = Animatable(if (tucked) 0f else 1f)
    val gulp = Animatable(0f)

    suspend fun tuck() {
        if (Motion.reduced) {
            open.snapTo(0f)
            return
        }
        coroutineScope {
            // Puff-Puff swallows as the card arrives, not after it is gone.
            launch {
                delay(GULP_DELAY)
                gulp.animateTo(1f, Motion.tween(GULP_IN))
                gulp.animateTo(0f, GULP_SETTLE)
            }
            open.animateTo(0f, Motion.tween(TUCK, easing = SUCK_IN))
        }
    }

    /** Brings the card back out. Returns false when it simply appeared, with motion reduced. */
    suspend fun spitOut(): Boolean {
        if (Motion.reduced) {
            open.snapTo(1f)
            return false
        }
        coroutineScope {
            gulp.animateTo(1f, Motion.tween(WIND_UP))
            launch { gulp.animateTo(0f, WIND_UP_SETTLE) }
            open.animateTo(1f, SPIT_OUT)
        }
        return true
    }

    private companion object {
        val GULP_DELAY = 230.milliseconds
        val GULP_IN = 110.milliseconds
        val TUCK = 340.milliseconds
        val WIND_UP = 120.milliseconds
        /** Puff-Puff's wobble back to size after a gulp, and after the wind-up. */
        val GULP_SETTLE = spring<Float>(dampingRatio = .38f, stiffness = 520f)
        val WIND_UP_SETTLE = spring<Float>(dampingRatio = .45f, stiffness = 420f)
        /** The card popping back out, a touch past its size before it settles. */
        val SPIT_OUT = spring<Float>(dampingRatio = .62f, stiffness = 380f)
    }
}

/**
 * The guide tucked away: Puff-Puff on a small disc, a little bigger than in the card's header,
 * wherever the card was. A dot means there is something new to read. Tap to bring the card back
 * out; drag to move Puff-Puff.
 */
@Composable
internal fun PuffBubble(
    pose: MascotPose,
    showMascot: Boolean,
    unread: Boolean,
    discAlpha: () -> Float,
    onOpen: () -> Unit,
    dragModifier: Modifier,
) {
    val open = stringResource(Res.string.guide_open)
    val news = stringResource(Res.string.guide_unread)
    val chrome = puffChrome()
    Box(Modifier.size(PUFF_DISC * chrome)) {
        Box(
            Modifier.matchParentSize()
                .graphicsLayer { alpha = discAlpha() }
                .raisedShadow(CircleShape)
                .clip(CircleShape)
                .background(Ink.surface)
        )
        Box(
            Modifier.matchParentSize()
                .clip(CircleShape)
                .then(dragModifier)
                .clickable(role = Role.Button, onClickLabel = open, onClick = onOpen)
                .semantics { contentDescription = if (unread) news else open },
            contentAlignment = Alignment.Center,
        ) {
            if (showMascot) Mascot(pose, PUFF_TUCKED * chrome)
            else
                Box(Modifier.graphicsLayer { alpha = discAlpha() }) {
                    GlyphIcon(Glyph.ChevronDown, CHEVRON, Ink.brand, rotation = 180f)
                }
        }
        if (unread)
            Box(
                Modifier.align(Alignment.TopEnd)
                    .size(UNREAD_DOT)
                    .graphicsLayer { alpha = discAlpha() }
                    .clip(CircleShape)
                    .background(Ink.brand)
                    .border(Border.outline, Ink.surface, CircleShape)
            )
    }
}

/**
 * Puff-Puff in the card's header, and tucked away: only a little bigger, so it reads as the same
 * Puff-Puff.
 */
internal val PUFF_IN_CARD = 30.dp
internal val PUFF_TUCKED = 38.dp

/** How much bigger the tucked Puff-Puff is drawn: [Dim.LAB_CHROME_WIDE] on a wide screen. */
@Composable
internal fun puffChrome(): Float = if (LocalExpanded.current) Dim.LAB_CHROME_WIDE else 1f

internal val PUFF_DISC = 52.dp
private val CHEVRON = 22.dp
private val UNREAD_DOT = 14.dp

/** Accelerates into Puff-Puff, like something being drawn in. */
internal val SUCK_IN = CubicBezierEasing(.55f, 0f, .8f, .25f)
