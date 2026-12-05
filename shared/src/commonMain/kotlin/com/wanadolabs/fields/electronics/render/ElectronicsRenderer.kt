package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.str
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.RectMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.sim.Breadboard
import com.wanadolabs.fields.electronics.sim.Nets
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.utils.ohmsLabel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.serialization.json.JsonElement

/**
 * Draws the breadboard, the electronic parts and their effects. All sizes come in as pixels per
 * millimetre.
 */
object ElectronicsRenderer : FieldRenderer {
    override val workspaceBounds = RectMm(0.0, 0.0, Breadboard.WIDTH, Breadboard.HEIGHT)

    /** With the multimeter out, every step's framing keeps its display (and dial) in view. */
    override fun keepInView(scene: Scene): RectMm? =
        if (scene.parts.any { it.type == "meter" && !it.inTray })
            RectMm(
                Cal.METER_LCD.x,
                Cal.METER_LCD.y,
                Cal.METER_LCD.w,
                Cal.METER_DIAL.y - Cal.METER_LCD.y,
            )
        else null

    override val cardRect = Cal.CARD
    override val chipPos = Cal.CHIP

    // A jumper is a lead resting on the board. Its insulated curve must pass behind LEDs, resistors
    // and controls even when it was added to the scene after them. The connector also contains its
    // two trailing battery leads. The multimeter sits beside the board and its probes share that
    // layer.
    override fun partRenderLayer(part: Part): Int =
        when (part.type) {
            "jumper",
            "connector",
            "meter" -> 0
            else -> 1
        }

    // ---------------------------------------------------------------- helpers

    override fun DrawScope.drawWorkspace(cam: Camera, scene: Scene, ctx: RenderCtx) {
        val s = cam.scale
        drawBattery(cam, ctx, s)
        drawBoard(cam, ctx, s)
    }

    override fun DrawScope.drawConnections(cam: Camera, scene: Scene, ctx: RenderCtx) {
        val s = cam.scale
        val nets = Nets.build(scene)
        val live = nets.find("BAT+")
        val w = 1.5f * s
        fun strip(a: String, b: String, group: String) {
            val color = if (nets.find(group) == live) Ink.pop else Ink.brand
            drawLine(
                color.copy(alpha = 0.55f),
                cam.toPx(Breadboard.pos(a)!!),
                cam.toPx(Breadboard.pos(b)!!),
                w,
                StrokeCap.Round,
            )
        }
        for (r in Breadboard.RAILS) strip("$r:2", "$r:30", r)
        for (c in 1..Breadboard.COLUMNS) {
            strip("A:$c", "E:$c", "U$c")
            strip("F:$c", "J:$c", "L$c")
        }
    }

    // ---------------------------------------------------------------- parts

    override fun DrawScope.drawPart(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        cam: Camera?,
        ctx: RenderCtx,
    ) {
        when (part.type) {
            "jumper" -> drawJumper(part, pins, s, cam)
            "connector" -> drawConnector(part, pins, s, cam)
            "resistor" -> drawResistor(part, pins, s, cam, ctx)
            "led" -> {
                val a = pins["anode"] ?: return
                val k = pins["cathode"] ?: return
                drawLed(part, a, k, s, ctx, inTray = cam == null || part.loose())
            }
            "rgb" -> drawRgb(part, pins, s, ctx, inTray = cam == null || part.loose())
            "switch" -> drawSwitch(part, pins, s, cam)
            "button" -> drawButton(part, pins, s, cam)
            "pot" -> drawPot(part, pins, s, cam)
            "meter" -> if (cam != null) drawMeter(part, pins, s, cam, ctx)
        }
    }

    override fun DrawScope.drawEffects(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        ctx: RenderCtx,
    ) {
        if (part.inTray || part.loose()) return
        when (part.type) {
            "led" -> {
                val a = pins["anode"] ?: return
                val k = pins["cathode"] ?: return
                var b = fact(ctx, part.id + ".brightness")
                if (ctx.facts[part.id + ".status"] == "BURNING")
                    b *= 1f + 0.5f * sin(ctx.timeSec * 36f)
                glow(
                    ledDome(a, k, s, inTray = false),
                    b,
                    LED_COLORS[part.str["color"]] ?: LED_COLORS.getValue("red"),
                    s,
                )
            }
            "rgb" -> {
                val r = fact(ctx, part.id + ".red.brightness")
                val g = fact(ctx, part.id + ".green.brightness")
                val bl = fact(ctx, part.id + ".blue.brightness")
                glow(center(pins), max(r, max(g, bl)), mix(r, g * 0.9f, bl), s)
            }
        }
    }

    override fun cardTargets(card: JsonElement, rect: Rect): List<Pair<String, Rect>> =
        if (card["type"].str() == "diagram") cells(card, rect) else emptyList()

    override fun DrawScope.drawCard(
        card: JsonElement,
        rect: Rect,
        highlight: String,
        ctx: RenderCtx,
    ) = drawReferenceCard(card, rect, highlight, ctx)

    override fun DrawScope.drawChip(spec: String, center: Offset, radius: Float, ctx: RenderCtx) {
        val v = spec.split(',').mapNotNull { it.trim().toFloatOrNull() }
        if (v.size != 3) return
        drawCircle(
            Color.Black.copy(alpha = 0.3f),
            radius * 1.25f,
            center + Offset(radius * 0.1f, radius * 0.18f),
        )
        drawCircle(Ink.paper, radius * 1.25f, center)
        drawCircle(mix(v[0], v[1] * 0.9f, v[2]), radius, center)
        label(ctx, "TARGET", center + Offset(0f, radius * 1.9f), radius * 0.55f, Ink.paper)
    }

