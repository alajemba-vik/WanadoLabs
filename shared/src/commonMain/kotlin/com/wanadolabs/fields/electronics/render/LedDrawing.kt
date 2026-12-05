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
import kotlin.math.max
import kotlin.math.min

/*
 * LEDs and RGB LEDs: the epoxy dome, legs and the glow they cast.
 */

/**
 * The LED is drawn from a slight angle, as it looks standing in a breadboard: the dome sits above
 * the two holes and two legs run down into them. The longer leg is the anode (+) and has the usual
 * bend; the rim has a flat edge on the cathode (−) side. The legs follow the pins, so flipping the
 * part swaps them.
 */
internal fun ledDome(anode: Offset, cathode: Offset, s: Float, inTray: Boolean): Offset =
    mid(anode, cathode) + domeLift(s, inTray)

/** How far the dome sits above the middle of the legs: half as far in the tray. */
private fun domeLift(s: Float, inTray: Boolean) =
    Offset(0f, (if (inTray) -Cal.LED_LIFT / 2 else -Cal.LED_LIFT).toFloat() * s)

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
    val anode = anodePin + shift
    val cathode = cathodePin + shift
    val dead = part.flag(PartKey.DEAD)
    val base = if (dead) Color(0xFF4A302A) else ledColor(LedColor.of(part.texts[PartKey.COLOR]))
    val r = Cal.LED_R.toFloat() * s
    val c = ledDome(anodePin, cathodePin, s, inTray) + shift
    val side = if (cathode.x >= anode.x) 1f else -1f // which way the cathode (flat side) faces
    val rimY = c.y + r * 0.55f

    // Legs. The anode is the longer leg, so once it is pushed into the board it carries a bend.
    if (!inTray) {
        seat(anode, s)
        seat(cathode, s)
    }
    val knee = Offset(anode.x - side * 0.9f * s, (rimY + anode.y) / 2f)
    leg(
        Path().apply {
            moveTo(c.x - side * r * 0.42f, rimY)
            lineTo(knee.x, knee.y)
            lineTo(anode.x, anode.y)
        },
        s,
    )
    leg(Offset(c.x + side * r * 0.42f, rimY), cathode, s)

    val lit = if (dead || inTray) 0f else fact(ctx, Facts.brightness(part.id)).coerceIn(0f, 1f)
    ledEpoxy(c, r, s, base, side, lit, frame = true, dead = dead)

    // A small + beside the long leg once the bench is large enough to read it.
    if (!inTray && s > 3.2f)
        benchText(ctx, "+", Offset(knee.x - side * 1.3f * s, knee.y), 2.2f * s, RAIL_RED)
}

/**
 * An LED's epoxy body seen from slightly above: the flange with its flat on the cathode side, the
 * cylinder and the round top, lit from the upper left. In a clear LED the lead frame shows through:
 * the small post on the anode side and the larger anvil cup that holds the chip on the cathode
 * side, the same cue people use to tell the legs apart on a real one. [lit] (0 to 1) brightens the
 * whole body.
 */
