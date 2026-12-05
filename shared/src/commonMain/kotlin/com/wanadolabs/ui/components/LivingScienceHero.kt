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
import kotlin.time.Duration.Companion.seconds
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.artwork_hero_description

/*
 * Home's Electronics hero: the parts of a first circuit drop onto a breadboard, then two jumper
 * leads plug in and the LED lights. Everything is drawn in the picture's own pixels ([Hero]) on a
 * timeline measured in seconds ([Timeline]).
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
    val clock = remember { Animatable(if (Motion.reduced) Timeline.STILL else 0f) }
    LaunchedEffect(ready, visible, Motion.reduced, window.isWindowFocused) {
        if (Motion.reduced) {
            clock.snapTo(Timeline.STILL)
            return@LaunchedEffect
        }
        if (!ready || !visible || !window.isWindowFocused) return@LaunchedEffect
        while (true) {
            if (clock.value >= Timeline.LOOP_END) clock.snapTo(Timeline.LOOP_START)
            val remaining = (Timeline.LOOP_END - clock.value).toDouble().seconds
            clock.animateTo(
                Timeline.LOOP_END,
                tween(
                    remaining.inWholeMilliseconds.toInt().coerceAtLeast(1),
                    easing = LinearEasing,
                ),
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
            val fit = minOf(size.width / Hero.SIZE.width, size.height / Hero.SIZE.height)
            if (fit <= 0f) return@Canvas
            val time = if (Motion.reduced || !ready) Timeline.STILL else clock.value
            translate(
                (size.width - Hero.SIZE.width * fit) / 2f,
                (size.height - Hero.SIZE.height * fit) / 2f,
            ) {
                scale(fit, fit, Offset.Zero) {
                    if (parts != null && time < Timeline.ASSEMBLED)
                        drawAssembly(time, parts, picture)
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
private fun DrawScope.drawAssembly(
    time: Float,
    parts: HeroParts,
    picture: ImageBitmap,
) {
    val board = Timeline.BOARD_DROPS.at(time)
    val led = Timeline.LED_DROPS.at(time)
    val resistor = Timeline.RESISTOR_DROPS.at(time)
    val battery = Timeline.BATTERY_SLIDES.at(time)
    drawOval(
        Brush.radialGradient(
            listOf(BOARD_SHADOW.copy(alpha = .22f * board), Color.Transparent),
            Hero.SHADOW_CENTER,
            Hero.SHADOW_RADIUS,
        ),
        Hero.SHADOW_TOP_LEFT,
        Hero.SHADOW_SIZE,
    )
    if (battery > 0f)
        drawImage(parts.battery, topLeft = Hero.BATTERY_SLIDE * (1f - battery), alpha = battery)
    drawImage(parts.board, topLeft = dropped(Hero.BOARD_DROP, board), alpha = board)
    if (led > 0f) drawImage(parts.led, topLeft = dropped(Hero.LED_DROP, led), alpha = led)
    if (resistor > 0f)
        drawImage(parts.resistor, topLeft = dropped(Hero.RESISTOR_DROP, resistor), alpha = resistor)
    val blend = Timeline.PICTURE_FADES_IN.at(time)
    if (blend > 0f) drawImage(picture, alpha = blend)
}

/** Where a part falling from [height] above its place is, [landed] of the way down. */
private fun dropped(height: Float, landed: Float) = Offset(0f, -height * (1f - landed))

/**
 * The lesson, the same as lab 2's. A breadboard only connects the holes of one short strip. The
 * purple lead from battery minus goes into the resistor's strip. The orange lead from battery plus
 * first lands one strip off, an empty one, so the LED stays dark; then it is lifted and moved into
 * the LED's strip, which closes the circuit and lights it. Then both leads come out and it repeats.
 */
