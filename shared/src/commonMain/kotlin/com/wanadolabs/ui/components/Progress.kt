package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.ui.mascot.LocalPuffMomentPage
import com.wanadolabs.ui.mascot.PuffPose
import com.wanadolabs.ui.mascot.PuffSprite
import com.wanadolabs.ui.mascot.puffBalanceFrame
import com.wanadolabs.ui.mascot.rememberPuffMoment
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.tweenOver
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.progress_labs_complete
import wanadolabs.shared.generated.resources.progress_percent
import wanadolabs.shared.generated.resources.progress_star_rating

/**
 * How far along something is, [fraction] from 0 to 1: a plum track filled from the start, with the
 * brand's amber diamond marking the point reached. The marker glides to a new value.
 */
@Composable
fun WorkshopProgress(
    fraction: Float,
    modifier: Modifier = Modifier,
    puffMomentKey: String? = null,
) {
    val value = fraction.coerceIn(0f, 1f)
    val progress = animateFloatAsState(value, Motion.tween(PROGRESS_MOVE))
    if (puffMomentKey != null && LocalPuffMomentPage.current?.enabled == true && !Motion.reduced) {
        BalanceProgress(value, progress.value, puffMomentKey, modifier)
    } else {
        Canvas(modifier.height(BAR_HEIGHT).progressSemantics(value)) {
            drawWorkshopTrack(progress.value)
        }
    }
}

@Composable
private fun BalanceProgress(
    value: Float,
    progress: Float,
    anchorKey: String,
    modifier: Modifier,
) {
    val atlas = rememberIllustration("puff-poses.png")
    val moment =
        rememberPuffMoment(
            anchorKey = "balance:$anchorKey:$value",
            durationMillis = 5600,
            eligible = atlas != null,
        )
    BoxWithConstraints(
        modifier.height(BALANCE_HEIGHT).then(moment.tracker).progressSemantics(value)
    ) {
        val width = maxWidth
        val inset = BALANCE_INSET
        Canvas(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = inset)
                .height(BAR_HEIGHT)
        ) {
            val turn = if (moment.canPlay) puffBalanceFrame(moment.phase.value).markerTurn else 0f
            drawWorkshopTrack(progress, turn)
        }
        if (moment.canPlay && moment.phase.value >= 0f) {
            val frame = puffBalanceFrame(moment.phase.value)
            val centre =
                inset +
                    MARKER_HALF +
                    (width - inset * 2 - MARKER_HALF * 2).coerceAtLeast(0.dp) * progress
            PuffSprite(
                if (frame.cheer) PuffPose.Cheer else PuffPose.Calm,
                Modifier.align(Alignment.TopStart)
                    .offset {
                        val left =
                            (centre - BALANCE_PUFF / 2 + BALANCE_PUFF * frame.sideways).coerceIn(
                                0.dp,
                                (width - BALANCE_PUFF).coerceAtLeast(0.dp),
                            )
                        val top =
                            BALANCE_HEIGHT -
                                BAR_HEIGHT / 2 -
                                MARKER_HALF -
                                BALANCE_PUFF * .90f -
                                10.dp * frame.rise
                        IntOffset(left.roundToPx(), top.roundToPx())
                    }
                    .size(BALANCE_PUFF)
                    .graphicsLayer {
                        alpha = frame.opacity
                        rotationZ = frame.tilt
                        scaleX = 1f + .10f * frame.squash
                        scaleY = 1f - .12f * frame.squash
                        transformOrigin = TransformOrigin(.5f, .90f)
                    },
            )
        }
    }
}

private val BALANCE_HEIGHT = 56.dp
private val BALANCE_INSET = 20.dp
private val BALANCE_PUFF = 30.dp

private fun DrawScope.drawWorkshopTrack(progress: Float, turn: Float = 0f) {
    val y = size.height / 2f
    val track = TRACK.toPx()
    val half = MARKER_HALF.toPx().coerceAtMost(size.width / 2f)
    val start = half
    val end = (size.width - half).coerceAtLeast(start)
    val x = start + (end - start) * progress
    val corner = CornerRadius(track / 2f, track / 2f)
    val trackTopLeft = Offset(start - track / 2f, y - track / 2f)
    drawRoundRect(
        Ink.brand.copy(alpha = .32f),
        trackTopLeft,
        Size(end - start + track, track),
        corner,
    )
    if (x > start) drawRoundRect(Ink.brand, trackTopLeft, Size(x - start + track, track), corner)
    val marker = Offset(x, y)
    rotate(turn, marker) { drawMarker(marker, half) }
}

