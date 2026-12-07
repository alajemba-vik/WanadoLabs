package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.RectMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.ElectronicsFacts as Facts
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.ElectronicsPart as Type
import com.wanadolabs.fields.electronics.LedColor
import com.wanadolabs.fields.electronics.LedStatus
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.fields.electronics.sim.Breadboard
import com.wanadolabs.fields.electronics.sim.Nets
import com.wanadolabs.fields.electronics.sim.netOf
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.bench.benchText
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.utils.ohmsLabel
import kotlin.math.sin
import kotlinx.serialization.json.JsonElement

/**
 * Draws the breadboard, the electronic parts and their effects. All sizes come in as pixels per
 * millimetre.
 */
object ElectronicsRenderer : FieldRenderer {
    override val workspaceBounds = RectMm(0.0, 0.0, Breadboard.WIDTH, Breadboard.HEIGHT)

    /** How much of each leg (mm) shows past a resistor's body in its drawer. */
    private const val TRAY_LEG = 1.2

    /** Room kept below where the probes rest, in mm, so their tips aren't on the frame's edge. */
    private const val PROBE_REST_ROOM = 6.0

    /** How far past the knob's edge (mm) the printed range marks reach, for taps on them. */
    private const val METER_MARKS_REACH = 11.0

    /** Half the distance between the battery's terminals, in millimetres. */
    private const val BATTERY_STUDS_HALF_SPAN = 6.35f

    /**
     * With the multimeter out, every step's framing keeps its display, its dial and its probes
     * where they rest in view: a step that zoomed past them left the learner hunting for the probes
     * it asked them to use.
     */
    override fun keepInView(scene: Scene): RectMm? =
        if (scene.parts.any { it.type == Type.METER && !it.inTray })
            RectMm(
                Cal.METER_LCD.x,
                Cal.METER_LCD.y,
                Cal.METER_LCD.w,
                Cal.PROBE_REST_RED.y + PROBE_REST_ROOM - Cal.METER_LCD.y,
            )
        else null

    override val cardRect = Cal.CARD
    override val chipPos = Cal.CHIP

    // The multimeter's probes lie over the circuit they test, so the meter is a layer above the
    // board's parts. On the board, parts lie in the order the learner moved them.
    override fun partRenderLayer(part: Part): Int = if (part.type == Type.METER) 1 else 0

    // A lab's ready-made circuit starts with its jumpers and battery leads lying on the board, the
    // resistors and LEDs over them, and the taller controls (a trimmer, a switch) over those.
    override fun settledDepth(part: Part): Int =
        when (part.type) {
            // The battery is the base the snap clips onto: under everything, so a press on the
            // clipped snap takes the snap.
            Type.BATTERY -> -1
            // Wires lie over the resistors and LEDs they run past, so a lead never seems to sit on
            // a wire it doesn't touch; they stay under the dials and switches the learner turns.
            Type.JUMPER,
            Type.CONNECTOR -> 1
            Type.POT,
            Type.SWITCH,
            Type.BUTTON -> 2
            else -> 0
        }

    override fun touches(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        cam: Camera,
        inTray: Boolean,
        at: Offset,
        slop: Float,
    ): Boolean {
        val box = bounds(part, pins, s, cam, inTray)
        return if (inTray) box.inflate(slop).contains(at)
        else touchesPart(part, pins, s, cam, at, slop, box)
    }

    // ---------------------------------------------------------------- workspace

    override fun DrawScope.drawWorkspace(
        cam: Camera,
        scene: Scene,
        ctx: RenderCtx,
    ) {
        val s = cam.scale
        if (Facts.shorted(ctx.facts)) drawShortHeat(cam, s)
        drawBattery(cam, ctx, s)
        drawBoard(cam, ctx, s)
    }

