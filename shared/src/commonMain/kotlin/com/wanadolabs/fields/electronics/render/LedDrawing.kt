package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.ElectronicsFacts as Facts
import com.wanadolabs.fields.electronics.LedColor
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadowOval
import com.wanadolabs.ui.bench.tint
import kotlin.math.min
import kotlin.math.sqrt

/*
 * LEDs and RGB LEDs: the epoxy dome, legs and the glow they cast.
 */

/**
 * The LED is drawn from a slight angle, as it looks standing in a breadboard: the dome sits above
 * the two holes and two legs run down into them. The longer leg is the anode (+) and has the usual
 * bend; the rim has a flat edge on the cathode (−) side. The legs follow the pins, so flipping the
 * part swaps them.
 */
internal fun ledDome(
    anode: Offset,
    cathode: Offset,
    s: Float,
    inTray: Boolean,
): Offset = mid(anode, cathode) + domeLift(s, inTray)

/** How far the dome sits above the middle of the legs: half as far in the tray. */
private fun domeLift(s: Float, inTray: Boolean) =
    Offset(0f, (if (inTray) -Cal.LED_LIFT / 2 else -Cal.LED_LIFT).toFloat() * s)

/** How much further an LED's long leg reaches in the tray, where its legs hang loose. */
private fun longLeg(s: Float, inTray: Boolean) =
    if (inTray) Offset(0f, LONG_LEG_EXTRA * s) else Offset.Zero

/** The long leg's extra length, in millimetres: on a real 5 mm LED it is about 1.5 mm longer. */
private const val LONG_LEG_EXTRA = 1.5f

/** In the tray the whole part is centred on its tile; on the bench the legs end in the holes. */
private fun trayShift(s: Float, inTray: Boolean) =
    if (inTray) Offset(0f, (Cal.LED_LIFT / 2).toFloat() * s) else Offset.Zero

internal fun DrawScope.drawLed(
    part: Part,
    anodePin: Offset,
    cathodePin: Offset,
    s: Float,
    ctx: RenderCtx,
    inTray: Boolean,
) {
    val shift = trayShift(s, inTray)
    // Loose in the tray, the long leg shows its extra length; on the board it carries a bend.
    val anode = anodePin + shift + longLeg(s, inTray)
    val cathode = cathodePin + shift
    val dead = part.flag(PartKey.DEAD)
    val base = if (dead) Color(0xFF4A302A) else ledColor(LedColor.of(part.texts[PartKey.COLOR]))
    val r = Cal.LED_RADIUS.toFloat() * s
    val c = ledDome(anodePin, cathodePin, s, inTray) + shift
    val side = if (cathode.x >= anode.x) 1f else -1f // which way the cathode (flat side) faces
    val rimY = c.y + r * 0.55f

    // Legs. The anode is the longer leg, so once it is pushed into the board it carries a bend.
    if (!inTray) {
        seat(anode, s)
        seat(cathode, s)
    }
    val knee = bentLeg(Offset(c.x - side * r * 0.42f, rimY), anode, side, s)
    leg(Offset(c.x + side * r * 0.42f, rimY), cathode, s)

    val lit =
        if (dead || inTray) 0f
        else seenBrightness(fact(ctx, Facts.brightness(part.id))).coerceIn(0f, 1f)
    ledEpoxy(c, r, s, base, side, lit, showLeadFrame = true, dead = dead)
    if (dead && !inTray) scorch(c, r, s)

    // A small + beside the long leg once the bench is large enough to read it.
    if (!inTray && s > READABLE_PRINT_SCALE)
        benchText(ctx, "+", Offset(knee.x - side * 1.3f * s, knee.y), 2.2f * s, RAIL_RED)
}

/**
 * How bright a lit LED looks: the eye reads a dim LED as brighter than its share of the current, so
 * the drawing follows the square root of the solver's [brightness]. A barely glowing LED (under 1
 * mA) still shows a glow, as Puff-Puff says it does.
 */
internal fun seenBrightness(brightness: Float): Float =
    if (brightness <= 0f) 0f else sqrt(brightness)

/**
 * A burned-out LED: a black, charred chip, a crack across the dome and a smudge of soot at its top,
 * so it reads as broken rather than off.
 */
