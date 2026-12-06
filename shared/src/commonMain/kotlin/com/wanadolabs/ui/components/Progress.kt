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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.ui.mascot.BALANCE_LENGTH
import com.wanadolabs.ui.mascot.LocalPuffMomentPage
import com.wanadolabs.ui.mascot.PuffPose
import com.wanadolabs.ui.mascot.PuffSprite
import com.wanadolabs.ui.mascot.keptWithin
import com.wanadolabs.ui.mascot.placedAt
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
 *
 * With [puffBalances], on a page with Puff-Puff's moments, the bar stands on a taller stage where
 * Puff-Puff now and then hops on the marker (see [puffBalanceFrame]). The stage keeps its height
 * whether or not Puff-Puff is there, so nothing below it moves.
 */
@Composable
fun WorkshopProgress(
    fraction: Float,
    modifier: Modifier = Modifier,
    puffBalances: Boolean = false,
) {
    val value = fraction.coerceIn(0f, 1f)
    val progress = animateFloatAsState(value, Motion.tween(PROGRESS_MOVE))
    if (puffBalances && LocalPuffMomentPage.current?.enabled == true && !Motion.reduced) {
        BalanceStage(value, progress, modifier)
    } else {
        Canvas(modifier.height(BAR_HEIGHT).progressSemantics(value)) { drawBar(progress.value) }
    }
}

/**
 * [WorkshopProgress] on its stage: the bar along the bottom, inset so Puff-Puff fits beside the
 * marker at 0% and at 100%, and room above it for Puff-Puff's jumps.
 */
@Composable
private fun BalanceStage(
    value: Float,
    progress: State<Float>,
    modifier: Modifier,
) {
    val playback = rememberPlayback()
    val puffAt = rememberPuffMoment(value, BALANCE_LENGTH, playback)
    val frame = puffAt?.let(::puffBalanceFrame)
    BoxWithConstraints(
        modifier.height(STAGE_HEIGHT).then(playback.tracker).progressSemantics(value)
    ) {
        Canvas(
            Modifier.align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = STAGE_INSET)
                .height(BAR_HEIGHT)
        ) {
            drawBar(progress.value, markerTurn = frame?.markerTurn ?: 0f)
        }
        if (frame != null) {
            val bar = maxWidth - STAGE_INSET * 2
            val marker = STAGE_INSET + markerAlong(bar.value, MARKER_HALF.value, progress.value).dp
            val x = marker - BALANCE_PUFF / 2 + BALANCE_PUFF * frame.sideways
            // Puff-Puff stands on the marker's top point, its feet a little into its own picture.
            val y =
                STAGE_HEIGHT -
                    BAR_HEIGHT / 2 -
                    MARKER_HALF -
                    BALANCE_PUFF * BALANCE_FEET.pivotFractionY -
                    BALANCE_JUMP * frame.rise
            PuffSprite(
                if (frame.cheer) PuffPose.Cheer else PuffPose.Calm,
                Modifier.placedAt(x.keptWithin(maxWidth, BALANCE_PUFF), y, BALANCE_PUFF)
                    .graphicsLayer {
                        alpha = frame.opacity
                        rotationZ = frame.tilt
                        scaleX = 1f + BALANCE_SQUASH_WIDER * frame.squash
                        scaleY = 1f - BALANCE_SQUASH_LOWER * frame.squash
                        transformOrigin = BALANCE_FEET
                    },
            )
        }
    }
}

/** The track filled to [progress], and the marker there, turned by [markerTurn] degrees. */
private fun DrawScope.drawBar(progress: Float, markerTurn: Float = 0f) {
    val y = size.height / 2f
    val track = TRACK.toPx()
    // The track is inset by the marker's half width so the marker sits fully inside the bar at 0%
    // and at 100%.
    val half = MARKER_HALF.toPx().coerceAtMost(size.width / 2f)
    val start = half
    val end = (size.width - half).coerceAtLeast(start)
    val x = markerAlong(size.width, half, progress)
    val corner = CornerRadius(track / 2f, track / 2f)
    val trackTopLeft = Offset(start - track / 2f, y - track / 2f)
    // A translucent plum track: Ink.line vanished on the lavender cards. It reads as "still to do"
    // on every light surface.
    drawRoundRect(
        Ink.brand.copy(alpha = .32f),
        trackTopLeft,
        Size(end - start + track, track),
        corner,
    )
    if (x > start) drawRoundRect(Ink.brand, trackTopLeft, Size(x - start + track, track), corner)
    val marker = Offset(x, y)
    rotate(markerTurn, marker) { drawMarker(marker, half) }
}

/**
 * How far along a bar [width] long the marker's centre is at [progress]: the track is inset by the
 * marker's [half] width so the marker sits fully inside the bar at 0% and at 100%.
 */
private fun markerAlong(width: Float, half: Float, progress: Float): Float {
    val end = (width - half).coerceAtLeast(half)
    return half + (end - half) * progress
}

/** The stage's height: the bar and room above it for Puff-Puff's jumps. */
private val STAGE_HEIGHT = 56.dp

/** How far the bar on the stage is inset, so Puff-Puff beside the marker stays on the stage. */
private val STAGE_INSET = Space.xl

/** Puff-Puff's size on the stage, and how high a jump of height 1 takes it. */
private val BALANCE_PUFF = 30.dp
private val BALANCE_JUMP = 10.dp

/** How much Puff-Puff widens and flattens as it crouches. */
private const val BALANCE_SQUASH_WIDER = .10f
private const val BALANCE_SQUASH_LOWER = .12f

/**
 * Where Puff-Puff's feet are in its picture on the stage: it stands, leans and squashes from there.
 * Lower than PUFF_FEET elsewhere, so it stands on the marker's point rather than above it.
 */
private val BALANCE_FEET = TransformOrigin(.5f, .90f)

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

/**
 * "4 of 12 labs complete" and the percentage above a [WorkshopProgress] bar, which [puffBalances]
 * passes on.
 */
@Composable
fun LabCompletion(
    done: Int,
    total: Int,
    modifier: Modifier = Modifier,
    puffBalances: Boolean = false,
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
        WorkshopProgress(fraction, Modifier.fillMaxWidth(), puffBalances)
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
