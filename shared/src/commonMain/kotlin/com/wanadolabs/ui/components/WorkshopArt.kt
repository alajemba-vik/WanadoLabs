package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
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
 * The old form, where a non-null [powerOnKey] asked for the power-on. Kept until the onboarding
 * screen moves to [PoweredWorkshopArt].
 */
@Deprecated("Use WorkshopArt for a still picture, PoweredWorkshopArt for one that switches on.")
@Composable
fun WorkshopArt(
    art: Illustration,
    modifier: Modifier = Modifier,
    description: String? = null,
    powerOnKey: String?,
) {
    val powered = PoweredIllustration.entries.firstOrNull { it.illustration == art }
    if (powerOnKey != null && powered != null)
        PoweredWorkshopArt(powered, powerOnKey, modifier, description)
    else WorkshopArt(art, modifier, description)
}

/**
 * The illustrations that can switch on, and how: the circuits' LED lights, the computer's case fan
 * spins up. Positions are shares of the picture's width and height, radii shares of its width, so
 * they hold at any size.
 */
enum class PoweredIllustration(val illustration: Illustration, val effect: PowerOn) {
    Circuit(Illustration.Circuit, PowerOn.LedGlow(led = Offset(.355f, .38f), radius = .19f)),
    ElectronicsWorkshop(
        Illustration.ElectronicsWorkshop,
        PowerOn.LedGlow(led = Offset(.36f, .27f), radius = .19f),
    ),
    Computer(Illustration.Computer, PowerOn.FanSpin(hub = Offset(.326f, .524f), radius = .052f)),
}

/** How a [PoweredIllustration] switches on. */
sealed interface PowerOn {
    /** How long after the picture is seen it switches on. */
    val delay: Duration

    /** The LED lights: a warm halo centred on its glass. */
    data class LedGlow(val led: Offset, val radius: Float) : PowerOn {
        override val delay = 350.milliseconds
    }

    /**
     * The case fan spins up and settles. It waits a little longer than an LED, so the computer
     * reads as booting.
     */
    data class FanSpin(val hub: Offset, val radius: Float) : PowerOn {
        override val delay = 650.milliseconds
    }
}

/**
 * A [PoweredIllustration] that switches on once it is seen, and again whenever [replayKey] changes
 * (a different lab or workshop). With reduced motion it is shown already on, still.
 */
@Composable
fun PoweredWorkshopArt(
    art: PoweredIllustration,
    replayKey: Any,
    modifier: Modifier = Modifier,
    description: String? = null,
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
        delay(art.effect.delay)
        power.animateTo(1f, tween(POWER_ON.inWholeMilliseconds.toInt()))
    }
    Box(modifier.then(playback.tracker)) {
        val bitmap = image ?: return@Box
        Image(bitmap, description, Modifier.matchParentSize(), contentScale = ContentScale.Fit)
        if (Motion.reduced) return@Box
        when (val effect = art.effect) {
            is PowerOn.LedGlow ->
                Canvas(Modifier.matchParentSize()) { drawLedGlow(bitmap, effect, power.value) }
            is PowerOn.FanSpin -> {
                // The picture already shows the fan at rest: the turning copy is drawn over it only
                // while it moves.
                val turning = power.value > 0f && power.value < 1f
                if (turning)
                    Canvas(Modifier.matchParentSize()) { drawFanSpin(bitmap, effect, power.value) }
            }
        }
    }
}

private fun DrawScope.drawLedGlow(
    bitmap: ImageBitmap,
    glow: PowerOn.LedGlow,
    amount: Float,
) {
    val frame = fitCentered(bitmap.size)
    drawLedHalo(frame.at(glow.led), frame.width * glow.radius, amount)
}

/** The fan, cut out of the picture and turned two eased turns as it powers on. */
private fun DrawScope.drawFanSpin(
    bitmap: ImageBitmap,
    fan: PowerOn.FanSpin,
    amount: Float,
) {
    val frame = fitCentered(bitmap.size)
    val hub = frame.at(fan.hub)
    clipPath(Path().apply { addOval(Rect(center = hub, radius = frame.width * fan.radius)) }) {
        rotate(FAN_TURN_DEGREES * smoothstep(amount), hub) {
            drawImage(
                bitmap,
                dstOffset = IntOffset(frame.left.roundToInt(), frame.top.roundToInt()),
                dstSize = IntSize(frame.width.roundToInt(), frame.height.roundToInt()),
            )
        }
    }
}

/**
 * A lit LED's warm halo, [light] from 0 (off) to 1. Shared by every illustrated circuit so an LED
 * glows the same everywhere.
 */
internal fun DrawScope.drawLedHalo(
    center: Offset,
    radius: Float,
    light: Float,
) {
    drawCircle(
        Brush.radialGradient(
            listOf(
                LED_HALO.copy(alpha = .65f * light),
                Ink.glow.copy(alpha = .26f * light),
                Color.Transparent,
            ),
            center,
            radius,
        ),
        radius,
        center,
        blendMode = BlendMode.Screen,
    )
}

/** The point at shares [share] of this rectangle's width and height. */
private fun Rect.at(share: Offset) = topLeft + Offset(width * share.x, height * share.y)

private val ImageBitmap.size
    get() = Size(width.toFloat(), height.toFloat())

private val POWER_ON = 1250.milliseconds
private const val FAN_TURN_DEGREES = 720f

/** Lit LED glass, the illustrations' own colour. */
private val LED_HALO = Color(0xFFFFF2AB)