private fun DrawScope.scorch(c: Offset, r: Float, s: Float) {
    val soot = Color(0xFF1A1210)
    drawCircle(
        Brush.radialGradient(
            listOf(soot.copy(alpha = .85f), soot.copy(alpha = .35f), Color.Transparent),
            c,
            r * .7f,
        ),
        r * .7f,
        c,
    )
    val crack =
        Path().apply {
            moveTo(c.x - r * .55f, c.y - r * .55f)
            lineTo(c.x - r * .15f, c.y - r * .15f)
            lineTo(c.x - r * .30f, c.y + r * .10f)
            lineTo(c.x + r * .20f, c.y + r * .40f)
        }
    drawPath(
        crack,
        Color.Black.copy(alpha = .75f),
        style = Stroke(.35f * s, cap = StrokeCap.Round),
    )
    drawPath(
        crack,
        Color.White.copy(alpha = .30f),
        style = Stroke(.12f * s, cap = StrokeCap.Round),
    )
}

/**
 * An LED's epoxy body seen from slightly above: the flange with its flat on the cathode side, the
 * cylinder and the round top, lit from the upper left. In a clear LED ([showLeadFrame]) the lead
 * frame shows through: the small post on the anode side and the larger anvil cup that holds the
 * chip on the cathode side, the same cue people use to tell the legs apart on a real one. [lit] (0
 * to 1) brightens the whole body; a [dead] one loses its shine.
 */
internal fun DrawScope.ledEpoxy(
    c: Offset,
    r: Float,
    s: Float,
    base: Color,
    side: Float,
    lit: Float,
    showLeadFrame: Boolean,
    dead: Boolean = false,
) {
    val rimY = c.y + r * 0.55f
    // A lit LED stays saturated; only the chip goes white-hot and the epoxy brightens a little.
    val epoxy = lerp(base, base.tint(0.22f), lit)
    softShadowOval(Offset(c.x, rimY), r * 1.05f, r * 0.42f, 1.6f, s)
    // Flange, with its flat edge cut on the cathode side.
    val rimW = r * 2.2f
    val rimH = r * 0.62f
    val flat = c.x + side * r * 0.86f
    clipRect(left = if (side > 0) -1e5f else flat, right = if (side > 0) flat else 1e5f) {
        drawOval(
            Brush.horizontalGradient(
                listOf(epoxy.shade(.15f), epoxy.shade(.38f), epoxy.shade(.55f)),
                c.x - rimW / 2,
                c.x + rimW / 2,
            ),
            Offset(c.x - rimW / 2, rimY - rimH / 2),
            Size(rimW, rimH),
        )
    }
    drawLine(
        Color.Black.copy(alpha = 0.40f),
        Offset(flat, rimY - rimH * 0.42f),
        Offset(flat, rimY + rimH * 0.42f),
        0.3f * s,
    )
    // Cylinder and dome.
    val bodyWidth = r * 1.7f
    val top = c.y - r * 0.35f
    val body =
        Path().apply {
            addRect(Rect(c.x - bodyWidth / 2, top, c.x + bodyWidth / 2, rimY))
            addOval(Rect(Offset(c.x, top), bodyWidth / 2))
        }
    val fill =
        Brush.horizontalGradient(
            listOf(epoxy.tint(.30f), epoxy.tint(.10f), epoxy, epoxy.shade(.32f)),
            c.x - bodyWidth / 2,
            c.x + bodyWidth / 2,
        )
    drawPath(body, fill)
    drawPath(
        body,
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = .16f),
                Color.Transparent,
                Color.Black.copy(alpha = .12f),
            ),
            top - bodyWidth / 2,
            rimY,
        ),
    )
    if (showLeadFrame) {
        val frameColor = epoxy.shade(.62f).copy(alpha = .50f)
        // Anvil (cathode): the wide cup with the chip on top.
        val anvilX = c.x + side * bodyWidth * .17f
        val anvilWidth = bodyWidth * .30f
        val anvil =
            Path().apply {
                moveTo(anvilX - anvilWidth * .30f, rimY - .1f * s)
                lineTo(anvilX + anvilWidth * .30f, rimY - .1f * s)
                lineTo(anvilX + anvilWidth * .55f, c.y - r * .05f)
                lineTo(anvilX - anvilWidth * .55f, c.y - r * .05f)
                close()
            }
        drawPath(anvil, frameColor)
        // Post (anode): a thin strip, with the hair-fine bond wire across to the chip.
        val postX = c.x - side * bodyWidth * .21f
        drawLine(
            frameColor,
            Offset(postX, rimY - .1f * s),
            Offset(postX, c.y + r * .10f),
            .38f * s,
            StrokeCap.Round,
        )
        drawLine(
            frameColor.copy(alpha = .35f),
            Offset(postX, c.y + r * .10f),
            Offset(anvilX, c.y - r * .05f),
            .14f * s,
        )
        if (lit > 0.02f) {
            val chip = Offset(anvilX, c.y - r * .08f)
            drawCircle(
                Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = lit),
                        epoxy.tint(.35f).copy(alpha = .75f * lit),
                        epoxy.copy(alpha = .0f),
                    ),
                    chip,
                    r * .75f,
                ),
                r * .75f,
                chip,
            )
        }
    }
    drawOval(
        epoxy.shade(.10f).copy(alpha = .55f),
        Offset(c.x - bodyWidth / 2, rimY - rimH * 0.30f),
        Size(bodyWidth, rimH * 0.46f),
    )
    // Reflections: a long one down the lit side and a small sharp one on the dome.
    drawOval(
        Color.White.copy(alpha = if (dead) .08f else .42f),
        Offset(c.x - bodyWidth * .38f, top - bodyWidth * .30f),
        Size(bodyWidth * .20f, bodyWidth * .78f),
    )
    drawCircle(
        Color.White.copy(alpha = if (dead) .10f else .75f),
        bodyWidth * .07f,
        Offset(c.x - bodyWidth * .16f, top - bodyWidth * .30f),
    )
}