private fun DrawScope.drawWiring(time: Float) {
    val looping = time >= Timeline.LOOP_START
    val sinceLoop = time - Timeline.LOOP_START
    // Seconds since the leads began to move: the first run starts once the parts have assembled,
    // each later loop a moment after the reset.
    val wireTime = if (looping) sinceLoop - Timeline.LOOP_WIRE_DELAY else time - Timeline.ASSEMBLED
    val reset = if (looping) Timeline.LOOP_RESET.at(sinceLoop) else Timeline.FIRST_RESET.at(time)
    val lightOff =
        if (looping) Timeline.LOOP_LIGHT_OFF.at(sinceLoop) else Timeline.FIRST_LIGHT_OFF.at(time)
    val purpleIn = Timeline.PURPLE_PLUGS_IN.at(wireTime)
    val orangeIn = Timeline.ORANGE_PLUGS_IN.at(wireTime)
    val hop = Timeline.ORANGE_HOPS.at(wireTime)
    val light = Timeline.LED_LIGHTS.at(wireTime) * (1f - lightOff)
    if (light > 0f) drawLedLight(light)
    val lift = sin(hop * PI.toFloat()) * Hero.HOP_HEIGHT
    val orangePlugged =
        if (hop > 0f) lerp(Hero.WRONG_HOLE, Hero.RIGHT_HOLE, hop) - Offset(0f, lift)
        else lerp(Hero.ORANGE_LOOSE, Hero.WRONG_HOLE, orangeIn)
    val orangeTip = lerp(orangePlugged, Hero.ORANGE_LOOSE, reset)
    val purpleTip =
        lerp(lerp(Hero.PURPLE_LOOSE, Hero.PURPLE_HOLE, purpleIn), Hero.PURPLE_LOOSE, reset)
    drawLead(orangeLeadPath(orangeTip), orangeTip, OrangeLead)
    drawLead(purpleLeadPath(purpleTip), purpleTip, PurpleLead)
}

/**
 * The orange lead: from battery plus over the top of the board and down to its plug at [tip]. The
 * control points follow the lead in the picture.
 */
private fun orangeLeadPath(tip: Offset) =
    Path().apply {
        moveTo(733.5f, 96f)
        cubicTo(672f, -1.5f, 265.5f, 1.5f, 266.25f, 263.25f)
        val end = tip - Offset(0f, Hero.WIRE_END_ABOVE_TIP)
        cubicTo(267f, 369f, tip.x - 67.5f, tip.y - 126f, end.x, end.y)
    }

/**
 * The purple lead: from battery minus round the right of the board and down to its plug at [tip].
 * The control points follow the lead in the picture.
 */
private fun purpleLeadPath(tip: Offset) =
    Path().apply {
        moveTo(836.25f, 133.5f)
        cubicTo(1008.75f, 105.75f, 1017.75f, 303.75f, 922.5f, 342.75f)
        val end = tip - Offset(0f, Hero.WIRE_END_ABOVE_TIP)
        cubicTo(862.5f, 369f, tip.x + 37.5f, tip.y - 108.75f, end.x, end.y)
    }