/**
 * The brand's amber diamond, the spark at the centre of the app icon. A pale halo separates it from
 * the track: it is a marker, not a draggable slider thumb.
 */
private fun DrawScope.drawMarker(center: Offset, half: Float) {
    fun diamond(radius: Float) =
        Path().apply {
            moveTo(center.x, center.y - radius)
            lineTo(center.x + radius, center.y)
            lineTo(center.x, center.y + radius)
            lineTo(center.x - radius, center.y)
            close()
        }
    drawPath(diamond(half), Ink.surface)
    drawPath(diamond(half - 1.5.dp.toPx()), Ink.brandDark)
    drawPath(diamond(half - 3.dp.toPx()), Ink.apricot)
    // A glint on the upper-left facet, as on a lit bead.
    val glint = half * .38f
    drawLine(
        Color.White.copy(alpha = .75f),
        Offset(center.x - glint, center.y - glint * .35f),
        Offset(center.x - glint * .35f, center.y - glint),
        1.4.dp.toPx(),
        StrokeCap.Round,
    )
}

private val PROGRESS_MOVE = 260.milliseconds
private val BAR_HEIGHT = 18.dp
private val TRACK = 6.dp
private val MARKER_HALF = 8.dp

/** "4 of 12 labs complete" and the percentage above a [WorkshopProgress] bar. */
@Composable
fun LabCompletion(
    done: Int,
    total: Int,
    modifier: Modifier = Modifier,
    puffMomentKey: String? = null,
) {
    val fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Row(Modifier.fillMaxWidth()) {
            Txt(
                stringResource(Res.string.progress_labs_complete, done, total),
                Type.caption,
                Ink.ink2,
                Modifier.weight(1f),
            )
            Txt(
                stringResource(Res.string.progress_percent, (fraction * 100).toInt()),
                Type.caption,
                Ink.brand,
            )
        }
        WorkshopProgress(fraction, Modifier.fillMaxWidth(), puffMomentKey)
    }
}

/**
 * The stars a lab earned, out of [LabRunner.MAX_STARS]: the middle one larger and raised, as on a
 * podium. [size] is about one star's height. With [reveal] the earned stars grow in one after
 * another.
 */
@Composable
fun StarRow(
    stars: Int,
    size: Dp = Dim.icon,
    modifier: Modifier = Modifier,
    reveal: Boolean = false,
) {
    val earned = stars.coerceIn(0, LabRunner.MAX_STARS)
    val entrance =
        if (reveal && !Motion.reduced) {
            remember(earned) { Animatable(0f) }
                .also { motion ->
                    LaunchedEffect(motion) { motion.animateTo(1f, tweenOver(REVEAL)) }
                }
        } else null
    val description = stringResource(Res.string.progress_star_rating, earned, LabRunner.MAX_STARS)
    Canvas(
        modifier.size(width = size * ROW_WIDTH, height = size * ROW_HEIGHT).semantics {
            contentDescription = description
        }
    ) {
        val unit = this.size.width / ROW_WIDTH
        repeat(LabRunner.MAX_STARS) { index ->
            val middle = index == 1
            val center = Offset(unit * (.56f + index), unit * if (middle) .50f else .75f)
            // Each earned star grows in a little after the one before it.
            val grown =
                if (index < earned)
                    (((entrance?.value ?: 1f) - index * STAR_STAGGER) / STAR_GROWS).coerceIn(0f, 1f)
                else 1f
            val radius = unit * (if (middle) .46f else .38f) * (.68f + .32f * grown)
            // The outer stars lean outwards.
            val star = starPath(center, radius, radius * STAR_NOTCH, tilt = (index - 1) * .15)
            drawPath(star, if (index < earned) Ink.glow.copy(alpha = grown) else Ink.canvasWarm)
            drawPath(
                star,
                if (index < earned) Ink.glowDark.copy(alpha = grown) else Ink.line,
                style = Stroke(1.dp.toPx(), join = StrokeJoin.Round),
            )
        }
    }
}

/**
 * In a [StarRow]'s reveal, each star starts this share of the reveal after the one before, and
 * grows over [STAR_GROWS] of it.
 */
private const val STAR_STAGGER = .18f
private const val STAR_GROWS = .58f

/** How deep a [StarRow] star's notches cut, as a share of its points' reach. */
private const val STAR_NOTCH = .49f

private val REVEAL = 530.milliseconds

// The row's size in star units: three stars side by side with a little air, and room for the
// raised middle one.
private const val ROW_WIDTH = 3.1f
private const val ROW_HEIGHT = 1.22f
