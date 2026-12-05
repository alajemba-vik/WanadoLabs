package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.wanadolabs.bundledBytes
import com.wanadolabs.data.decodeImage
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.artwork_computer
import wanadolabs.shared.generated.resources.artwork_electronics
import wanadolabs.shared.generated.resources.artwork_hero_description

/**
 * Purpose-made editorial art for the product surfaces. This deliberately sits apart from the
 * interactive bench renderer: a welcome surface can be warm and tactile without pretending to be a
 * live circuit diagram.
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

@Composable
private fun artwork(art: WorkshopObject): ImageBitmap? {
    var image by remember(art) { mutableStateOf(artCache[art]) }
    LaunchedEffect(art) {
        if (image == null) {
            try {
                image = decodeImage(bundledBytes("files/illustrations/${art.file}"))
                image?.let { artCache[art] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                image = null
            }
        }
    }
    return image
}

private fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

private fun phase(t: Float, begin: Float, end: Float): Float = ease((t - begin) / (end - begin))

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

@Composable
fun LivingScienceHero(
    modifier: Modifier = Modifier,
    paused: Boolean = false,
    replayKey: Int = 0,
    description: String? = stringResource(Res.string.artwork_hero_description),
) {
    val image = artwork(WorkshopObject.LivingHero)
    val board = artwork(WorkshopObject.HeroBoard)
    val led = artwork(WorkshopObject.HeroLed)
    val resistor = artwork(WorkshopObject.HeroResistor)
    val battery = artwork(WorkshopObject.HeroBattery)
    val ready = image != null && board != null && led != null && resistor != null && battery != null
    val window = LocalWindowInfo.current
    var visible by remember { mutableStateOf(false) }
    val clock = remember(replayKey) { Animatable(if (Motion.reduced) 8f else 0f) }
    LaunchedEffect(ready, visible, paused, Motion.reduced, window.isWindowFocused, replayKey) {
        if (Motion.reduced) {
            clock.snapTo(8f)
            return@LaunchedEffect
        }
        if (!ready || !visible || paused || !window.isWindowFocused) return@LaunchedEffect
        if (clock.value < 10f) {
            clock.animateTo(
                10f,
                tween(
                    ((10f - clock.value) * 1000).toInt(),
                    easing = LinearEasing,
                ),
            )
        }
        while (true) {
            if (clock.value >= 20.8f) clock.snapTo(11.2f)
            clock.animateTo(
                20.8f,
                tween(
                    ((20.8f - clock.value) * 1000).toInt().coerceAtLeast(1),
                    easing = LinearEasing,
                ),
            )
        }
    }
    Box(
        modifier.onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            visible = bounds.width > 0f && bounds.height > 0f
        }
    ) {
        if (image != null) {
            Canvas(
                Modifier.matchParentSize().semantics {
                    if (description != null) contentDescription = description
                }
            ) {
                val fit = minOf(size.width / 1152f, size.height / 768f)
                if (fit <= 0f) return@Canvas
                val origin =
                    Offset((size.width - 1152f * fit) / 2f, (size.height - 768f * fit) / 2f)
                val time = if (Motion.reduced || !ready) 8f else clock.value
                val assembly = time < 2.2f
                translate(origin.x, origin.y) {
                    scale(fit, fit, Offset.Zero) {
                        if (assembly && ready) {
                            val base = phase(time, 0f, .8f)
                            val ledProgress = phase(time, .75f, 1.48f)
                            val resistorProgress = phase(time, .92f, 1.6f)
                            val batteryProgress = phase(time, 1.6f, 2.2f)
                            drawOval(
                                Brush.radialGradient(
                                    listOf(
                                        BOARD_SHADOW.copy(alpha = .22f * base),
                                        Color.Transparent,
                                    ),
                                    Offset(540f, 626f),
                                    370f,
                                ),
                                Offset(190f, 565f),
                                Size(730f, 170f),
                            )
                            if (batteryProgress > 0f)
                                drawImage(
                                    battery!!,
                                    topLeft =
                                        Offset(
                                            42f * (1f - batteryProgress),
                                            25f * (1f - batteryProgress),
                                        ),
                                    alpha = batteryProgress,
                                )
                            drawImage(
                                board!!,
                                topLeft = Offset(0f, -55f * (1f - base)),
                                alpha = base,
                            )
                            if (ledProgress > 0f)
                                drawImage(
                                    led!!,
                                    topLeft = Offset(0f, -90f * (1f - ledProgress)),
                                    alpha = ledProgress,
                                )
                            if (resistorProgress > 0f)
                                drawImage(
                                    resistor!!,
                                    topLeft = Offset(0f, -65f * (1f - resistorProgress)),
                                    alpha = resistorProgress,
                                )
                            val blend = phase(time, 2.05f, 2.2f)
                            if (blend > 0f) drawImage(image, alpha = blend)
                        } else {
                            drawImage(image)
                            val loop = time >= 11.2f
                            // Wire time: seconds since the wires began. The first run starts them
                            // once the parts have assembled; each later loop starts them a moment
                            // after the reset.
                            val u = if (loop) time - 11.2f - .35f else time - 2.2f
                            val reset =
                                if (loop) phase(time - 11.2f, 8.3f, 9.35f)
                                else phase(time, 10.25f, 11.2f)
                            val lightOff =
                                if (loop) phase(time - 11.2f, 8.05f, 8.3f)
                                else phase(time, 10f, 10.25f)
                            // A real breadboard only connects the holes of one short strip. The
                            // purple lead from battery minus goes into the resistor's strip. The
                            // orange lead from battery plus first lands one strip off, an empty
                            // one, so the LED stays dark; then it is lifted and moved into the
                            // LED's strip, which closes the circuit and lights it. The same lesson
                            // as lab 2.
                            val second = phase(u, 0f, 1.2f)
                            val first = phase(u, 1.3f, 2.5f)
                            val hop = phase(u, 3.5f, 4.3f)
                            val light = phase(u, 4.3f, 4.9f) * (1f - lightOff)
                            if (light > 0f) {
                                val glow = Offset(454f, 275f)
                                drawCircle(
                                    Brush.radialGradient(
                                        listOf(
                                            LED_HALO.copy(alpha = .65f * light),
                                            Ink.glow.copy(alpha = .26f * light),
                                            Color.Transparent,
                                        ),
                                        glow,
                                        112f,
                                    ),
                                    112f,
                                    glow,
                                    blendMode = BlendMode.Screen,
                                )
                                val bulb = Path().apply { addOval(Rect(407f, 186f, 501f, 334f)) }
                                clipPath(bulb) {
                                    drawCircle(
                                        Brush.radialGradient(
                                            listOf(
                                                LED_CORE.copy(alpha = light),
                                                Ink.glow.copy(alpha = .6f * light),
                                                Color.Transparent,
                                            ),
                                            Offset(454f, 278f),
                                            68f,
                                        ),
                                        68f,
                                        Offset(454f, 278f),
                                        blendMode = BlendMode.Screen,
                                    )
                                }
                            }
                            // Hole positions in the picture's own pixels: an empty strip two over,
                            // then the LED's strip.
                            val wrong = Offset(400.5f, 560f)
                            val right = Offset(470.5f, 535f)
                            val lift = sin(hop * PI.toFloat()) * 30f
                            // On reset both leads come straight out of their holes back to where
                            // they hang loose.
                            val looseA = Offset(331.5f, 411f)
                            val looseB = Offset(876f, 303.75f)
                            val plugA =
                                if (hop > 0f)
                                    Offset(
                                        lerp(wrong.x, right.x, hop),
                                        lerp(wrong.y, right.y, hop) - lift,
                                    )
                                else
                                    Offset(
                                        lerp(looseA.x, wrong.x, first),
                                        lerp(looseA.y, wrong.y, first),
                                    )
                            val ax = lerp(plugA.x, looseA.x, reset)
                            val ay = lerp(plugA.y, looseA.y, reset)
                            val bx = lerp(lerp(looseB.x, 695f, second), looseB.x, reset)
                            val by = lerp(lerp(looseB.y, 420f, second), looseB.y, reset)
                            val a =
                                Path().apply {
                                    moveTo(733.5f, 96f)
                                    cubicTo(672f, -1.5f, 265.5f, 1.5f, 266.25f, 263.25f)
                                    cubicTo(267f, 369f, ax - 67.5f, ay - 126f, ax, ay - 33.75f)
                                }
                            val b =
                                Path().apply {
                                    moveTo(836.25f, 133.5f)
                                    cubicTo(1008.75f, 105.75f, 1017.75f, 303.75f, 922.5f, 342.75f)
                                    cubicTo(862.5f, 369f, bx + 37.5f, by - 108.75f, bx, by - 33.75f)
                                }
                            renderWire(
                                a,
                                Offset(ax, ay),
                                ORANGE_LEAD_SHADOW,
                                ORANGE_LEAD,
                                ORANGE_LEAD_SHINE,
                                ORANGE_LEAD_TIP,
                            )
                            renderWire(
                                b,
                                Offset(bx, by),
                                PURPLE_LEAD_SHADOW,
                                PURPLE_LEAD,
                                PURPLE_LEAD_SHINE,
                                PURPLE_LEAD_TIP,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.renderWire(
    path: Path,
    tip: Offset,
    shadow: Color,
    body: Color,
    highlight: Color,
    connector: Color,
) {
    drawPath(path, shadow, style = Stroke(17.25f, cap = StrokeCap.Round))
    drawPath(path, body, style = Stroke(13.5f, cap = StrokeCap.Round))
    translate(-1.5f, -2.25f) {
        drawPath(path, highlight.copy(alpha = .72f), style = Stroke(3f, cap = StrokeCap.Round))
    }
    drawRoundRect(
        Brush.horizontalGradient(listOf(shadow, connector, shadow), tip.x - 9.75f, tip.x + 9.75f),
        Offset(tip.x - 9.75f, tip.y - 39.75f),
        Size(19.5f, 30f),
        CornerRadius(6f, 6f),
    )
    drawLine(CONNECTOR_PIN, Offset(tip.x, tip.y - 9.75f), tip, 6.75f, StrokeCap.Round)
}

@Composable
fun WorkshopArt(
    art: WorkshopObject,
    modifier: Modifier = Modifier,
    description: String? = null,
    powerOnKey: String? = null,
) {
    val image = artwork(art)
    val window = LocalWindowInfo.current
    var visible by remember { mutableStateOf(false) }
    val power = remember(powerOnKey, art) { Animatable(0f) }
    LaunchedEffect(image, visible, Motion.reduced, window.isWindowFocused, powerOnKey) {
        if (Motion.reduced || powerOnKey == null) {
            power.snapTo(1f)
            return@LaunchedEffect
        }
        if (image == null || !visible || !window.isWindowFocused) return@LaunchedEffect
        delay(if (art == WorkshopObject.Computer) 650 else 350)
        power.animateTo(1f, tween(1250))
    }
    Box(
        modifier.onGloballyPositioned { coordinates ->
            val bounds = coordinates.boundsInWindow()
            visible = bounds.width > 0f && bounds.height > 0f
        }
    ) {
        image?.let { bitmap ->
            val animated = powerOnKey != null && !Motion.reduced
            val amount = if (animated) power.value else 1f
            Image(bitmap, description, Modifier.matchParentSize(), contentScale = ContentScale.Fit)
            if (
                animated && (art == WorkshopObject.LivingCircuit || art == WorkshopObject.Circuit)
            ) {
                Canvas(Modifier.matchParentSize()) {
                    val fit = minOf(size.width / bitmap.width, size.height / bitmap.height)
                    val width = bitmap.width * fit
                    val height = bitmap.height * fit
                    val origin = Offset((size.width - width) / 2f, (size.height - height) / 2f)
                    val center =
                        if (art == WorkshopObject.LivingCircuit)
                            origin + Offset(width * .36f, height * .27f)
                        else origin + Offset(width * .355f, height * .38f)
                    val radius = width * .19f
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
            }
            if (animated && art == WorkshopObject.Computer && amount in .001f..<.999f) {
                // Power on: the case fan spins up and settles, the PC's equivalent of the LED
                // lighting.
                Canvas(Modifier.matchParentSize()) {
                    val fit = minOf(size.width / bitmap.width, size.height / bitmap.height)
                    val width = bitmap.width * fit
                    val height = bitmap.height * fit
                    val origin = Offset((size.width - width) / 2f, (size.height - height) / 2f)
                    val hub = origin + Offset(width * .326f, height * .524f)
                    clipPath(Path().apply { addOval(Rect(center = hub, radius = width * .052f)) }) {
                        rotate(720f * ease(amount), hub) {
                            drawImage(
                                bitmap,
                                dstOffset = IntOffset(origin.x.roundToInt(), origin.y.roundToInt()),
                                dstSize = IntSize(width.roundToInt(), height.roundToInt()),
                            )
                        }
                    }
                }
            }
        }
    }
}

private val artCache = mutableMapOf<WorkshopObject, ImageBitmap>()

// The illustrations' own colours: lit glass, the two jumper leads and their metal pins.
private val BOARD_SHADOW = Color(0xFF705185)
private val LED_HALO = Color(0xFFFFF2AB)
private val LED_CORE = Color(0xFFFFFFE8)
private val POWER_HALO = Color(0xFFFFF6B2)
private val ORANGE_LEAD_SHADOW = Color(0xFF88532F)
private val ORANGE_LEAD = Color(0xFFE99640)
private val ORANGE_LEAD_SHINE = Color(0xFFFFD38B)
private val ORANGE_LEAD_TIP = Color(0xFFB7824E)
private val PURPLE_LEAD_SHADOW = Color(0xFF432B55)
private val PURPLE_LEAD = Color(0xFF76538C)
private val PURPLE_LEAD_SHINE = Color(0xFFB69BCE)
private val PURPLE_LEAD_TIP = Color(0xFF80618E)
private val CONNECTOR_PIN = Color(0xFFC2B9BA)
