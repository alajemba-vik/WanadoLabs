package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.mascot.PuffPose
import com.wanadolabs.ui.mascot.PuffSprite
import com.wanadolabs.ui.mascot.rememberPuffMoment
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.tweenOver
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

/** An [Illustration], fitted inside the element and still. */
@Composable
fun WorkshopArt(
    art: Illustration,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val image = rememberIllustration(art.file)
    if (image == null) Box(modifier) // keeps the picture's space while it loads
    else Image(image, description, modifier, contentScale = ContentScale.Fit)
}

/**
 * The illustrations that can switch on, and how: the circuits' LED lights, the computer's case fan
 * spins up. Positions are shares of the picture's width and height, radii shares of its width, so
 * they hold at any size.
 */
enum class PoweredIllustration(
    val illustration: Illustration,
    internal val effect: PowerOn,
) {
    Circuit(
        Illustration.Circuit,
        PowerOn.LedGlow(
            led = Offset(.355f, .38f),
            radius = .19f,
            glass = Rect(.295f, .24f, .41f, .49f),
        ),
    ),
    ElectronicsWorkshop(
        Illustration.ElectronicsWorkshop,
        PowerOn.LedGlow(
            led = Offset(.36f, .27f),
            radius = .19f,
            glass = Rect(.275f, .07f, .47f, .325f),
        ),
    ),
    Computer(
        Illustration.Computer,
        PowerOn.FanSpin(
            hub = Offset(.326f, .524f),
            radius = .052f,
            processor = Offset(.5f, .49f),
            processorRadius = .075f,
        ),
    ),
}

/**
 * How a [PoweredIllustration] switches on, where the parts that light up or move are, and which
 * [IdleAnimation]s it plays on its workshop's page (see [IdleMotion]). The idle animations belong
 * to the kind of effect, so an LED picture can only be given animations an LED can play.
 */
internal sealed interface PowerOn {
    /** How long after the picture is seen it switches on. */
    val delay: Duration

    /** What the picture does now and then on its workshop's page. */
    val idleAnimations: List<IdleAnimation>

    /**
     * The LED lights: a warm halo centred on [led]. [glass] is the LED's dome, which shows dark
     * when the LED is out and smokes when it blows.
     */
    data class LedGlow(
        val led: Offset,
        val radius: Float,
        val glass: Rect,
    ) : PowerOn {
        override val delay = 350.milliseconds
        override val idleAnimations =
            listOf(IdleAnimation.LedSwell, IdleAnimation.LedBlink, IdleAnimation.LedBlowOut)
    }

    /**
     * The case fan, round [hub], spins up and settles. It waits a little longer than an LED, so the
     * computer reads as booting. The [processor] is where the board glows when it is busy.
     */
    data class FanSpin(
        val hub: Offset,
        val radius: Float,
        val processor: Offset,
        val processorRadius: Float,
    ) : PowerOn {
        override val delay = 650.milliseconds
        override val idleAnimations =
            listOf(IdleAnimation.FanTurn, IdleAnimation.FanRunsUp, IdleAnimation.ProcessorPulse)
    }
}

/**
 * A [PoweredIllustration] that switches on once it is seen, and again whenever [replayKey] changes
 * (a different lab or workshop). Given an [idle], it then plays the picture's idle animations now
 * and then. With reduced motion it is the still picture alone, without either.
 */
