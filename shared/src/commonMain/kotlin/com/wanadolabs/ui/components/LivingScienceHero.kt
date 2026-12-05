package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.sin
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.artwork_hero_description

/*
 * Home's Electronics hero: the parts of a first circuit drop onto a breadboard, then two jumper
 * leads plug in and the LED lights. Everything is drawn in the picture's own pixels (1152 × 768)
 * on a timeline measured in seconds.
 */

/** The loose parts that assemble at the start, drawn over the finished picture's frame. */
private class HeroParts(
    val board: ImageBitmap,
    val led: ImageBitmap,
    val resistor: ImageBitmap,
    val battery: ImageBitmap,
)

@Composable
private fun rememberHeroParts(): HeroParts? {
    val board = rememberIllustration(WorkshopObject.HeroBoard.file)
    val led = rememberIllustration(WorkshopObject.HeroLed.file)
    val resistor = rememberIllustration(WorkshopObject.HeroResistor.file)
    val battery = rememberIllustration(WorkshopObject.HeroBattery.file)
    return if (board != null && led != null && resistor != null && battery != null)
        HeroParts(board, led, resistor, battery)
    else null
}

/**
 * The animated Electronics hero. It plays once it is on screen and the window has focus, then loops
 * the wiring lesson; with reduced motion it shows the finished circuit, still.
 */
@Composable
fun LivingScienceHero(
    modifier: Modifier = Modifier,
    description: String? = stringResource(Res.string.artwork_hero_description),
) {
    val picture = rememberIllustration(WorkshopObject.LivingHero.file)
    val parts = rememberHeroParts()
    val ready = picture != null && parts != null
    val window = LocalWindowInfo.current
    var visible by remember { mutableStateOf(false) }
    val clock = remember { Animatable(if (Motion.reduced) STILL_TIME else 0f) }
    LaunchedEffect(ready, visible, Motion.reduced, window.isWindowFocused) {
        if (Motion.reduced) {
            clock.snapTo(STILL_TIME)
            return@LaunchedEffect
        }
        if (!ready || !visible || !window.isWindowFocused) return@LaunchedEffect
        while (true) {
            if (clock.value >= LOOP_END) clock.snapTo(LOOP_START)
            val seconds = LOOP_END - clock.value
            clock.animateTo(
                LOOP_END,
                tween((seconds * 1000).toInt().coerceAtLeast(1), easing = LinearEasing),
            )
        }
    }
    Box(modifier.onShown { visible = it }) {
        if (picture == null) return@Box
        Canvas(
            Modifier.matchParentSize().semantics {
                if (description != null) contentDescription = description
            }
        ) {
            val fit = minOf(size.width / PICTURE_WIDTH, size.height / PICTURE_HEIGHT)
            if (fit <= 0f) return@Canvas
            val time = if (Motion.reduced || !ready) STILL_TIME else clock.value
            translate(
                (size.width - PICTURE_WIDTH * fit) / 2f,
                (size.height - PICTURE_HEIGHT * fit) / 2f,
            ) {
                scale(fit, fit, Offset.Zero) {
                    if (parts != null && time < ASSEMBLED) drawAssembly(time, parts, picture)
                    else {
                        drawImage(picture)
                        drawWiring(time)
                    }
                }
            }
        }
    }
}

/** The parts drop into place one by one, then the finished picture fades over them. */
private fun DrawScope.drawAssembly(time: Float, parts: HeroParts, picture: ImageBitmap) {
    val base = phase(time, 0f, .8f)
    val led = phase(time, .75f, 1.48f)
    val resistor = phase(time, .92f, 1.6f)
    val battery = phase(time, 1.6f, ASSEMBLED)
    drawOval(
        Brush.radialGradient(
            listOf(BOARD_SHADOW.copy(alpha = .22f * base), Color.Transparent),
            Offset(540f, 626f),
            370f,
        ),
        Offset(190f, 565f),
        Size(730f, 170f),
    )
    if (battery > 0f)
        drawImage(
            parts.battery,
            topLeft = Offset(42f * (1f - battery), 25f * (1f - battery)),
            alpha = battery,
        )
    drawImage(parts.board, topLeft = Offset(0f, -55f * (1f - base)), alpha = base)
    if (led > 0f) drawImage(parts.led, topLeft = Offset(0f, -90f * (1f - led)), alpha = led)
    if (resistor > 0f)
        drawImage(parts.resistor, topLeft = Offset(0f, -65f * (1f - resistor)), alpha = resistor)
    val blend = phase(time, 2.05f, ASSEMBLED)
    if (blend > 0f) drawImage(picture, alpha = blend)
}

/**
 * The lesson, the same as lab 2's. A breadboard only connects the holes of one short strip. The
 * purple lead from battery minus goes into the resistor's strip. The orange lead from battery plus
 * first lands one strip off, an empty one, so the LED stays dark; then it is lifted and moved into
 * the LED's strip, which closes the circuit and lights it. Then both leads come out and it repeats.
 */