/** The LED's halo and its lit glass, at [light] from 0 to 1. */
private fun DrawScope.drawLedLight(light: Float) {
    drawCircle(
        Brush.radialGradient(
            listOf(
                LED_HALO.copy(alpha = .65f * light),
                Ink.glow.copy(alpha = .26f * light),
                Color.Transparent,
            ),
            Hero.HALO_CENTER,
            Hero.HALO_RADIUS,
        ),
        Hero.HALO_RADIUS,
        Hero.HALO_CENTER,
        blendMode = BlendMode.Screen,
    )
    clipPath(Path().apply { addOval(Hero.LED_GLASS) }) {
        drawCircle(
            Brush.radialGradient(
                listOf(
                    LED_CORE.copy(alpha = light),
                    Ink.glow.copy(alpha = .6f * light),
                    Color.Transparent,
                ),
                Hero.CORE_CENTER,
                Hero.CORE_RADIUS,
            ),
            Hero.CORE_RADIUS,
            Hero.CORE_CENTER,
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

/** A jumper lead along [path]: a shadowed cable with a shine, its plug and metal pin at [tip]. */
private fun DrawScope.drawLead(
    path: Path,
    tip: Offset,
    colors: LeadColors,
) {
    drawPath(path, colors.shadow, style = Stroke(Lead.SHADOW_WIDTH, cap = StrokeCap.Round))
    drawPath(path, colors.body, style = Stroke(Lead.BODY_WIDTH, cap = StrokeCap.Round))
    translate(Lead.SHINE_SHIFT.x, Lead.SHINE_SHIFT.y) {
        drawPath(
            path,
            colors.shine.copy(alpha = .72f),
            style = Stroke(Lead.SHINE_WIDTH, cap = StrokeCap.Round),
        )
    }
    val plugLeft = tip.x - Lead.PLUG.width / 2f
    drawRoundRect(
        Brush.horizontalGradient(
            listOf(colors.shadow, colors.connector, colors.shadow),
            plugLeft,
            plugLeft + Lead.PLUG.width,
        ),
        Offset(plugLeft, tip.y - Lead.PLUG_TOP_ABOVE_TIP),
        Lead.PLUG,
        CornerRadius(Lead.PLUG_CORNER, Lead.PLUG_CORNER),
    )
    drawLine(
        CONNECTOR_PIN,
        Offset(tip.x, tip.y - Lead.PIN_LENGTH),
        tip,
        Lead.PIN_WIDTH,
        StrokeCap.Round,
    )
}

private fun lerp(
    from: Offset,
    to: Offset,
    fraction: Float,
): Offset = from + (to - from) * fraction

/** A stretch of the timeline, in seconds. */
private class Span(val begin: Float, val end: Float) {
    /** How far through this span the moment [time] is, eased, from 0 to 1. */
    fun at(time: Float): Float = smoothstep((time - begin) / (end - begin))
}

/** When things happen, in seconds. */
private object Timeline {
    /** The parts have assembled and the wiring begins. */
    const val ASSEMBLED = 2.2f
    /** A moment with the circuit finished and the LED off, shown still when motion is reduced. */
    const val STILL = 8f
    /** The span that loops for ever after the first run. */
    const val LOOP_START = 11.2f
    const val LOOP_END = 20.8f
    /** In each loop the leads start moving a moment after the reset. */
    const val LOOP_WIRE_DELAY = .35f

    // Assembly, from the start.
    val BOARD_DROPS = Span(0f, .8f)
    val LED_DROPS = Span(.75f, 1.48f)
    val RESISTOR_DROPS = Span(.92f, 1.6f)
    val BATTERY_SLIDES = Span(1.6f, ASSEMBLED)
    val PICTURE_FADES_IN = Span(2.05f, ASSEMBLED)

    // Wiring, from when the leads begin to move.
    val PURPLE_PLUGS_IN = Span(0f, 1.2f)
    val ORANGE_PLUGS_IN = Span(1.3f, 2.5f)
    val ORANGE_HOPS = Span(3.5f, 4.3f)
    val LED_LIGHTS = Span(4.3f, 4.9f)

    // The first run ends on its own clock; each loop ends on the loop's.
    val FIRST_LIGHT_OFF = Span(10f, 10.25f)
    val FIRST_RESET = Span(10.25f, LOOP_START)
    val LOOP_LIGHT_OFF = Span(8.05f, 8.3f)
    val LOOP_RESET = Span(8.3f, 9.35f)
}

/** Places in the picture, in its own pixels. */
private object Hero {
    val SIZE = Size(1152f, 768f)

    // The soft shadow under the board as it lands.
    val SHADOW_CENTER = Offset(540f, 626f)
    const val SHADOW_RADIUS = 370f
    val SHADOW_TOP_LEFT = Offset(190f, 565f)
    val SHADOW_SIZE = Size(730f, 170f)

    // How far each part travels into place.
    val BATTERY_SLIDE = Offset(42f, 25f)
    const val BOARD_DROP = 55f
    const val LED_DROP = 90f
    const val RESISTOR_DROP = 65f

    // The LED: its halo, its glass and the bright core inside it.
    val HALO_CENTER = Offset(454f, 275f)
    const val HALO_RADIUS = 112f
    val LED_GLASS = Rect(407f, 186f, 501f, 334f)
    val CORE_CENTER = Offset(454f, 278f)
    const val CORE_RADIUS = 68f

    // Holes: where each lead hangs loose, the empty strip the orange lead tries first, the LED's
    // strip it moves to, and the resistor's strip for the purple lead.
    val ORANGE_LOOSE = Offset(331.5f, 411f)
    val WRONG_HOLE = Offset(400.5f, 560f)
    val RIGHT_HOLE = Offset(470.5f, 535f)
    val PURPLE_LOOSE = Offset(876f, 303.75f)
    val PURPLE_HOLE = Offset(695f, 420f)

    /** How high the orange lead is lifted as it moves from the wrong strip to the right one. */
    const val HOP_HEIGHT = 30f

    /** The cable ends inside its plug, this far above the pin's tip. */
    const val WIRE_END_ABOVE_TIP = 33.75f
}

/** A jumper lead's cable, plug and pin, in the picture's pixels. */
private object Lead {
    const val SHADOW_WIDTH = 17.25f
    const val BODY_WIDTH = 13.5f
    const val SHINE_WIDTH = 3f
    /** The shine sits up and to the left, towards the light. */
    val SHINE_SHIFT = Offset(-1.5f, -2.25f)
    val PLUG = Size(19.5f, 30f)
    const val PLUG_CORNER = 6f
    const val PLUG_TOP_ABOVE_TIP = 39.75f
    const val PIN_LENGTH = 9.75f
    const val PIN_WIDTH = 6.75f
}

// The illustration's own colours: the board's shadow, lit glass and the leads' metal pins.
private val BOARD_SHADOW = Color(0xFF705185)
private val LED_HALO = Color(0xFFFFF2AB)
private val LED_CORE = Color(0xFFFFFFE8)
private val CONNECTOR_PIN = Color(0xFFC2B9BA)