@Composable
fun PoweredWorkshopArt(
    art: PoweredIllustration,
    replayKey: Any,
    modifier: Modifier = Modifier,
    description: String? = null,
    idle: IdleMotion? = null,
    puffMomentKey: String? = null,
) {
    val image = rememberIllustration(art.illustration.file)
    val playback = rememberPlayback()
    val power = remember(replayKey, art) { Animatable(0f) }
    LaunchedEffect(image, playback.canPlay, Motion.reduced, replayKey) {
        if (Motion.reduced) {
            power.snapTo(1f)
            return@LaunchedEffect
        }
        if (image == null || !playback.canPlay) return@LaunchedEffect
        if (power.value < 1f) {
            delay(art.effect.delay)
            power.animateTo(1f, tweenOver(POWER_ON, POWER_ON_EASING))
        }
        idle?.run(art.effect.idleAnimations)
    }
    val atlas = if (puffMomentKey != null) rememberIllustration("puff-poses.png") else null
    val moment =
        if (puffMomentKey != null)
            rememberPuffMoment(
                anchorKey = "peek:$puffMomentKey",
                durationMillis = 3800,
                eligible = atlas != null && image != null && playback.canPlay && power.value >= 1f,
            )
        else null
    Box(modifier.then(playback.tracker).then(moment?.tracker ?: Modifier)) {
        val bitmap = image ?: return@Box
        Image(bitmap, description, Modifier.matchParentSize(), contentScale = ContentScale.Fit)
        if (Motion.reduced) return@Box
        Canvas(Modifier.matchParentSize()) {
            val area = fitCentered(bitmap.size)
            val frame = idle?.frame ?: IdleFrame.Rest
            when (val effect = art.effect) {
                is PowerOn.LedGlow -> drawLed(bitmap, area, effect, power.value, frame)
                is PowerOn.FanSpin -> drawComputer(bitmap, area, effect, power.value, frame)
            }
        }
        if (moment?.canPlay == true && moment.phase.value >= 0f) {
            ArtworkPeek(bitmap, moment.phase.value, Modifier.matchParentSize())
        }
    }
}

@Composable
private fun ArtworkPeek(bitmap: ImageBitmap, phase: Float, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val fit = minOf(maxWidth.value / bitmap.width, maxHeight.value / bitmap.height)
        val frameW = (bitmap.width * fit).dp
        val frameH = (bitmap.height * fit).dp
        val sprite = (frameW * .16f).coerceIn(24.dp, 52.dp)
        val enter = smoothstep(phase / .25f)
        val leave = smoothstep((phase - .73f) / .27f)
        val left =
            ((maxWidth + frameW) / 2 - sprite - frameW * .05f).coerceIn(
                0.dp,
                (maxWidth - sprite).coerceAtLeast(0.dp),
            )
        val top =
            ((maxHeight - frameH) / 2 + frameH * .77f - sprite * .72f * enter * (1f - leave))
                .coerceIn(0.dp, (maxHeight - sprite).coerceAtLeast(0.dp))
        PuffSprite(
            if (phase > .45f) PuffPose.Cheer else PuffPose.Calm,
            Modifier.align(Alignment.TopStart)
                .offset {
                    IntOffset(left.roundToPx(), top.roundToPx())
                }
                .size(sprite)
                .graphicsLayer {
                    alpha = smoothstep(phase / .15f) * (1f - smoothstep((phase - .86f) / .14f))
                    rotationZ = 11f * enter * (1f - leave)
                },
        )
    }
}

/**
 * The LED at [power] (0 off, 1 switched on) as [frame] has it: its halo, larger and stronger when
 * brighter than usual; its glass dulled while it is off or out, so switching on is seen as the LED
 * lighting, as the fan is seen to turn; the flash and smoke when it blows.
 */
private fun DrawScope.drawLed(
    bitmap: ImageBitmap,
    area: Rect,
    glow: PowerOn.LedGlow,
    power: Float,
    frame: IdleFrame,
) {
    val center = area.at(glow.led)
    val radius = area.width * glow.radius
    val glass = Rect(area.at(glow.glass.topLeft), area.at(glow.glass.bottomRight))
    val light = power * frame.ledLight
    val out = 1f - light.coerceAtMost(1f)
    if (out > 0f) drawUnlitGlass(bitmap, area, glass, out)
    val overdrive = (light - 1f).coerceAtLeast(0f)
    drawLedHalo(center, radius * (1f + HALO_GROWTH * overdrive), light.coerceAtMost(BRIGHTEST))
    if (frame.flash > 0f) drawBlowFlash(center, radius, frame.flash)
    if (frame.smoke > 0f && frame.smoke < 1f) drawSmoke(glass.topCenter, area.width, frame.smoke)
}

