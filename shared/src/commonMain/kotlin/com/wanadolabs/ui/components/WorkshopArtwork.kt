package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.artwork_computer
import wanadolabs.shared.generated.resources.artwork_electronics

/**
 * Purpose-made editorial art for the product surfaces. This deliberately sits apart from the
 * interactive bench renderer: a welcome surface can be warm and tactile without pretending to be a
 * live circuit diagram. [file] is the picture's path inside files/illustrations.
 */
enum class WorkshopObject(val file: String) {
    Circuit("electronics_hero_v1.png"),
    Computer("computer.png"),
    Meter("meter.png"),
    Badge("badge.png"),
    LivingHero("living-science/hero-sculptural-base.webp"),
    LivingCircuit("living-science/electronics-workshop.webp"),
    HeroBoard("living-science/hero-board.webp"),
    HeroLed("living-science/hero-led.webp"),
    HeroResistor("living-science/hero-resistor.webp"),
    HeroBattery("living-science/hero-battery.webp"),
}

/** How a workshop looks wherever it appears: its name, its object and its tint. */
enum class BenchLook(val title: StringResource, val objectArt: WorkshopObject, val tint: Color) {
    Electronics(Res.string.artwork_electronics, WorkshopObject.LivingCircuit, Ink.canvasWarm),
    Computer(Res.string.artwork_computer, WorkshopObject.Computer, Ink.mintLight);

    companion object {
        fun forField(id: String): BenchLook = if (id == HARDWARE_FIELD) Computer else Electronics
    }
}

/** The catalogue id of the Build a PC workshop. */
const val HARDWARE_FIELD = "hardware"

/** The catalogue id of the Electronics workshop. */
const val ELECTRONICS_FIELD = "electronics"

/**
 * A workshop's object, fitted inside the element. Given a [powerOnKey], it switches on once it is
 * on screen, and again whenever the key changes: the circuit's LED glows, the computer's fan spins
 * up. With reduced motion it is shown still.
 */
@Composable
fun WorkshopArt(
    art: WorkshopObject,
    modifier: Modifier = Modifier,
    description: String? = null,
    powerOnKey: String? = null,
) {
    val image = rememberIllustration(art.file)
    val window = LocalWindowInfo.current
    var visible by remember { mutableStateOf(false) }
    val power = remember(powerOnKey, art) { Animatable(0f) }
    LaunchedEffect(image, visible, Motion.reduced, window.isWindowFocused, powerOnKey) {
        if (Motion.reduced || powerOnKey == null) {
            power.snapTo(1f)
            return@LaunchedEffect
        }
        if (image == null || !visible || !window.isWindowFocused) return@LaunchedEffect
        delay(if (art == WorkshopObject.Computer) FAN_DELAY else LED_DELAY)
        power.animateTo(1f, tween(POWER_ON_MILLIS))
    }
    Box(modifier.onShown { visible = it }) {
        val bitmap = image ?: return@Box
        val animated = powerOnKey != null && !Motion.reduced
        val amount = if (animated) power.value else 1f
        Image(bitmap, description, Modifier.matchParentSize(), contentScale = ContentScale.Fit)
        if (!animated) return@Box
        when (art) {
            WorkshopObject.LivingCircuit,
            WorkshopObject.Circuit ->
                Canvas(Modifier.matchParentSize()) { drawLedGlow(bitmap, art, amount) }
            WorkshopObject.Computer ->
                // The PC's equivalent of the LED lighting: the case fan spins up and settles.
                if (amount in .001f..<.999f)
                    Canvas(Modifier.matchParentSize()) { drawFanSpin(bitmap, amount) }
            else -> {}
        }
    }
}

/** Where [bitmap] sits when fitted inside the canvas, centred. */
private fun DrawScope.fitted(bitmap: ImageBitmap): Rect {
    val fit = minOf(size.width / bitmap.width, size.height / bitmap.height)
    val width = bitmap.width * fit
    val height = bitmap.height * fit
    return Rect(Offset((size.width - width) / 2f, (size.height - height) / 2f), Size(width, height))
}

/** A warm halo over the circuit's LED, at [amount] from 0 to 1. */
private fun DrawScope.drawLedGlow(
    bitmap: ImageBitmap,
    art: WorkshopObject,
    amount: Float,
) {
    val frame = fitted(bitmap)
    val center =
        if (art == WorkshopObject.LivingCircuit)
            frame.topLeft + Offset(frame.width * .36f, frame.height * .27f)
        else frame.topLeft + Offset(frame.width * .355f, frame.height * .38f)
    val radius = frame.width * .19f
    drawCircle(
        Brush.radialGradient(
            listOf(
                POWER_HALO.copy(alpha = .65f * amount),
                Ink.glow.copy(alpha = .2f * amount),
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

/** The computer's fan, cut out of the picture and turned two eased turns over the power-on. */
private fun DrawScope.drawFanSpin(bitmap: ImageBitmap, amount: Float) {
    val frame = fitted(bitmap)
    val hub = frame.topLeft + Offset(frame.width * .326f, frame.height * .524f)
    clipPath(Path().apply { addOval(Rect(center = hub, radius = frame.width * .052f)) }) {
        rotate(720f * smoothstep(amount), hub) {
            drawImage(
                bitmap,
                dstOffset = IntOffset(frame.left.roundToInt(), frame.top.roundToInt()),
                dstSize = IntSize(frame.width.roundToInt(), frame.height.roundToInt()),
            )
        }
    }
}

// The fan waits a little longer than the LED, so the computer reads as booting.
private val LED_DELAY = 350.milliseconds
private val FAN_DELAY = 650.milliseconds
private const val POWER_ON_MILLIS = 1250

/** The LED's lit glass, the illustration's own colour. */
private val POWER_HALO = Color(0xFFFFF6B2)
