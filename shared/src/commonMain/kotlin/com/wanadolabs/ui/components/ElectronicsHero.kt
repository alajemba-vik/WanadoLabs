package com.wanadolabs.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.mascot.LocalPuffTarget
import com.wanadolabs.ui.mascot.PuffPose
import com.wanadolabs.ui.mascot.PuffSprite
import com.wanadolabs.ui.mascot.rememberPuffMoment
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.tweenOver
import kotlin.math.PI
import kotlin.math.sin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.artwork_hero_description

/*
 * Home's Electronics hero: the parts of a first circuit drop onto a breadboard, then two jumper
 * leads plug in and the LED lights. Everything is drawn in the picture's own pixels ([Hero]) on one
 * [Timeline]; the leads themselves are drawn by [HeroLead].
 */

/**
 * The loose parts that assemble at the start, each on its own layer the size of the scene, and the
 * table they land on: [table] arrives with the board, [batteryShadow] with the battery.
 */
private class HeroParts(
    val table: ImageBitmap,
    val batteryShadow: ImageBitmap,
    val board: ImageBitmap,
    val led: ImageBitmap,
    val resistor: ImageBitmap,
    val battery: ImageBitmap,
)

@Composable
private fun rememberHeroParts(): HeroParts? {
    val table = rememberIllustration(TABLE_FILE)
    val batteryShadow = rememberIllustration(BATTERY_SHADOW_FILE)
    val board = rememberIllustration(BOARD_FILE)
    val led = rememberIllustration(LED_FILE)
    val resistor = rememberIllustration(RESISTOR_FILE)
    val battery = rememberIllustration(BATTERY_FILE)
    return HeroParts(
        table = table ?: return null,
        batteryShadow = batteryShadow ?: return null,
        board = board ?: return null,
        led = led ?: return null,
        resistor = resistor ?: return null,
        battery = battery ?: return null,
    )
}

/**
 * The animated Electronics hero. It plays once it is on screen and the window has focus, then loops
 * the wiring lesson; with reduced motion it shows the finished circuit, still.
 */