    /** The metal strips under the holes, highlighted when they are joined to the battery's +. */
    override fun DrawScope.drawConnections(
        cam: Camera,
        scene: Scene,
        ctx: RenderCtx,
    ) {
        val nets = Nets.build(scene)
        val live = nets.netOf(Breadboard.BATTERY_PLUS)
        fun strip(
            row1: String,
            row2: String,
            col1: Int,
            col2: Int,
        ) {
            val color = if (nets.netOf(Breadboard.name(row1, col1)) == live) Ink.pop else Ink.brand
            drawLine(
                color.copy(alpha = 0.55f),
                cam.toPx(checkNotNull(Breadboard.pos(Breadboard.name(row1, col1)))),
                cam.toPx(checkNotNull(Breadboard.pos(Breadboard.name(row2, col2)))),
                1.5f * cam.scale,
                StrokeCap.Round,
            )
        }
        for (rail in Breadboard.RAILS) strip(rail, rail, 2, Breadboard.COLUMNS)
        for (col in 1..Breadboard.COLUMNS) {
            strip(Breadboard.UPPER.first(), Breadboard.UPPER.last(), col, col)
            strip(Breadboard.LOWER.first(), Breadboard.LOWER.last(), col, col)
        }
    }

    // ---------------------------------------------------------------- parts

    override fun DrawScope.drawPart(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        cam: Camera,
        inTray: Boolean,
        ctx: RenderCtx,
    ) {
        when (part.type) {
            Type.JUMPER -> drawJumper(part, pins, s, inTray)
            Type.CONNECTOR -> drawConnector(part, pins, s, inTray)
            Type.RESISTOR -> drawResistor(part, pins, s, inTray, ctx)
            Type.LED -> {
                val anode = pins[Pin.ANODE] ?: return
                val cathode = pins[Pin.CATHODE] ?: return
                drawLed(part, anode, cathode, s, ctx, inTray = inTray || part.isLying())
            }
            Type.RGB -> drawRgb(part, pins, s, ctx, inTray = inTray || part.isLying())
            Type.SWITCH -> drawSwitch(part, pins, s, inTray)
            Type.BUTTON -> drawButton(part, pins, s, inTray)
            Type.POT -> drawPot(part, pins, s, inTray)
            Type.METER -> if (!inTray) drawMeter(part, pins, s, cam, ctx)
        }
    }

    override fun DrawScope.drawEffects(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        ctx: RenderCtx,
    ) {
        if (part.inTray || part.isLying()) return
        when (part.type) {
            Type.LED -> {
                val anode = pins[Pin.ANODE] ?: return
                val cathode = pins[Pin.CATHODE] ?: return
                var brightness = seenBrightness(fact(ctx, Facts.brightness(part.id)))
                if (ctx.facts[Facts.status(part.id)] == LedStatus.BURNING.name)
                    brightness *= 1f + 0.5f * sin(ctx.timeSec * 36f)
                glow(
                    ledDome(anode, cathode, s, inTray = false),
                    brightness,
                    ledColor(LedColor.of(part.texts[PartKey.COLOR])),
                    s,
                )
            }
            Type.RGB -> {
                val (red, green, blue) = rgbBrightness(ctx, part)
                glow(center(pins.values), maxOf(red, green, blue), rgbLight(red, green, blue), s)
            }
        }
    }

    override fun cardTargets(card: JsonElement, rect: Rect): List<Pair<String, Rect>> =
        if (CardKind.of(card) == CardKind.DIAGRAM) cells(card, rect) else emptyList()

    override fun DrawScope.drawCard(
        card: JsonElement,
        rect: Rect,
        highlight: String,
        ctx: RenderCtx,
    ) = drawReferenceCard(card, rect, highlight, ctx)

    /** The colour to match, as "red,green,blue" brightnesses, on a paper disc. */
    override fun DrawScope.drawChip(
        spec: String,
        center: Offset,
        radius: Float,
        ctx: RenderCtx,
    ) {
        val channels = spec.split(',').mapNotNull { it.trim().toFloatOrNull() }
        if (channels.size != 3) return
        drawCircle(
            Color.Black.copy(alpha = 0.3f),
            radius * 1.25f,
            center + Offset(radius * 0.1f, radius * 0.18f),
        )
        drawCircle(Ink.paper, radius * 1.25f, center)
        drawCircle(rgbLight(channels[0], channels[1], channels[2]), radius, center)
        // The word sits on a dark tag under the disc, so it reads on the light board too.
        val tag = center + Offset(0f, radius * 2.05f)
        drawRoundRect(
            Ink.ink,
            topLeft = tag - Offset(radius * 1.45f, radius * 0.48f),
            size = Size(radius * 2.9f, radius * 0.96f),
            cornerRadius = CornerRadius(radius * 0.3f),
        )
        benchText(ctx, "TARGET", tag, radius * 0.62f, Ink.paper)
    }

    // ---------------------------------------------------------------- layout