/**
 * The computer at [power] as [frame] has it: the case fan, cut out of the picture and turned, and
 * the processor's glow. The picture already shows the fan at rest, so the turning copy is drawn
 * only while the fan is part of the way round a turn.
 */
private fun DrawScope.drawComputer(
    bitmap: ImageBitmap,
    area: Rect,
    computer: PowerOn.FanSpin,
    power: Float,
    frame: IdleFrame,
) {
    val degrees = powerOnFanDegrees(power) + frame.fanDegrees
    if (degrees % FULL_TURN != 0f) {
        val hub = area.at(computer.hub)
        clipPath(
            Path().apply { addOval(Rect(center = hub, radius = area.width * computer.radius)) }
        ) {
            rotate(degrees, hub) { drawPicture(bitmap, area) }
        }
    }
    if (frame.processorGlow > 0f)
        drawProcessorGlow(
            area.at(computer.processor),
            area.width * computer.processorRadius,
            frame.processorGlow,
        )
}

/** [bitmap] drawn into [area], as the Image under the canvas draws it. */
internal fun DrawScope.drawPicture(
    bitmap: ImageBitmap,
    area: Rect,
    alpha: Float = 1f,
    colorFilter: ColorFilter? = null,
) =
    drawImage(
        bitmap,
        dstOffset = IntOffset(area.left.roundToInt(), area.top.roundToInt()),
        dstSize = IntSize(area.width.roundToInt(), area.height.roundToInt()),
        alpha = alpha,
        colorFilter = colorFilter,
    )

/** How far the case fan has turned, in degrees, when the computer is [power] of the way on. */
internal fun powerOnFanDegrees(power: Float): Float = FAN_TURN_DEGREES * smoothstep(power)

/**
 * A lit LED's warm halo, [light] from 0 (off) to 1 (its usual glow; up to [BRIGHTEST] when
 * overdriven). Shared by every illustrated circuit so an LED glows the same everywhere.
 */
internal fun DrawScope.drawLedHalo(
    center: Offset,
    radius: Float,
    light: Float,
) =
    drawGlow(
        center,
        radius,
        listOf(
            LED_HALO.copy(alpha = LED_HALO_STRENGTH * light),
            Ink.glow.copy(alpha = LED_HALO_EDGE_STRENGTH * light),
        ),
    )

/**
 * A soft round light at [center], fading through [colors] from the middle out to nothing at
 * [radius]. Screened over the picture, so it only ever brightens what is under it.
 */
internal fun DrawScope.drawGlow(
    center: Offset,
    radius: Float,
    colors: List<Color>,
) =
    drawCircle(
        Brush.radialGradient(colors + Color.Transparent, center, radius),
        radius,
        center,
        blendMode = BlendMode.Screen,
    )

/** The point at shares [share] of this rectangle's width and height. */
internal fun Rect.at(share: Offset) = topLeft + Offset(width * share.x, height * share.y)

private val ImageBitmap.size
    get() = Size(width.toFloat(), height.toFloat())

/** How long a picture takes to switch on, and how it eases. */
internal val POWER_ON = 1250.milliseconds
internal val POWER_ON_EASING = FastOutSlowInEasing

internal const val FULL_TURN = 360f

/** How far the case fan turns as the computer switches on: two whole turns. */
private const val FAN_TURN_DEGREES = 2 * FULL_TURN

/** How much wider the halo grows for each unit of light above the LED's usual glow. */
private const val HALO_GROWTH = .6f

/** How strong the halo's inner and outer layers are in an LED's usual glow. */
private const val LED_HALO_STRENGTH = .65f
private const val LED_HALO_EDGE_STRENGTH = .26f

/** The most light the halo shows: its strongest layer is fully opaque at this level. */
private const val BRIGHTEST = 1f / LED_HALO_STRENGTH

/** Lit LED glass, the illustrations' own colour. */
internal val LED_HALO = Color(0xFFFFF2AB)