/**
 * A common-cathode RGB LED: a milky, diffused dome on four legs, the longest (bent) one the shared
 * cathode.
 */
internal fun DrawScope.drawRgb(
    part: Part,
    pins: Map<String, Offset>,
    s: Float,
    ctx: RenderCtx,
    inTray: Boolean,
) {
    val shift = trayShift(s, inTray)
    val feet = Pin.RGB.map { (pins[it] ?: return) + shift }
    val r = Cal.LED_RADIUS.toFloat() * s * 1.12f
    val c = center(feet) + domeLift(s, inTray)
    val rimY = c.y + r * 0.55f
    val bodyWidth = r * 1.7f
    if (!inTray) feet.forEach { seat(it, s) }
    feet.forEachIndexed { i, foot ->
        val top = Offset(c.x + (i - 1.5f) * bodyWidth * .22f, rimY)
        if (Pin.RGB[i] == Pin.CATHODE) bentLeg(top, foot + longLeg(s, inTray), side = 1f, s)
        else leg(top, foot, s)
    }
    val (red, green, blue) = rgbBrightness(ctx, part)
    val lit = if (inTray) 0f else maxOf(red, green, blue).coerceIn(0f, 1f)
    val milky = Color(0xFFE9ECEF) // diffused epoxy, unlit
    // The eye reads a dim LED as brighter than its share of full current, so the tint follows the
    // square root: a 2 mA mix already shows its colour. At most 85% colour, so the dome stays
    // milky.
    val base =
        if (lit > 0.01f) lerp(milky, rgbLight(red, green, blue), sqrt(lit) * 0.85f) else milky
    ledEpoxy(c, r, s, base, 1f, lit * .4f, showLeadFrame = false)
}

/** The brightness of an RGB LED's red, green and blue channels, as the solver reported them. */
internal fun rgbBrightness(ctx: RenderCtx, part: Part): List<Float> =
    Pin.RGB_CHANNELS.map { fact(ctx, Facts.brightness(Facts.channel(part.id, it))) }

/** The light a lit LED throws: a hot core added over the scene and a soft coloured spill. */
internal fun DrawScope.glow(
    c: Offset,
    brightness: Float,
    color: Color,
    s: Float,
) {
    if (brightness <= 0.01f) return
    val radius = (2f + 6f * brightness) * s
    drawCircle(
        Brush.radialGradient(
            listOf(
                Color.White.copy(alpha = min(.55f, brightness * 0.45f)),
                color.copy(alpha = min(0.7f, brightness * 0.55f)),
                color.copy(alpha = 0f),
            ),
            c,
            radius,
        ),
        radius,
        c,
        blendMode = BlendMode.Plus,
    )
    val spill = (5f + 10f * brightness) * s
    drawCircle(
        Brush.radialGradient(
            listOf(color.copy(alpha = min(0.4f, brightness * 0.3f)), color.copy(alpha = 0f)),
            c,
            spill,
        ),
        spill,
        c,
    )
}