    /** A resistor's legs fold in in its drawer, so it is drawn big enough to read its bands. */
    override fun trayPins(part: Part): Map<String, PointMm> =
        if (part.type == Type.RESISTOR) {
            val half = Cal.RESISTOR_LENGTH / 2 + TRAY_LEG
            mapOf(Pin.A to PointMm(-half, 0.0), Pin.B to PointMm(half, 0.0))
        } else naturalPins(part)

    override fun trayZoom(part: Part): Float = if (part.type == Type.RESISTOR) 2f else 1f

    override fun naturalPins(part: Part): Map<String, PointMm> {
        fun row(names: List<String>, step: Double): Map<String, PointMm> {
            val start = -step * (names.size - 1) / 2
            return names.mapIndexed { i, name -> name to PointMm(start + i * step, 0.0) }.toMap()
        }
        return when (part.type) {
            Type.RESISTOR ->
                row(listOf(Pin.A, Pin.B), ElectronicsField.RESISTOR_SPAN * Breadboard.PITCH)
            Type.LED -> row(ElectronicsField.ledPins(part), Breadboard.PITCH)
            Type.SWITCH -> row(Pin.THREE_LEGS, Breadboard.PITCH)
            Type.POT ->
                row(Pin.THREE_LEGS, Breadboard.PITCH).mapValues {
                    PointMm(it.value.x, Cal.POT_LIFT)
                }
            Type.RGB -> row(Pin.RGB, Breadboard.PITCH)
            Type.BUTTON -> {
                val half = ElectronicsField.BUTTON_SPAN * Breadboard.PITCH / 2
                // The rows either side of the centre channel are three hole pitches apart.
                val rows = 1.5 * Breadboard.PITCH
                mapOf(
                    Pin.A1 to PointMm(-half, -rows),
                    Pin.A2 to PointMm(-half, rows),
                    Pin.B1 to PointMm(half, -rows),
                    Pin.B2 to PointMm(half, rows),
                )
            }
            Type.JUMPER -> row(listOf(Pin.A, Pin.B), 13.0)
            Type.CONNECTOR ->
                mapOf(
                    Pin.CAP to PointMm(0.0, -2.5),
                    Pin.RED to PointMm(-7.0, 6.0),
                    Pin.BLACK to PointMm(7.0, 6.0),
                )
            else -> emptyMap()
        }
    }