internal fun DrawScope.ledEpoxy(
    c: Offset,
    r: Float,
    s: Float,
    base: Color,
    side: Float,
    lit: Float,
    frame: Boolean,
    dead: Boolean = false,
) {
    val rimY = c.y + r * 0.55f
    // A lit LED stays saturated; only the chip goes white-hot and the epoxy brightens a little.
    val col = lerp(base, base.tint(0.22f), lit)
    softShadowOval(Offset(c.x, rimY), r * 1.05f, r * 0.42f, 1.6f, s)
    // Flange, with its flat edge cut on the cathode side.
    val rimW = r * 2.2f
    val rimH = r * 0.62f
    val flat = c.x + side * r * 0.86f
    clipRect(left = if (side > 0) -1e5f else flat, right = if (side > 0) flat else 1e5f) {
        drawOval(
            Brush.horizontalGradient(
                listOf(col.shade(.15f), col.shade(.38f), col.shade(.55f)),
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
    val bw = r * 1.7f
    val top = c.y - r * 0.35f
    val body =
        Path().apply {
            addRect(Rect(c.x - bw / 2, top, c.x + bw / 2, rimY))
            addOval(Rect(Offset(c.x, top), bw / 2))
        }
    val fill =
        Brush.horizontalGradient(
            listOf(col.tint(.30f), col.tint(.10f), col, col.shade(.32f)),
            c.x - bw / 2,
            c.x + bw / 2,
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
            top - bw / 2,
            rimY,
        ),
    )
    if (frame) {
        val frameCol = col.shade(.62f).copy(alpha = .50f)
        // Anvil (cathode): the wide cup with the chip on top.
        val ax = c.x + side * bw * .17f
        val aw = bw * .30f
        val anvil =
            Path().apply {
                moveTo(ax - aw * .30f, rimY - .1f * s)
                lineTo(ax + aw * .30f, rimY - .1f * s)
                lineTo(ax + aw * .55f, c.y - r * .05f)
                lineTo(ax - aw * .55f, c.y - r * .05f)
                close()
            }
        drawPath(anvil, frameCol)
        // Post (anode): a thin strip, with the hair-fine bond wire across to the chip.
        val px = c.x - side * bw * .21f
        drawLine(
            frameCol,
            Offset(px, rimY - .1f * s),
            Offset(px, c.y + r * .10f),
            .38f * s,
            StrokeCap.Round,
        )
        drawLine(
            frameCol.copy(alpha = .35f),
            Offset(px, c.y + r * .10f),
            Offset(ax, c.y - r * .05f),
            .14f * s,
        )
        if (lit > 0.02f) {
            val chip = Offset(ax, c.y - r * .08f)
            drawCircle(
                Brush.radialGradient(
                    listOf(
                        Color.White.copy(alpha = lit),
                        col.tint(.35f).copy(alpha = .75f * lit),
                        col.copy(alpha = .0f),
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
        col.shade(.10f).copy(alpha = .55f),
        Offset(c.x - bw / 2, rimY - rimH * 0.30f),
        Size(bw, rimH * 0.46f),
    )
    // Reflections: a long one down the lit side and a small sharp one on the dome.
    drawOval(
        Color.White.copy(alpha = if (dead) .08f else .42f),
        Offset(c.x - bw * .38f, top - bw * .30f),
        Size(bw * .20f, bw * .78f),
    )
    drawCircle(
        Color.White.copy(alpha = if (dead) .10f else .75f),
        bw * .07f,
        Offset(c.x - bw * .16f, top - bw * .30f),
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
    val at = Pin.RGB.map { (pins[it] ?: return) + shift }
    val mid =
        Offset(
            at.sumOf { it.x.toDouble() }.toFloat() / 4,
            at.sumOf { it.y.toDouble() }.toFloat() / 4,
        )
    val r = Cal.LED_R.toFloat() * s * 1.12f
    val c = mid + domeLift(s, inTray)
    val rimY = c.y + r * 0.55f
    val bw = r * 1.7f
    if (!inTray) at.forEach { seat(it, s) }
    at.forEachIndexed { i, foot ->
        val topX = c.x + (i - 1.5f) * bw * .22f
        if (Pin.RGB[i] == Pin.CATHODE) {
            val knee = Offset(foot.x - .9f * s, (rimY + foot.y) / 2f)
            leg(
                Path().apply {
                    moveTo(topX, rimY)
                    lineTo(knee.x, knee.y)
                    lineTo(foot.x, foot.y)
                },
                s,
            )
        } else leg(Offset(topX, rimY), foot, s)
    }
    val (red, green, blue) = rgbBrightness(ctx, part)
    val lit = if (inTray) 0f else max(red, max(green, blue)).coerceIn(0f, 1f)
    val milky = Color(0xFFE9ECEF)
    val base =
        if (lit > 0.01f) lerp(milky, mix(red, green * 0.9f, blue), (lit * 0.8f).coerceIn(0f, 0.8f))
        else milky
    ledEpoxy(c, r, s, base, 1f, lit * .4f, frame = false)
}

/** The brightness of an RGB LED's red, green and blue channels, as the solver reported them. */
internal fun rgbBrightness(ctx: RenderCtx, part: Part): List<Float> =
    Pin.RGB_CHANNELS.map { fact(ctx, Facts.brightness(Facts.channel(part.id, it))) }

/** The light a lit LED throws: a hot core added over the scene and a soft coloured spill. */
internal fun DrawScope.glow(c: Offset, brightness: Float, color: Color, s: Float) {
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