@Composable
fun ElectronicsHero(modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.artwork_hero_description)
    val picture = rememberIllustration(SCENE_FILE)
    val parts = rememberHeroParts()
    val ready = picture != null && parts != null
    val playback = rememberPlayback()
    val clock = remember { Animatable(0f) }
    LaunchedEffect(ready, playback.canPlay, Motion.reduced) {
        if (Motion.reduced) {
            clock.snapTo(Timeline.STILL.toClock())
            return@LaunchedEffect
        }
        if (!ready || !playback.canPlay) return@LaunchedEffect
        while (true) {
            if (clock.time >= Timeline.LOOP_END) clock.snapTo(Timeline.LOOP_START.toClock())
            val remaining = Timeline.LOOP_END - clock.time
            clock.animateTo(Timeline.LOOP_END.toClock(), tweenOver(remaining, LinearEasing))
        }
    }
    val atlas = rememberIllustration("puff-poses.png")
    val moment =
        rememberPuffMoment(
            anchorKey = "hero-led",
            durationMillis = 4400,
            eligible = ready && atlas != null && playback.canPlay,
            awaitCue = {
                val cue =
                    Timeline.LOOP.start + Timeline.LOOP.wiresFrom + Timeline.LED_LIGHTS.begin -
                        PUFF_LEADS_LED
                snapshotFlow { clock.time }.first { it in cue..(cue + PUFF_CUE_WINDOW) }
                true
            },
        )
    Box(modifier.then(playback.tracker).then(moment.tracker)) {
        if (picture == null) return@Box
        Canvas(Modifier.matchParentSize().semantics { contentDescription = description }) {
            val frame = fitCentered(Hero.SIZE)
            if (frame.isEmpty) return@Canvas
            val fit = frame.width / Hero.SIZE.width
            val time = if (Motion.reduced || !ready) Timeline.STILL else clock.time
            translate(frame.left, frame.top) {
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
        if (moment.canPlay && moment.phase.value >= 0f) {
            HeroPuff(moment.phase.value, Modifier.matchParentSize())
        }
    }
}

@Composable
private fun HeroPuff(phase: Float, modifier: Modifier) {
    var target by remember { mutableStateOf<Offset?>(null) }
    BoxWithConstraints(
        modifier.onGloballyPositioned { coordinates ->
            val w = coordinates.size.width.toFloat()
            val h = coordinates.size.height.toFloat()
            val fit = minOf(w / Hero.SIZE.width, h / Hero.SIZE.height)
            target =
                coordinates.positionInRoot() +
                    Offset((w - Hero.SIZE.width * fit) / 2f, (h - Hero.SIZE.height * fit) / 2f) +
                    Hero.HALO_CENTER * fit
        }
    ) {
        val fit = minOf(maxWidth.value / Hero.SIZE.width, maxHeight.value / Hero.SIZE.height)
        val frameW = (Hero.SIZE.width * fit).dp
        val frameH = (Hero.SIZE.height * fit).dp
        val sprite = (frameW * .145f).coerceIn(22.dp, 52.dp)
        val entry = smoothstep(phase / .22f)
        val exit = smoothstep((phase - .77f) / .23f)
        val surprise =
            if (phase in 0.37f..0.56f) sin(((phase - .37f) / .19f) * PI).toFloat().coerceAtLeast(0f)
            else 0f
        val left =
            ((maxWidth - frameW) / 2 + frameW * (.015f + .10f * entry - .10f * exit)).coerceIn(
                0.dp,
                (maxWidth - sprite).coerceAtLeast(0.dp),
            )
        val top =
            ((maxHeight - frameH) / 2 + frameH * .53f - 9.dp * surprise).coerceIn(
                0.dp,
                (maxHeight - sprite).coerceAtLeast(0.dp),
            )
        val pose =
            when {
                phase in 0.37f..0.57f -> PuffPose.Concern
                phase > .57f -> PuffPose.Cheer
                else -> PuffPose.Calm
            }
        CompositionLocalProvider(LocalPuffTarget provides { target }) {
            PuffSprite(
                pose,
                Modifier.align(Alignment.TopStart)
                    .offset {
                        IntOffset(left.roundToPx(), top.roundToPx())
                    }
                    .size(sprite)
                    .graphicsLayer {
                        alpha = smoothstep(phase / .10f) * (1f - smoothstep((phase - .87f) / .13f))
                        rotationZ = -9f * surprise + 4f * entry * (1f - exit)
                        transformOrigin = TransformOrigin(.5f, .85f)
                    },
            )
        }
    }
}

/**
 * The parts drop into place one by one, each bringing its own shadow on the table, then the
 * finished picture, which the layers add up to, takes over from them.
 */
private fun DrawScope.drawAssembly(
    time: Duration,
    parts: HeroParts,
    picture: ImageBitmap,
) {
    val board = Timeline.BOARD_DROPS.at(time)
    val led = Timeline.LED_DROPS.at(time)
    val resistor = Timeline.RESISTOR_DROPS.at(time)
    val battery = Timeline.BATTERY_SLIDES.at(time)
    drawImage(parts.table, alpha = board)
    if (battery > 0f) {
        val slid = Hero.BATTERY_SLIDE * (1f - battery)
        drawImage(parts.batteryShadow, topLeft = slid, alpha = battery)
        drawImage(parts.battery, topLeft = slid, alpha = battery)
    }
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
 * The hero's clock: an [Animatable] needs a Float, so it counts milliseconds, and [time] reads it
 * as a [Duration] for the [Timeline]. Milliseconds, not seconds: every moment on the timeline is a
 * whole number of them, which a Float holds exactly, so the clock reaches [Timeline.LOOP_END]
 * exactly (20.8 seconds as a Float is a little short of it, and the loop would never restart).
 */
private val Animatable<Float, AnimationVector1D>.time: Duration
    get() = value.toDouble().milliseconds

private fun Duration.toClock(): Float = toDouble(DurationUnit.MILLISECONDS).toFloat()

/**
 * The lesson, the same as lab 2's. A breadboard only connects the holes of one short strip. The
 * purple lead from battery minus goes into the resistor's strip. The orange lead from battery plus
 * first lands one strip off, an empty one, so the LED stays dark; then it is lifted and moved into
 * the LED's strip, which closes the circuit and lights it. Then both leads come out and it repeats.
 * The leads fade in as they start to move, as the parts before them did.
 */
private fun DrawScope.drawWiring(time: Duration) {
    val pass = if (time >= Timeline.LOOP.start) Timeline.LOOP else Timeline.FIRST_PASS
    val elapsed = time - pass.start
    val wireTime = elapsed - pass.wiresFrom
    val reset = pass.reset.at(elapsed)
    val lightOff = pass.lightOff.at(elapsed)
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
    withAlpha(Timeline.LEADS_APPEAR.at(time)) {
        HeroLead.Orange.draw(this, orangeTip)
        HeroLead.Purple.draw(this, purpleTip)
    }
}

/**
 * Draws [content] faded to [alpha] as one layer, so where a lead's cable, shine and plug overlap
 * they fade together instead of showing through each other.
 */
private fun DrawScope.withAlpha(
    alpha: Float,
    content: DrawScope.() -> Unit,
) {
    if (alpha >= 1f) return content()
    if (alpha <= 0f) return
    val faded = Paint().also { paint -> paint.alpha = alpha }
    drawIntoCanvas { canvas ->
        canvas.withSaveLayer(Rect(Offset.Zero, Hero.SIZE), faded) { content() }
    }
}

/** The LED's halo and its lit glass, at [light] from 0 to 1. */
private fun DrawScope.drawLedLight(light: Float) {
    drawLedHalo(Hero.HALO_CENTER, Hero.HALO_RADIUS, light)
    clipPath(Path().apply { addOval(Hero.LED_GLASS) }) {
        drawGlow(
            Hero.CORE_CENTER,
            Hero.CORE_RADIUS,
            listOf(
                LED_CORE.copy(alpha = light),
                Ink.glow.copy(alpha = LED_CORE_EDGE_STRENGTH * light),
            ),
        )
    }
}

/**
 * One pass of the wiring lesson. Times are measured from [start]: the leads begin to move at
 * [wiresFrom], the LED goes out during [lightOff] and the leads come out during [reset].
 */
private class WiringPass(
    val start: Duration,
    val wiresFrom: Duration,
    val lightOff: Span,
    val reset: Span,
)

/** When things happen. */
private object Timeline {
    /** The parts have assembled and the wiring begins. */
    val ASSEMBLED = 2.2.seconds
    /** A moment with the circuit finished and the LED off, shown still when motion is reduced. */
    val STILL = 8.seconds
    /** The span that loops for ever after the first pass. */
    val LOOP_START = 11.2.seconds
    val LOOP_END = 20.8.seconds

    // Assembly, from the start.
    val BOARD_DROPS = Span(Duration.ZERO, 0.8.seconds)
    val LED_DROPS = Span(0.75.seconds, 1.48.seconds)
    val RESISTOR_DROPS = Span(0.92.seconds, 1.6.seconds)
    val BATTERY_SLIDES = Span(1.6.seconds, ASSEMBLED)
    val PICTURE_FADES_IN = Span(2.05.seconds, ASSEMBLED)

    // Wiring, from when the leads begin to move (see [WiringPass]).
    val PURPLE_PLUGS_IN = Span(Duration.ZERO, 1.2.seconds)
    val ORANGE_PLUGS_IN = Span(1.3.seconds, 2.5.seconds)
    val ORANGE_HOPS = Span(3.5.seconds, 4.3.seconds)
    val LED_LIGHTS = Span(4.3.seconds, 4.9.seconds)

    /**
     * The leads fade in once the parts have assembled, overlapping the start of their motion (which
     * eases in) so they arrive as softly as the parts did instead of popping in.
     */
    val LEADS_APPEAR = Span(ASSEMBLED, ASSEMBLED + 0.8.seconds)

    /** The first pass: the leads move once the parts have assembled. */
    val FIRST_PASS =
        WiringPass(
            start = Duration.ZERO,
            wiresFrom = ASSEMBLED,
            lightOff = Span(10.seconds, 10.25.seconds),
            reset = Span(10.25.seconds, LOOP_START),
        )

    /** Every later loop: the leads move a moment after the reset. */
    val LOOP =
        WiringPass(
            start = LOOP_START,
            wiresFrom = 0.35.seconds,
            lightOff = Span(8.05.seconds, 8.3.seconds),
            reset = Span(8.3.seconds, 9.35.seconds),
        )
}

/** Places in the picture, in its own pixels. */
private object Hero {
    val SIZE = Size(1152f, 768f)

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
}

// The finished scene and the parts' layers, inside files/illustrations. The table's two layers are
// made from the scene by tools/make_hero_table.py.
private const val SCENE_FILE = "electronics-hero/scene.webp"
private const val TABLE_FILE = "electronics-hero/table.webp"
private const val BATTERY_SHADOW_FILE = "electronics-hero/battery-shadow.webp"
private const val BOARD_FILE = "electronics-hero/board.webp"
private const val LED_FILE = "electronics-hero/led.webp"
private const val RESISTOR_FILE = "electronics-hero/resistor.webp"
private const val BATTERY_FILE = "electronics-hero/battery.webp"

/** How strong the warm edge round the LED's lit core is, against the core itself. */
private const val LED_CORE_EDGE_STRENGTH = .6f

// The illustration's own colour: the LED's lit core.
private val LED_CORE = Color(0xFFFFFFE8)

/** How long before the LED lights in the wiring loop Puff-Puff arrives to watch it. */
private val PUFF_LEADS_LED = 1.6.seconds

/** How late in the loop Puff-Puff can still start, so a missed frame doesn't skip the cue. */
private val PUFF_CUE_WINDOW = 220.milliseconds
