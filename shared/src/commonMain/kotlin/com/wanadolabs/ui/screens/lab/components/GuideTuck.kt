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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.raisedShadow
import kotlin.math.max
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
                gulp.animateTo(0f, spring(dampingRatio = .38f, stiffness = 520f))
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
            launch { gulp.animateTo(0f, spring(dampingRatio = .45f, stiffness = 420f)) }
            open.animateTo(1f, spring(dampingRatio = .62f, stiffness = 380f))
        }
        return true
    }

    private companion object {
        val GULP_DELAY = 230.milliseconds
        val GULP_IN = 110.milliseconds
        val TUCK = 340.milliseconds
        val WIND_UP = 120.milliseconds
    }
}

/**
 * The geometry the guide's layout and its gestures share. Plain fields: it is written during
 * layout.
 */
internal class GuideGeometry {
    var bounds = Rect.Zero
    var cardSize = Size.Zero
    /** Where Puff-Puff sits inside the open card, from its top-left corner. */
    var mascotLocal = Offset.Zero
    /** Puff-Puff's centre this frame, in the overlay. */
    var mascot = Offset.Zero
    var bubbleRadius = 0f
    /** How far above the bottom the card's home sits, clear of the organiser's home. */
    var homeLift = 0f

    fun update(
        bounds: Rect,
        mascotLocal: Offset,
        bubbleRadius: Float,
        homeLift: Float,
    ) {
        this.bounds = bounds
        this.mascotLocal = mascotLocal
        this.bubbleRadius = bubbleRadius
        this.homeLift = homeLift
    }

    fun cardTopLeft(pin: Offset?): Offset {
        val raw =
            if (pin == null) Offset(bounds.left, bounds.bottom - homeLift - cardSize.height)
            else pin - mascotLocal
        return Offset(
            raw.x.coerceIn(bounds.left, max(bounds.left, bounds.right - cardSize.width)),
            raw.y.coerceIn(bounds.top, max(bounds.top, bounds.bottom - cardSize.height)),
        )
    }

    fun clampPin(pin: Offset) = cardTopLeft(pin) + mascotLocal

    fun clampBubble(centre: Offset) =
        Offset(
            centre.x.coerceIn(
                bounds.left + bubbleRadius,
                max(bounds.left + bubbleRadius, bounds.right - bubbleRadius),
            ),
            centre.y.coerceIn(
                bounds.top + bubbleRadius,
                max(bounds.top + bubbleRadius, bounds.bottom - bubbleRadius),
            ),
        )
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
    Box(Modifier.size(PUFF_DISC)) {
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
            if (showMascot) Mascot(pose, PUFF_TUCKED)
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
internal val PUFF_DISC = 52.dp
private val CHEVRON = 22.dp
private val UNREAD_DOT = 14.dp

/** Accelerates into Puff-Puff, like something being drawn in. */
internal val SUCK_IN = CubicBezierEasing(.55f, 0f, .8f, .25f)