    override fun restPin(
        part: Part,
        pin: String,
        scene: Scene,
    ): PointMm =
        when (part.type) {
            Type.CONNECTOR ->
                when (pin) {
                    Pin.CAP -> PointMm(Breadboard.BATTERY_CAP_AT.x, Breadboard.BATTERY_Y - 9.0)
                    Pin.RED ->
                        PointMm(
                            Breadboard.BATTERY_X + Breadboard.BATTERY_W + 4.0,
                            Breadboard.BATTERY_Y + 5.0,
                        )
                    else ->
                        PointMm(
                            Breadboard.BATTERY_X + Breadboard.BATTERY_W + 4.0,
                            Breadboard.BATTERY_Y + Breadboard.BATTERY_H - 5.0,
                        )
                }
            Type.METER -> if (pin == Pin.RED) Cal.PROBE_REST_RED else Cal.PROBE_REST_BLACK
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
                        Breadboard.WIDTH / 2 + if (pin == Pin.A) -9.0 else 9.0,
                        Breadboard.HEIGHT + 6.0,
                    )
            }
        }

    override fun bounds(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        cam: Camera,
        inTray: Boolean,
    ): Rect {
        if (part.type == Type.BATTERY && !inTray)
            return Rect(
                cam.toPx(Breadboard.BATTERY_X, Breadboard.BATTERY_Y),
                Size(Breadboard.BATTERY_W.toFloat() * s, Breadboard.BATTERY_H.toFloat() * s),
            )
        if (part.type == Type.METER && !inTray) {
            val body = Cal.METER_BODY
            return Rect(cam.toPx(body.x, body.y), Size(body.w.toFloat() * s, body.h.toFloat() * s))
        }
        if (pins.isEmpty()) return Rect.Zero
        val pad =
            s *
                when (part.type) {
                    Type.RESISTOR -> 2.0f
                    Type.LED,
                    Type.RGB -> 3.3f
                    Type.SWITCH -> 3.2f
                    Type.BUTTON -> 3.4f
                    Type.POT -> 5.0f
                    Type.CONNECTOR -> 6.0f
                    else -> 1.6f
                }
        val left = pins.values.minOf { it.x }
        val top = pins.values.minOf { it.y }
        val right = pins.values.maxOf { it.x }
        val bottom = pins.values.maxOf { it.y }
        val up =
            when (part.type) {
                Type.POT -> 6.5f * s
                Type.LED -> Cal.LED_LIFT.toFloat() * s
                else -> 0f
            }
        return Rect(left - pad, top - pad - up, right + pad, bottom + pad)
    }

    override fun leadHandleEnd(
        part: Part,
        pin: String,
        tip: Offset,
        pxPerMm: Float,
        cam: Camera,
    ): Offset? = if (part.type == Type.METER) probeHandleEnd(part, pin, tip, cam, pxPerMm) else null

    /** A snap dropped anywhere on the battery clips onto its two studs. */
    override fun socketCovering(part: Part, pin: String, at: PointMm): String? =
        Breadboard.BATTERY.takeIf {
            part.type == Type.CONNECTOR &&
                pin == Pin.CAP &&
                at.x in Breadboard.BATTERY_X..(Breadboard.BATTERY_X + Breadboard.BATTERY_W) &&
                at.y in Breadboard.BATTERY_Y..(Breadboard.BATTERY_Y + Breadboard.BATTERY_H)
        }

    override fun hitsFixedDial(
        part: Part,
        at: Offset,
        camera: Camera,
    ): Boolean =
        part.type == Type.METER &&
            (at - camera.toPx(Cal.METER_DIAL)).getDistance() <=
                (Cal.METER_DIAL_RADIUS + METER_MARKS_REACH).toFloat() * camera.scale

    override fun fixedDialTurn(
        part: Part,
        at: Offset,
        camera: Camera,
    ): Double? = if (part.type == Type.METER) meterMarkAt(at, camera)?.ordinal?.toDouble() else null

    override fun fixedDialPointedAt(
        part: Part,
        at: Offset,
        camera: Camera,
    ): Double? =
        if (part.type == Type.METER) meterDetentToward(at, camera)?.ordinal?.toDouble() else null

    /** A tap on the meter's 10A, mA or VΩ socket moves the red lead's plug there. */
    override fun fixedSocketAt(
        part: Part,
        at: Offset,
        camera: Camera,
    ): Double? = if (part.type == Type.METER) meterJackAt(at, camera)?.ordinal?.toDouble() else null

    /** The field's label, capitalised; a resistor shows its value unless the lab hides it. */
    override fun tagName(part: Part, hideValues: Boolean): String =
        when (part.type) {
            Type.RESISTOR ->
                if (hideValues) "Resistor"
                else "Resistor " + ohmsLabel(part.numbers[PartKey.OHMS] ?: 0.0)
            Type.JUMPER -> "Jumper"
            else -> ElectronicsField.label(part).replaceFirstChar { it.uppercase() }
        }

    /** Every drawer of resistors would say "Resistor", so a resistor's drawer shows its value. */
    override fun drawerLabel(part: Part, hideValues: Boolean): String =
        if (part.type == Type.RESISTOR && !hideValues) ohmsLabel(part.numbers[PartKey.OHMS] ?: 0.0)
        else tagName(part, hideValues)

    override fun drawerName(type: String): String =
        when (type) {
            Type.RESISTOR -> "resistors"
            Type.LED -> "LEDs"
            Type.RGB -> "RGB LEDs"
            Type.JUMPER -> "jumper wires"
            Type.CONNECTOR -> "battery snaps"
            Type.SWITCH -> "switches"
            Type.BUTTON -> "push buttons"
            Type.POT -> "potentiometers"
            else -> type + "s"
        }

    /** The battery's two terminals, 12.7 mm apart, take the snap connector together. */
    override fun studsHalfSpan(socket: String): Float? =
        if (socket == Breadboard.BATTERY) BATTERY_STUDS_HALF_SPAN else null

    /** Events are named "<part id>.<what happened>"; they show over the part's pins. */
    override fun eventPos(event: String, scene: Scene): PointMm? {
        val part = scene.part(event.substringBefore('.')) ?: return null
        val points = part.pins.values.filterNotNull().mapNotNull { Breadboard.pos(it) }
        if (points.isEmpty()) return null
        return PointMm(points.sumOf { it.x } / points.size, points.sumOf { it.y } / points.size)
    }
}