private fun DrawScope.drawWiring(time: Float) {
    val looping = time >= LOOP_START
    val sinceLoop = time - LOOP_START
    // Seconds since the leads began to move: the first run starts once the parts have assembled,
    // each later loop a moment after the reset.
    val wireTime = if (looping) sinceLoop - .35f else time - ASSEMBLED
    val reset = if (looping) phase(sinceLoop, 8.3f, 9.35f) else phase(time, 10.25f, LOOP_START)
    val lightOff = if (looping) phase(sinceLoop, 8.05f, 8.3f) else phase(time, 10f, 10.25f)
    val purpleIn = phase(wireTime, 0f, 1.2f)
    val orangeIn = phase(wireTime, 1.3f, 2.5f)
    val hop = phase(wireTime, 3.5f, 4.3f)
    val light = phase(wireTime, 4.3f, 4.9f) * (1f - lightOff)
    if (light > 0f) drawLedLight(light)
    val lift = sin(hop * PI.toFloat()) * 30f
    val orangePlugged =
        if (hop > 0f) lerp(WRONG_HOLE, RIGHT_HOLE, hop) - Offset(0f, lift)
        else lerp(ORANGE_LOOSE, WRONG_HOLE, orangeIn)
    val orangeTip = lerp(orangePlugged, ORANGE_LOOSE, reset)
    val purpleTip = lerp(lerp(PURPLE_LOOSE, PURPLE_HOLE, purpleIn), PURPLE_LOOSE, reset)
    val orange =
        Path().apply {
            moveTo(733.5f, 96f)
            cubicTo(672f, -1.5f, 265.5f, 1.5f, 266.25f, 263.25f)
            cubicTo(
                267f,
                369f,
                orangeTip.x - 67.5f,
                orangeTip.y - 126f,
                orangeTip.x,
                orangeTip.y - 33.75f,
            )
        }
    val purple =
        Path().apply {
            moveTo(836.25f, 133.5f)
            cubicTo(1008.75f, 105.75f, 1017.75f, 303.75f, 922.5f, 342.75f)
            cubicTo(
                862.5f,
                369f,
                purpleTip.x + 37.5f,
                purpleTip.y - 108.75f,
                purpleTip.x,
                purpleTip.y - 33.75f,
            )
        }
    drawLead(orange, orangeTip, OrangeLead)
    drawLead(purple, purpleTip, PurpleLead)
}

/** The LED's halo and its lit glass, at [light] from 0 to 1. */
private fun DrawScope.drawLedLight(light: Float) {
    val halo = Offset(454f, 275f)
    drawCircle(
        Brush.radialGradient(
            listOf(
                LED_HALO.copy(alpha = .65f * light),
                Ink.glow.copy(alpha = .26f * light),
                Color.Transparent,
            ),
            halo,
            112f,
        ),
        112f,
        halo,
        blendMode = BlendMode.Screen,
    )
    val core = Offset(454f, 278f)
    clipPath(Path().apply { addOval(Rect(407f, 186f, 501f, 334f)) }) {
        drawCircle(
            Brush.radialGradient(
                listOf(
                    LED_CORE.copy(alpha = light),
                    Ink.glow.copy(alpha = .6f * light),
                    Color.Transparent,
                ),
                core,
                68f,
            ),
            68f,
            core,
            blendMode = BlendMode.Screen,
        )
    }
}

/** The colours of one jumper lead, from the illustration. */
private class LeadColors(
    val shadow: Color,
    val body: Color,
    val shine: Color,
    val connector: Color,
)

private val OrangeLead =
    LeadColors(Color(0xFF88532F), Color(0xFFE99640), Color(0xFFFFD38B), Color(0xFFB7824E))
private val PurpleLead =
    LeadColors(Color(0xFF432B55), Color(0xFF76538C), Color(0xFFB69BCE), Color(0xFF80618E))

/** A jumper lead along [path], with its plug and metal pin at [tip]. */
private fun DrawScope.drawLead(path: Path, tip: Offset, colors: LeadColors) {
    drawPath(path, colors.shadow, style = Stroke(17.25f, cap = StrokeCap.Round))
    drawPath(path, colors.body, style = Stroke(13.5f, cap = StrokeCap.Round))
    translate(-1.5f, -2.25f) {
        drawPath(path, colors.shine.copy(alpha = .72f), style = Stroke(3f, cap = StrokeCap.Round))
    }
    drawRoundRect(
        Brush.horizontalGradient(
            listOf(colors.shadow, colors.connector, colors.shadow),
            tip.x - 9.75f,
            tip.x + 9.75f,
        ),
        Offset(tip.x - 9.75f, tip.y - 39.75f),
        Size(19.5f, 30f),
        CornerRadius(6f, 6f),
    )
    drawLine(CONNECTOR_PIN, Offset(tip.x, tip.y - 9.75f), tip, 6.75f, StrokeCap.Round)
}

/** How far through the span from [begin] to [end] the time [t] is, eased. */
private fun phase(t: Float, begin: Float, end: Float): Float =
    smoothstep((t - begin) / (end - begin))

private fun lerp(from: Offset, to: Offset, t: Float): Offset = from + (to - from) * t

// The picture's own size, in pixels.
private const val PICTURE_WIDTH = 1152f
private const val PICTURE_HEIGHT = 768f

// The timeline, in seconds: the parts have assembled; a moment with the circuit finished and the
// LED off, shown still when motion is reduced; and the span that loops for ever.
private const val ASSEMBLED = 2.2f
private const val STILL_TIME = 8f
private const val LOOP_START = 11.2f
private const val LOOP_END = 20.8f

// Hole positions: where each lead hangs loose, the empty strip the orange lead tries first, the
// LED's strip it moves to, and the resistor's strip for the purple lead.
private val ORANGE_LOOSE = Offset(331.5f, 411f)
private val WRONG_HOLE = Offset(400.5f, 560f)
private val RIGHT_HOLE = Offset(470.5f, 535f)
private val PURPLE_LOOSE = Offset(876f, 303.75f)
private val PURPLE_HOLE = Offset(695f, 420f)

// The illustration's own colours: the board's shadow, lit glass and the leads' metal pins.
private val BOARD_SHADOW = Color(0xFF705185)
private val LED_HALO = Color(0xFFFFF2AB)
private val LED_CORE = Color(0xFFFFFFE8)
private val CONNECTOR_PIN = Color(0xFFC2B9BA)