    // ---------------------------------------------------------------- layout

    override fun naturalPins(part: Part): Map<String, PointMm> {
        fun row(names: List<String>, step: Double): Map<String, PointMm> {
            val start = -step * (names.size - 1) / 2
            return names.mapIndexed { i, n -> n to PointMm(start + i * step, 0.0) }.toMap()
        }
        return when (part.type) {
            "resistor" -> row(listOf("a", "b"), 12.7)
            "led" ->
                row(
                    if (part.flag("flip")) listOf("cathode", "anode")
                    else listOf("anode", "cathode"),
                    2.54,
                )
            "switch",
            "pot" ->
                row(listOf("p1", "p2", "p3"), 2.54).let { m ->
                    if (part.type == "pot") m.mapValues { PointMm(it.value.x, 3.2) } else m
                }
            "rgb" -> row(listOf("red", "cathode", "green", "blue"), 2.54)
            "button" ->
                mapOf(
                    "a1" to PointMm(-2.54, -3.81),
                    "a2" to PointMm(-2.54, 3.81),
                    "b1" to PointMm(2.54, -3.81),
                    "b2" to PointMm(2.54, 3.81),
                )
            "jumper" -> row(listOf("a", "b"), 13.0)
            "connector" ->
                mapOf(
                    "cap" to PointMm(0.0, -2.5),
                    "red" to PointMm(-7.0, 6.0),
                    "black" to PointMm(7.0, 6.0),
                )
            else -> emptyMap()
        }
    }

    override fun restPin(part: Part, pin: String, scene: Scene): PointMm =
        when (part.type) {
            "connector" ->
                when (pin) {
                    "cap" -> PointMm(Breadboard.BAT_CAP.x, Breadboard.BAT_Y - 9.0)
                    "red" ->
                        PointMm(Breadboard.BAT_X + Breadboard.BAT_W + 4.0, Breadboard.BAT_Y + 5.0)
                    else ->
                        PointMm(
                            Breadboard.BAT_X + Breadboard.BAT_W + 4.0,
                            Breadboard.BAT_Y + Breadboard.BAT_H - 5.0,
                        )
                }
            "meter" -> if (pin == "red") Cal.PROBE_REST_RED else Cal.PROBE_REST_BLACK
            else -> {
                val other =
                    part.pins.entries
                        .firstOrNull { it.key != pin && it.value != null }
                        ?.value
                        ?.let { Breadboard.pos(it) }
                if (other != null)
                    PointMm(
                        other.x + if (other.x < Breadboard.WIDTH * .67) 13.0 else -13.0,
                        other.y + 10.0,
                    )
                else
                    PointMm(
                        Breadboard.WIDTH / 2 + if (pin == "a") -9.0 else 9.0,
                        Breadboard.HEIGHT + 6.0,
                    )
            }
        }

    override fun bounds(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?): Rect {
        if (part.type == "battery" && cam != null)
            return Rect(
                cam.toPx(Breadboard.BAT_X, Breadboard.BAT_Y),
                Size(Breadboard.BAT_W.toFloat() * s, Breadboard.BAT_H.toFloat() * s),
            )
        if (part.type == "meter" && cam != null) {
            val b = Cal.METER_BODY
            return Rect(cam.toPx(b.x, b.y), Size(b.w.toFloat() * s, b.h.toFloat() * s))
        }
        if (pins.isEmpty()) return Rect.Zero
        val pad =
            s *
                when (part.type) {
                    "resistor" -> 2.0f
                    "led",
                    "rgb" -> 3.3f
                    "switch" -> 3.2f
                    "button" -> 3.4f
                    "pot" -> 5.0f
                    "connector" -> 6.0f
                    else -> 1.6f
                }
        var l = Float.MAX_VALUE
        var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE
        var b = -Float.MAX_VALUE
        for (p in pins.values) {
            l = min(l, p.x)
            t = min(t, p.y)
            r = max(r, p.x)
            b = max(b, p.y)
        }
        val up =
            when (part.type) {
                "pot" -> 6.5f * s
                "led" -> LED_LIFT.toFloat() * s
                else -> 0f
            }
        return Rect(l - pad, t - pad - up, r + pad, b + pad)
    }

    override fun hitsFixedDial(part: Part, at: Offset, camera: Camera): Boolean =
        part.type == "meter" &&
            (at - camera.toPx(Cal.METER_DIAL)).getDistance() <=
                (Cal.METER_DIAL_R + 5).toFloat() * camera.scale

    override fun tagName(part: Part, hideValues: Boolean): String =
        when (part.type) {
            "resistor" ->
                if (hideValues) "Resistor" else "Resistor " + ohmsLabel(part.num["ohms"] ?: 0.0)
            "led" -> "LED"
            "rgb" -> "RGB LED"
            "pot" -> "Potentiometer"
            "connector" -> "Snap connector"
            "jumper" -> "Jumper"
            "meter" -> "Multimeter"
            "battery" -> "9 V battery"
            "button" -> "Push button"
            "switch" -> "Switch"
            else -> part.type
        }

    override fun eventPos(event: String, scene: Scene): PointMm? {
        val part = scene.part(event.substringBefore('.')) ?: return null
        val pts = part.pins.values.filterNotNull().mapNotNull { Breadboard.pos(it) }
        if (pts.isEmpty()) return null
        return PointMm(pts.sumOf { it.x } / pts.size, pts.sumOf { it.y } / pts.size)
    }
}
