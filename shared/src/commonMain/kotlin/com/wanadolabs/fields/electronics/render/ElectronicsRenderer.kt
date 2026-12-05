package com.wanadolabs.fields.electronics.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.strings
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
import com.wanadolabs.ui.bench.metalBrush
import com.wanadolabs.ui.bench.shade
import com.wanadolabs.ui.bench.softShadow
import com.wanadolabs.ui.bench.softShadowOval
import com.wanadolabs.ui.bench.tint
import com.wanadolabs.ui.bench.tube
import com.wanadolabs.ui.theme.Fonts
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.utils.ohmsLabel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.serialization.json.JsonElement

/**
 * Draws the breadboard, the electronic parts and their effects. All sizes come in as pixels per
 * millimetre.
 */
object ElectronicsRenderer : FieldRenderer {
    override val workspaceName = "Breadboard"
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

    private val BOARD = Color(0xFFF3F0E8) // white ABS, a touch warm
    private val HOLE = Color(0xFF2A2522)
    private val HOLE_RIM = Color(0xFFDCD5C8) // the chamfer around each hole
    private val HOLE_CLIP = Color(0xFF9A9894).copy(alpha = .55f) // the spring clip glinting inside
    private val PRINT = Color(0xFF9A9389)
    private val RAIL_RED = Color(0xFFD04A3E)
    private val RAIL_BLUE = Color(0xFF3D63C4)
    private val TIN = Color(0xFFCDD1D6)
    private val BATTERY = Color(0xFF25282F)
    private val BATTERY_LABEL = Color(0xFFF2B53A)
    private val SNAP = Color(0xFF2A2B30)
    private val TRIMMER = Color(0xFF2F62C8)
    private val HOLSTER = Color(0xFFF2B92E) // the rubber holster of a bench multimeter
    private val LCD_INK = Color(0xFF1C211B) // segments on the meter's LCD
    private val METER_FACE = Color(0xFF161918) // the meter's black front panel
    private val METER_PRINT_YELLOW = Color(0xFFF5C518) // ranges and the selector pointer
    private val METAL = Color(0xFFC3C8D0)
    private val METAL_DARK = Color(0xFF8D949E)
    private val BODY = Color(0xFF22262D)
    private val WIRES =
        mapOf(
            "yellow" to Color(0xFFE3B622),
            "green" to Color(0xFF2F9E5B),
            "white" to Color(0xFFE8E8E8),
            "black" to Color(0xFF22262D),
            "red" to Color(0xFFD3312B),
        )
    private val BANDS =
        listOf(
            Color(0xFF141414),
            Color(0xFF7B4A2A),
            Color(0xFFD12B2B),
            Color(0xFFEF7D1A),
            Color(0xFFF2D21B),
            Color(0xFF2E9E4F),
            Color(0xFF2B5FD1),
            Color(0xFF7D3FC0),
            Color(0xFF8A8A8A),
            Color(0xFFF2F2F2),
        )
    private val GOLD = Color(0xFFC9A43A)
    /** How far above its holes an LED's dome is drawn, in mm, so its two legs show. */
    private const val LED_LIFT = 3.8
    private val LED_COLORS =
        mapOf(
            "red" to Color(0xFFE02A22),
            "green" to Color(0xFF2FBF5B),
            "blue" to Color(0xFF2E6BFF),
            "yellow" to Color(0xFFF2D21B),
            "white" to Color(0xFFF2F2F2),
        )

    override fun imageKeys(scene: Scene): List<String> = emptyList()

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

    private class Curve(val a: Offset, val c1: Offset, val c2: Offset, val b: Offset) {
        fun path() =
            Path().apply {
                moveTo(a.x, a.y)
                cubicTo(c1.x, c1.y, c2.x, c2.y, b.x, b.y)
            }
    }

    /**
     * A wire that bows toward the near side of the board, like a jumper resting on it rather than
     * floating above it.
     */
    private fun arc(a: Offset, b: Offset, s: Float): Curve {
        val d = b - a
        val len = max(1f, d.getDistance())
        var n = Offset(-d.y / len, d.x / len)
        // Screen y grows downwards. The previous rule forced every jumper to bow upwards, exposing
        // a
        // very obvious cut metal end at each socket. Bow them down toward the bench and cover the
        // last
        // fraction with the socket rim so the lead reads as inserted into the board.
        if (n.y < 0 || (n.y == 0f && n.x < 0)) n = Offset(-n.x, -n.y)
        val lift = min(len * Cal.JUMPER_LIFT.toFloat(), 9f * s)
        return Curve(a, a + d * 0.25f + n * lift, a + d * 0.75f + n * lift, b)
    }

    private fun DrawScope.wire(c: Curve, color: Color, width: Float, s: Float) =
        tube(c.path(), color, width, s, lift = 1.4f)

    /**
     * The end of a solid-core jumper: a cut insulation collar and a short tinned tip. Seated, the
     * tip is down in the hole and only a glint shows; loose, the bare tip is in view.
     */
    private fun DrawScope.leadEnd(
        at: Offset,
        along: Offset,
        s: Float,
        jacket: Color,
        seated: Boolean,
    ) {
        val delta = along - at
        val axis = delta / delta.getDistance().coerceAtLeast(1f)
        val shoulder = at + axis * (if (seated) .45f else 1.7f) * s
        if (seated) drawCircle(Color.Black.copy(alpha = 0.45f), .70f * s, at)
        tube(at, shoulder, TIN, .62f * s, s, lift = .3f)
        tube(shoulder, shoulder + axis * (1.9f * s), jacket, 1.55f * s, s, lift = .6f)
    }

    /**
     * A round body lit from above: light on top, the colour across the middle, shade underneath.
     */
    private fun roundLit(base: Color, top: Float, bottom: Float) =
        Brush.verticalGradient(
            listOf(base.tint(0.42f), base.tint(0.12f), base, base.shade(0.34f)),
            top,
            bottom,
        )

    /**
     * Where a lead goes into a board hole: a small dark contact, so the part reads as pushed in.
     */
    private fun DrawScope.seat(at: Offset, s: Float) =
        drawCircle(Color.Black.copy(alpha = 0.42f), .62f * s, at)

    /**
     * A component leg: bright tinned wire with a darker edge so it stays visible on the pale board.
     */
    private fun DrawScope.leg(path: Path, s: Float) {
        val w = Cal.LEAD.toFloat() * s
        translate(.22f * s, .32f * s) {
            drawPath(
                path,
                Color.Black.copy(alpha = .20f),
                style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
        drawPath(
            path,
            METAL_DARK,
            style = Stroke(w * 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path,
            METAL,
            style = Stroke(w * .9f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }

    private fun DrawScope.leg(a: Offset, b: Offset, s: Float) =
        leg(
            Path().apply {
                moveTo(a.x, a.y)
                lineTo(b.x, b.y)
            },
            s,
        )

    private fun DrawScope.label(
        ctx: RenderCtx,
        text: String,
        center: Offset,
        px: Float,
        color: Color,
        weight: FontWeight = FontWeight.Bold,
        mono: Boolean = false,
    ) {
        if (px < 5f || text.isEmpty()) return
        val layout =
            ctx.measurer.measure(
                text,
                TextStyle(
                    color = color,
                    fontSize = px.toSp(),
                    fontWeight = weight,
                    fontFamily = if (mono) Fonts.readout else Fonts.body,
                ),
            )
        drawText(
            layout,
            topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f),
        )
    }

    private fun mid(a: Offset, b: Offset) = (a + b) / 2f

    private fun center(pins: Map<String, Offset>): Offset {
        var x = 0f
        var y = 0f
        for (p in pins.values) {
            x += p.x
            y += p.y
        }
        val n = max(1, pins.size)
        return Offset(x / n, y / n)
    }

    /**
     * The colour an RGB LED shows for three channel brightnesses. Also used for the target chip.
     */
    fun mix(r: Float, g: Float, b: Float): Color {
        val m = max(max(r, g), max(b, 0.001f))
        val k = min(1f, m) / m
        return Color((r * k).coerceIn(0f, 1f), (g * k).coerceIn(0f, 1f), (b * k).coerceIn(0f, 1f))
    }

    private fun fact(ctx: RenderCtx, key: String): Float =
        ((ctx.facts[key] as? Number)?.toFloat()) ?: 0f

    // ---------------------------------------------------------------- workspace

    override fun DrawScope.drawWorkspace(cam: Camera, scene: Scene, ctx: RenderCtx) {
        val s = cam.scale
        drawBattery(cam, ctx, s)
        drawBoard(cam, ctx, s)
    }

    /**
     * A 9 V battery lying on the mat, terminals up the screen: the small round stud is + and the
     * larger hexagonal socket is −, exactly as on a real one, so learners can tell them apart on
     * sight.
     */
    private fun DrawScope.drawBattery(cam: Camera, ctx: RenderCtx, s: Float) {
        val tl = cam.toPx(Breadboard.BAT_X, Breadboard.BAT_Y)
        val w = Breadboard.BAT_W.toFloat() * s
        val h = Breadboard.BAT_H.toFloat() * s
        val r = CornerRadius(2.4f * s)
        softShadow(tl, Size(w, h), 2.4f * s, 9f, s)
        drawRoundRect(BATTERY.shade(.5f), tl + Offset(0f, 2.2f * s), Size(w, h), r)
        drawRoundRect(
            Brush.horizontalGradient(
                listOf(BATTERY.tint(.20f), BATTERY.tint(.07f), BATTERY, BATTERY.shade(.30f)),
                tl.x,
                tl.x + w,
            ),
            tl,
            Size(w, h),
            r,
        )
        // The printed label band, wrapping the body.
        val bandTop = tl.y + h * .40f
        val bandH = h * .40f
        drawRect(
            Brush.horizontalGradient(
                listOf(
                    BATTERY_LABEL.tint(.18f),
                    BATTERY_LABEL,
                    BATTERY_LABEL.shade(.10f),
                    BATTERY_LABEL.shade(.30f),
                ),
                tl.x,
                tl.x + w,
            ),
            Offset(tl.x, bandTop),
            Size(w, bandH),
        )
        // The crimped metal top plate that carries the terminals.
        val plateH = 5.4f * s
        drawRoundRect(metalBrush(tl, tl + Offset(w, 0f)), tl, Size(w, plateH), r)
        drawRect(
            metalBrush(tl, tl + Offset(w, 0f)),
            tl + Offset(0f, plateH * .5f),
            Size(w, plateH * .5f),
        )
        drawLine(
            Color.Black.copy(alpha = .35f),
            tl + Offset(0f, plateH),
            tl + Offset(w, plateH),
            .35f * s,
        )
        drawLine(
            Color.White.copy(alpha = .35f),
            tl + Offset(0f, plateH + .35f * s),
            tl + Offset(w, plateH + .35f * s),
            .25f * s,
        )
        // + : small round stud.
        val plus = cam.toPx(Breadboard.BAT_PLUS)
        softShadowOval(plus, 2.1f * s, 2.1f * s, 1.2f, s)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFF4F5F7), Color(0xFFC3C7CE), Color(0xFF7D838C)),
                plus - Offset(.7f * s, .8f * s),
                2.6f * s,
            ),
            2.05f * s,
            plus,
        )
        drawCircle(Color.Black.copy(alpha = .25f), 2.05f * s, plus, style = Stroke(.25f * s))
        // − : larger hexagonal socket.
        val minus = cam.toPx(Breadboard.BAT_MINUS)
        val hex =
            Path().apply {
                for (i in 0 until 6) {
                    val a = (PI / 6 + i * PI / 3).toFloat()
                    val q = minus + Offset(cos(a), sin(a)) * (3.1f * s)
                    if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y)
                }
                close()
            }
        softShadowOval(minus, 3f * s, 3f * s, 1.2f, s)
        drawPath(hex, metalBrush(minus - Offset(3f * s, 3f * s), minus + Offset(3f * s, 3f * s)))
        drawPath(hex, Color.Black.copy(alpha = .28f), style = Stroke(.25f * s))
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF2C2C30), Color(0xFF55585E)),
                minus + Offset(.4f * s, .5f * s),
                1.8f * s,
            ),
            1.55f * s,
            minus,
        )
        // Polarity printed under each terminal, as real batteries carry it.
        label(
            ctx,
            "+",
            cam.toPx(Breadboard.BAT_PLUS.x, Breadboard.BAT_Y + 8.4),
            3.4f * s,
            Ink.paper.copy(alpha = .9f),
        )
        label(
            ctx,
            "−",
            cam.toPx(Breadboard.BAT_MINUS.x, Breadboard.BAT_Y + 8.4),
            3.4f * s,
            Ink.paper.copy(alpha = .9f),
        )
        label(
            ctx,
            "9V",
            Offset(tl.x + w / 2, bandTop + bandH * .42f),
            8.5f * s,
            BATTERY,
            FontWeight.ExtraBold,
        )
        label(
            ctx,
            "ALKALINE",
            Offset(tl.x + w / 2, bandTop + bandH * .78f),
            2.3f * s,
            BATTERY.copy(alpha = .8f),
            FontWeight.Bold,
        )
        // A long, soft reflection down the rounded left edge.
        drawRoundRect(
            Color.White.copy(alpha = .08f),
            tl + Offset(1.5f * s, plateH + 1.5f * s),
            Size(2.2f * s, h - plateH - 4f * s),
            CornerRadius(1.1f * s),
        )
    }

    /**
     * A half-size solderless breadboard in white ABS: a moulded top with a visible edge, the
     * recessed channel down the middle, printed rails and labels, and square holes with a glint of
     * the spring clip inside.
     */
    private fun DrawScope.drawBoard(cam: Camera, ctx: RenderCtx, s: Float) {
        val tl = cam.toPx(0.0, 0.0)
        val size = Size(Breadboard.WIDTH.toFloat() * s, Breadboard.HEIGHT.toFloat() * s)
        val r = CornerRadius(1.6f * s)
        softShadow(tl, size, 1.6f * s, 6f, s)
        drawRoundRect(BOARD.shade(.20f), tl + Offset(0f, 1.6f * s), size, r)
        drawRoundRect(
            Brush.verticalGradient(
                listOf(BOARD.tint(.45f), BOARD, BOARD.shade(.035f)),
                tl.y,
                tl.y + size.height,
            ),
            tl,
            size,
            r,
        )
        drawRoundRect(
            Color.White.copy(alpha = .55f),
            tl + Offset(.2f * s, .2f * s),
            Size(size.width - .4f * s, size.height - .4f * s),
            r,
            style = Stroke(.3f * s),
        )
        // The centre channel: a groove, shadowed at its upper wall and lit along its lower lip.
        val g = cam.toPx(0.0, 26.3)
        val gh = 2.4f * s
        drawRect(
            Brush.verticalGradient(
                listOf(BOARD.shade(.24f), BOARD.shade(.11f), BOARD.shade(.05f)),
                g.y,
                g.y + gh,
            ),
            g,
            Size(size.width, gh),
        )
        drawLine(
            Color.White.copy(alpha = .7f),
            Offset(g.x, g.y + gh),
            Offset(g.x + size.width, g.y + gh),
            .25f * s,
        )
        fun rail(y: Double, color: Color) =
            drawLine(
                color,
                cam.toPx(Breadboard.colX(2) - 1.0, y),
                cam.toPx(Breadboard.colX(30) + 1.0, y),
                0.42f * s,
                StrokeCap.Round,
            )
        rail(2.9, RAIL_RED)
        rail(8.7, RAIL_BLUE)
        rail(46.3, RAIL_RED)
        rail(52.1, RAIL_BLUE)
        val outer = 1.46f * s
        val inner = 1.0f * s
        for (socket in Breadboard.all()) {
            val p = cam.toPx(Breadboard.pos(socket)!!)
            drawRect(HOLE_RIM, Offset(p.x - outer / 2, p.y - outer / 2), Size(outer, outer))
            drawRect(HOLE, Offset(p.x - inner / 2, p.y - inner / 2), Size(inner, inner))
            drawRect(
                HOLE_CLIP,
                Offset(p.x - inner * .32f, p.y + inner * .14f),
                Size(inner * .64f, inner * .26f),
            )
        }
        if (s > 3.2f) {
            for (c in listOf(1, 5, 10, 15, 20, 25, 30)) {
                label(
                    ctx,
                    c.toString(),
                    cam.toPx(Breadboard.colX(c), 10.9),
                    1.7f * s,
                    PRINT,
                    FontWeight.Medium,
                )
                label(
                    ctx,
                    c.toString(),
                    cam.toPx(Breadboard.colX(c), 44.1),
                    1.7f * s,
                    PRINT,
                    FontWeight.Medium,
                )
            }
            for (row in Breadboard.UPPER + Breadboard.LOWER) {
                val y = Breadboard.ROW_Y.getValue(row)
                label(ctx, row, cam.toPx(1.7, y), 1.7f * s, PRINT, FontWeight.Medium)
                label(
                    ctx,
                    row,
                    cam.toPx(Breadboard.WIDTH - 1.7, y),
                    1.7f * s,
                    PRINT,
                    FontWeight.Medium,
                )
            }
            label(ctx, "+", cam.toPx(1.9, 4.53), 2.2f * s, RAIL_RED)
            label(ctx, "−", cam.toPx(1.9, 7.07), 2.2f * s, RAIL_BLUE)
            label(ctx, "+", cam.toPx(1.9, 47.93), 2.2f * s, RAIL_RED)
            label(ctx, "−", cam.toPx(1.9, 50.47), 2.2f * s, RAIL_BLUE)
        }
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
            "jumper" -> {
                val a = pins["a"] ?: return
                val b = pins["b"] ?: return
                val color = WIRES[part.str["color"]] ?: WIRES.getValue("yellow")
                val cable = arc(a, b, s)
                wire(cable, color, Cal.WIRE.toFloat() * s, s)
                leadEnd(a, cable.c1, s, color, cam != null && part.pins["a"] != null)
                leadEnd(b, cable.c2, s, color, cam != null && part.pins["b"] != null)
            }
            "connector" -> {
                val cap = pins["cap"] ?: return
                val w = Cal.CAP_W.toFloat() * s
                val h = Cal.CAP_H.toFloat() * s
                for ((pin, y) in listOf("red" to -.2f, "black" to .2f)) {
                    val end = pins[pin] ?: continue
                    val color = WIRES.getValue(pin)
                    val cable = arc(cap + Offset(w * .3f, h * y), end, s)
                    wire(cable, color, 1.45f * s, s)
                    leadEnd(end, cable.c2, s, color, cam != null && part.pins[pin] != null)
                }
                drawSnap(cap, w, h, s)
            }
            "resistor" -> {
                val a = pins["a"] ?: return
                val b = pins["b"] ?: return
                if (cam != null) {
                    if (part.pins["a"] != null) seat(a, s)
                    if (part.pins["b"] != null) seat(b, s)
                }
                leg(a, b, s)
                drawResistorBody(part, mid(a, b), s, ctx)
            }
            "led" -> {
                val a = pins["anode"] ?: return
                val k = pins["cathode"] ?: return
                drawLed(part, a, k, s, ctx, inTray = cam == null || part.loose())
            }
            "rgb" -> drawRgb(part, pins, s, ctx, inTray = cam == null || part.loose())
            "switch" -> {
                val c = pins["p2"] ?: return
                if (cam != null) for ((n, p) in pins) if (part.pins[n] != null) seat(p, s)
                val w = 8.6f * s
                val h = 4.4f * s
                val tl = c - Offset(w / 2, h / 2)
                softShadow(tl, Size(w, h), .5f * s, 3f, s)
                drawRoundRect(
                    METAL.shade(.42f),
                    tl + Offset(0f, .8f * s),
                    Size(w, h),
                    CornerRadius(.5f * s),
                )
                drawRoundRect(
                    metalBrush(tl, tl + Offset(w, h)),
                    tl,
                    Size(w, h),
                    CornerRadius(.5f * s),
                )
                for (x in listOf(-3.6f, 3.6f)) drawCircle(
                    Color.Black.copy(alpha = .35f),
                    .38f * s,
                    c + Offset(x * s, 0f),
                )
                val slot = Offset(c.x - 2.9f * s, c.y - .95f * s)
                drawRoundRect(
                    Color(0xFF1C1E22),
                    slot,
                    Size(5.8f * s, 1.9f * s),
                    CornerRadius(.3f * s),
                )
                val knob = c + Offset(if (part.flag("pos")) 1.45f * s else -1.45f * s, 0f)
                softShadow(
                    knob - Offset(1.3f * s, 1.3f * s),
                    Size(2.6f * s, 2.6f * s),
                    .4f * s,
                    1.5f,
                    s,
                )
                drawRoundRect(
                    roundLit(BODY, knob.y - 1.3f * s, knob.y + 1.3f * s),
                    knob - Offset(1.3f * s, 1.3f * s),
                    Size(2.6f * s, 2.6f * s),
                    CornerRadius(.4f * s),
                )
                for (i in -1..1) drawLine(
                    Color.White.copy(alpha = .14f),
                    knob + Offset(i * .65f * s, -.9f * s),
                    knob + Offset(i * .65f * s, .9f * s),
                    .22f * s,
                )
            }
            "button" -> {
                val c = center(pins)
                if (cam != null) for ((n, p) in pins) if (part.pins[n] != null) seat(p, s)
                for (p in pins.values) leg(p, c + (p - c) * .55f, s)
                val down = part.flag("pressed")
                val base = 6.2f * s
                softShadow(c - Offset(base / 2, base / 2), Size(base, base), .6f * s, 3.5f, s)
                drawRoundRect(
                    BODY.shade(.3f),
                    c - Offset(base / 2, base / 2) + Offset(0f, .7f * s),
                    Size(base, base),
                    CornerRadius(.6f * s),
                )
                drawRoundRect(
                    roundLit(BODY, c.y - base / 2, c.y + base / 2),
                    c - Offset(base / 2, base / 2),
                    Size(base, base),
                    CornerRadius(.6f * s),
                )
                val plate = 5.0f * s
                drawRoundRect(
                    metalBrush(c - Offset(plate / 2, plate / 2), c + Offset(plate / 2, plate / 2)),
                    c - Offset(plate / 2, plate / 2),
                    Size(plate, plate),
                    CornerRadius(.35f * s),
                )
                for (dx in listOf(-1.8f, 1.8f)) for (dy in listOf(-1.8f, 1.8f)) drawCircle(
                    Color.Black.copy(alpha = .30f),
                    .28f * s,
                    c + Offset(dx * s, dy * s),
                )
                val pr = (if (down) 1.55f else 1.85f) * s
                if (!down) softShadowOval(c, pr, pr, 1.2f, s, .8f)
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFF55504A), Color(0xFF2A2724), Color(0xFF151311)),
                        c - Offset(pr * .35f, pr * .4f),
                        pr * 1.5f,
                    ),
                    pr,
                    c,
                )
                if (!down)
                    drawCircle(
                        Color.White.copy(alpha = .16f),
                        pr * .32f,
                        c - Offset(pr * .32f, pr * .36f),
                    )
            }
            "pot" -> {
                val p2 = pins["p2"] ?: return
                if (cam != null) for ((n, p) in pins) if (part.pins[n] != null) seat(p, s)
                val c = p2 + Offset(0f, -3.2f * s)
                for (p in pins.values) leg(p, Offset(p.x, c.y + 3.6f * s), s)
                val w = 9.5f * s
                val tl = c - Offset(w / 2, w / 2)
                softShadow(tl, Size(w, w), .8f * s, 4f, s)
                drawRoundRect(
                    TRIMMER.shade(.38f),
                    tl + Offset(0f, .9f * s),
                    Size(w, w),
                    CornerRadius(.8f * s),
                )
                drawRoundRect(
                    Brush.linearGradient(
                        listOf(TRIMMER.tint(.22f), TRIMMER, TRIMMER.shade(.18f)),
                        tl,
                        tl + Offset(w, w),
                    ),
                    tl,
                    Size(w, w),
                    CornerRadius(.8f * s),
                )
                drawRoundRect(
                    Color.White.copy(alpha = .18f),
                    tl + Offset(.4f * s, .4f * s),
                    Size(w - .8f * s, w - .8f * s),
                    CornerRadius(.6f * s),
                    style = Stroke(.25f * s),
                )
                // The white rotor with its screwdriver slot, turned to the knob position.
                val rr = 3.7f * s
                softShadowOval(c, rr, rr, .8f, s, .7f)
                drawCircle(
                    Brush.radialGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFEDEAE3), Color(0xFFC9C4BA)),
                        c - Offset(rr * .3f, rr * .35f),
                        rr * 1.4f,
                    ),
                    rr,
                    c,
                )
                val ang = ((-225.0 + (part.num["p"] ?: 0.5) * 270.0) * PI / 180.0).toFloat()
                val u = Offset(cos(ang), sin(ang))
                val n = Offset(-u.y, u.x)
                drawLine(
                    Color(0xFF8E887D),
                    c - u * (rr * .78f),
                    c + u * (rr * .78f),
                    .75f * s,
                    StrokeCap.Round,
                )
                drawLine(
                    Color(0xFF8E887D),
                    c - n * (rr * .48f),
                    c + n * (rr * .48f),
                    .6f * s,
                    StrokeCap.Round,
                )
                drawCircle(TRIMMER.shade(.2f), .45f * s, c + u * (rr * .62f))
            }
            "meter" -> if (cam != null) drawMeter(part, pins, s, cam, ctx)
        }
    }

    /**
     * A 9 V battery snap in moulded black plastic. Its two press-studs line up with the battery's
     * terminals; the one over the small + stud is smaller, the one over the large − socket larger.
     */
    private fun DrawScope.drawSnap(c: Offset, w: Float, h: Float, s: Float) {
        val tl = c - Offset(w / 2, h / 2)
        val r = CornerRadius(h * .42f)
        softShadow(tl, Size(w, h), h * .42f, 3.5f, s)
        drawRoundRect(SNAP.shade(.45f), tl + Offset(0f, 1.0f * s), Size(w, h), r)
        // A flat moulded top: an even matte face with a crisp lit bevel, not a rounded capsule.
        drawRoundRect(
            Brush.linearGradient(
                listOf(SNAP.tint(.10f), SNAP, SNAP.shade(.08f)),
                tl,
                tl + Offset(w, h),
            ),
            tl,
            Size(w, h),
            r,
        )
        drawRoundRect(
            Color.White.copy(alpha = .16f),
            tl + Offset(.25f * s, .25f * s),
            Size(w - .5f * s, h - .5f * s),
            r,
            style = Stroke(.3f * s),
        )
        drawRoundRect(
            SNAP.shade(.25f),
            tl + Offset(1.4f * s, 1.4f * s),
            Size(w - 2.8f * s, h - 2.8f * s),
            CornerRadius(h * .30f),
            style = Stroke(.25f * s),
        )
        for ((dx, rad) in listOf(-.27f to 2.2f, .25f to 2.9f)) {
            val p = c + Offset(w * dx, 0f)
            // The back of each press-stud shows as a low, slightly raised disc.
            drawCircle(Color.Black.copy(alpha = .30f), rad * s, p + Offset(.18f * s, .26f * s))
            drawCircle(SNAP.tint(.07f), rad * s, p)
            drawArc(
                Color.White.copy(alpha = .20f),
                180f,
                90f,
                false,
                p - Offset(rad * s, rad * s),
                Size(2 * rad * s, 2 * rad * s),
                style = Stroke(.25f * s),
            )
        }
    }

    /**
     * A carbon-film resistor: a beige body with bulged end caps and a slimmer middle, and colour
     * bands that wrap round it, so they are shaded with the body. Warm-tinted when it overheats.
     */
    private fun DrawScope.drawResistorBody(part: Part, c: Offset, s: Float, ctx: RenderCtx) {
        val l = Cal.RESISTOR_BODY_L.toFloat() * s
        val d = Cal.RESISTOR_BODY_D.toFloat() * s
        val hot = ctx.facts[part.id + ".overheating"] == true
        val base = if (hot) Color(0xFFD99464) else Color(0xFFE6D0A4)
        softShadowOval(c, l * .46f, d * .42f, 1.2f, s, .55f)
        val neck = d * .80f
        val capW = l * .26f
        val body =
            Path().apply {
                addOval(Rect(c.x - l / 2, c.y - d / 2, c.x - l / 2 + capW, c.y + d / 2))
                addOval(Rect(c.x + l / 2 - capW, c.y - d / 2, c.x + l / 2, c.y + d / 2))
                addRect(
                    Rect(
                        c.x - l / 2 + capW * .45f,
                        c.y - neck / 2,
                        c.x + l / 2 - capW * .45f,
                        c.y + neck / 2,
                    )
                )
            }
        drawPath(body, roundLit(base, c.y - d / 2, c.y + d / 2))
        val ohms = part.num["ohms"] ?: 470.0
        var v = ohms
        var exp = 0
        while (v >= 100) {
            v /= 10
            exp++
        }
        val digits = v.roundToInt()
        val bands =
            listOf(
                BANDS[(digits / 10).coerceIn(0, 9)],
                BANDS[digits % 10],
                BANDS[exp.coerceIn(0, 9)],
                GOLD,
            )
        val bw = l * .085f
        listOf(-.34f, -.17f, -.02f, .30f).forEachIndexed { i, fx ->
            val x = c.x + fx * l
            val hh = if (kotlin.math.abs(fx) > .26f) d * .94f else neck
            drawRect(
                roundLit(bands[i], c.y - hh / 2, c.y + hh / 2),
                Offset(x - bw / 2, c.y - hh / 2),
                Size(bw, hh),
            )
        }
        drawLine(
            Color.White.copy(alpha = .38f),
            Offset(c.x - l * .40f, c.y - d * .26f),
            Offset(c.x + l * .40f, c.y - d * .26f),
            d * .12f,
            StrokeCap.Round,
        )
    }

    /**
     * A handheld digital multimeter as it sits on a real bench: a yellow rubber holster around a
     * black face, a grey LCD, a rotary selector with its ranges printed around it, and four jacks
     * along the bottom (10A, mA, COM, VΩ). The red lead moves to the mA jack when the dial is on
     * mA, as it must on a real meter.
     */
    private fun DrawScope.drawMeter(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        cam: Camera,
        ctx: RenderCtx,
    ) {
        val b = Cal.METER_BODY
        val tl = cam.toPx(b.x, b.y)
        val size = Size(b.w.toFloat() * s, b.h.toFloat() * s)
        val bumper = CornerRadius(9f * s)
        softShadow(tl, size, 9f * s, 10f, s)
        // Holster: a darker underside, the moulded yellow rubber, a highlight along the lit edge.
        drawRoundRect(HOLSTER.shade(.42f), tl + Offset(0f, 1.8f * s), size, bumper)
        drawRoundRect(
            Brush.linearGradient(
                listOf(HOLSTER.tint(.28f), HOLSTER, HOLSTER.shade(.20f)),
                tl,
                tl + Offset(size.width, size.height),
            ),
            tl,
            size,
            bumper,
        )
        drawRoundRect(
            Color.White.copy(alpha = .22f),
            tl + Offset(.8f * s, .8f * s),
            Size(size.width - 1.6f * s, size.height - 1.6f * s),
            CornerRadius(8f * s),
            style = Stroke(.6f * s),
        )
        for (side in listOf(1.8, b.w - 1.8)) for (i in 0 until 6) {
            val grip = cam.toPx(b.x + side, b.y + 44.0 + i * 3.2)
            drawLine(
                HOLSTER.shade(.32f),
                grip - Offset(.9f * s, 0f),
                grip + Offset(.9f * s, 0f),
                .7f * s,
                StrokeCap.Round,
            )
        }
        // The black face, set into the holster.
        val face = tl + Offset(4f * s, 4.5f * s)
        val faceSize = Size(size.width - 8f * s, size.height - 9f * s)
        drawRoundRect(
            Color(0xFF0B0D0C),
            face - Offset(.5f * s, .5f * s),
            Size(faceSize.width + s, faceSize.height + s),
            CornerRadius(6.5f * s),
        )
        drawRoundRect(
            Brush.verticalGradient(
                listOf(Color(0xFF2A2E2C), METER_FACE),
                face.y,
                face.y + faceSize.height,
            ),
            face,
            faceSize,
            CornerRadius(6f * s),
        )

        // LCD: a recessed grey-green window with annunciators and seven-segment digits.
        val lcd = Cal.METER_LCD
        val lcdTl = cam.toPx(lcd.x, lcd.y)
        val lcdSize = Size(lcd.w.toFloat() * s, lcd.h.toFloat() * s)
        val mode = part.str["mode"] ?: "OFF"
        val reading = (ctx.facts[part.id + ".text"] as? String).orEmpty()
        val glass =
            when {
                mode == "OFF" -> Color(0xFF7D8676)
                reading in listOf("FUSE", "OVER", "PWR") -> Color(0xFFD9B4A4)
                else -> Color(0xFFB9C4A6)
            }
        drawRoundRect(
            Color(0xFF050606),
            lcdTl - Offset(1.4f * s, 1.4f * s),
            Size(lcdSize.width + 2.8f * s, lcdSize.height + 2.8f * s),
            CornerRadius(2.6f * s),
        )
        drawRoundRect(
            Brush.verticalGradient(
                listOf(glass.shade(.10f), glass, glass.tint(.08f)),
                lcdTl.y,
                lcdTl.y + lcdSize.height,
            ),
            lcdTl,
            lcdSize,
            CornerRadius(1.5f * s),
        )
        drawRect(
            Color.White.copy(alpha = .10f),
            lcdTl + Offset(s, s),
            Size(lcdSize.width - 2 * s, lcdSize.height * .28f),
        )
        if (mode != "OFF") {
            val ink = Color(0xFF1C211B)
            label(
                ctx,
                if (mode == "CONT") "•)))" else "DC",
                cam.toPx(lcd.x + 5.5, lcd.y + 3.6),
                3.2f * s,
                ink,
                FontWeight.Bold,
            )
            if (reading.isNotEmpty() && reading.all { it in '0'..'9' || it == '.' || it == '-' }) {
                meterDigits(reading, lcdTl, lcdSize, s)
                val unit =
                    when (mode) {
                        "V" -> "V"
                        "mA" -> "mA"
                        else -> "Ω"
                    }
                label(
                    ctx,
                    unit,
                    cam.toPx(lcd.x + lcd.w - 5.0, lcd.y + lcd.h - 5.0),
                    4.4f * s,
                    ink,
                    FontWeight.SemiBold,
                )
            } else
                label(
                    ctx,
                    reading,
                    cam.toPx(lcd.x + lcd.w / 2, lcd.y + lcd.h / 2),
                    9f * s,
                    ink,
                    mono = true,
                )
        }
        label(
            ctx,
            "DIGITAL MULTIMETER",
            cam.toPx(b.x + b.w / 2, lcd.y + lcd.h + 5.0),
            3.2f * s,
            Color.White.copy(alpha = .72f),
            FontWeight.SemiBold,
        )

        // The ranges printed around the selector. Only four detents work here (OFF, V DC, mA,
        // continuity);
        // the other ranges are printed so the face reads like a real meter.
        val dc = cam.toPx(Cal.METER_DIAL)
        val dr = Cal.METER_DIAL_R.toFloat() * s
        val ring = dr + 6.6f * s
        fun at(deg: Float, r: Float = ring) =
            dc + Offset(cos(deg * PI.toFloat() / 180f), sin(deg * PI.toFloat() / 180f)) * r
        val printed =
            listOf(
                -168f to "600",
                -150f to "20",
                -132f to "2",
                -114f to "200m",
                -66f to "600",
                -48f to "200",
                12f to "200",
                30f to "2k",
                48f to "20k",
                132f to "200",
                168f to "20",
            )
        for ((deg, text) in printed) {
            drawLine(
                Color.White.copy(alpha = .55f),
                at(deg, dr * 1.04f),
                at(deg, dr * 1.16f),
                .45f * s,
            )
            label(ctx, text, at(deg), 3.0f * s, Color.White.copy(alpha = .78f), FontWeight.SemiBold)
        }
        // Each group's heading sits in a corner of the face, clear of the numbers around the dial.
        label(ctx, "V⎓", dc + Offset(-22f * s, -21f * s), 4.4f * s, Color.White, FontWeight.Bold)
        label(
            ctx,
            "V~",
            dc + Offset(22f * s, -22f * s),
            4.4f * s,
            METER_PRINT_YELLOW,
            FontWeight.Bold,
        )
        label(
            ctx,
            "Ω",
            dc + Offset(24f * s, 22f * s),
            4.4f * s,
            METER_PRINT_YELLOW,
            FontWeight.Bold,
        )
        label(ctx, "mA", dc + Offset(-23f * s, 14f * s), 3.8f * s, Color.White, FontWeight.Bold)
        // The working detents, each lit when the knob points at it.
        val modes = listOf("OFF", "V", "mA", "CONT")
        val angles = listOf(-90f, -150f, 150f, 78f)
        val names = listOf("OFF", "20", "200", "•)))")
        val index = modes.indexOf(mode).coerceAtLeast(0)
        modes.indices.forEach { i ->
            val lit = i == index
            if (i == 0 || i == 3)
                label(
                    ctx,
                    names[i],
                    at(angles[i]),
                    3.4f * s,
                    if (lit) METER_PRINT_YELLOW else Color.White.copy(alpha = .82f),
                    FontWeight.Bold,
                )
            if (lit) drawCircle(METER_PRINT_YELLOW, .9f * s, at(angles[i], dr * 1.1f))
        }

        // The knob: a ridged black disc with a raised yellow pointer.
        drawCircle(Color.Black.copy(alpha = .45f), dr * 1.02f, dc + Offset(.6f * s, 1.2f * s))
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFF3A3F3C), Color(0xFF101211)),
                dc - Offset(dr * .3f, dr * .3f),
                dr * 1.3f,
            ),
            dr,
            dc,
        )
        for (i in 0 until 24) {
            val g = i * 15f
            drawLine(Color.White.copy(alpha = .07f), at(g, dr * .86f), at(g, dr * .98f), .5f * s)
        }
        val angle = angles[index]
        val dir = Offset(cos(angle * PI.toFloat() / 180f), sin(angle * PI.toFloat() / 180f))
        val normal = Offset(-dir.y, dir.x)
        val tip = dc + dir * (dr * .88f)
        val tail = dc - dir * (dr * .62f)
        val pointer =
            Path().apply {
                moveTo(tip.x, tip.y)
                val shoulder = dc + dir * (dr * .40f)
                lineTo((shoulder + normal * (dr * .30f)).x, (shoulder + normal * (dr * .30f)).y)
                lineTo((shoulder + normal * (dr * .13f)).x, (shoulder + normal * (dr * .13f)).y)
                lineTo((tail + normal * (dr * .13f)).x, (tail + normal * (dr * .13f)).y)
                lineTo((tail - normal * (dr * .13f)).x, (tail - normal * (dr * .13f)).y)
                lineTo((shoulder - normal * (dr * .13f)).x, (shoulder - normal * (dr * .13f)).y)
                lineTo((shoulder - normal * (dr * .30f)).x, (shoulder - normal * (dr * .30f)).y)
                close()
            }
        translate(.4f * s, .8f * s) { drawPath(pointer, Color.Black.copy(alpha = .5f)) }
        drawPath(
            pointer,
            Brush.linearGradient(
                listOf(METER_PRINT_YELLOW.tint(.25f), METER_PRINT_YELLOW.shade(.12f)),
                tail,
                tip,
            ),
        )

        // The jacks: 10A and mA (fused), COM, and VΩ, each labelled above.
        val redJack = if (mode == "mA") Cal.METER_SOCKET_MA else Cal.METER_SOCKET_RED
        for ((mm, name, red) in
            listOf(
                Triple(Cal.METER_SOCKET_10A, "10A", true),
                Triple(Cal.METER_SOCKET_MA, "mA", true),
                Triple(Cal.METER_SOCKET_BLACK, "COM", false),
                Triple(Cal.METER_SOCKET_RED, "VΩ", true),
            )) {
            val c = cam.toPx(mm)
            label(ctx, name, cam.toPx(mm.x, mm.y - 7.5), 3.4f * s, Color.White, FontWeight.Bold)
            drawCircle(if (red) Color(0xFFB8322A) else Color(0xFF3A3D3B), 4.0f * s, c)
            drawCircle(Color(0xFF070808), 2.7f * s, c)
            drawCircle(metalBrush(c - Offset(s, s), c + Offset(s, s)), 1.0f * s, c)
            if (mm == Cal.METER_SOCKET_10A || mm == Cal.METER_SOCKET_MA)
                label(
                    ctx,
                    "FUSED",
                    cam.toPx(mm.x, mm.y + 6.4),
                    2.6f * s,
                    Color.White.copy(alpha = .6f),
                    FontWeight.SemiBold,
                )
        }

        // The test leads: a shrouded plug in its jack, the cable, and the probe in the hand or at
        // rest.
        for ((pin, socketMm, color) in
            listOf(
                Triple("red", redJack, WIRES.getValue("red")),
                Triple("black", Cal.METER_SOCKET_BLACK, Color(0xFF16181B)),
            )) {
            val socket = cam.toPx(socketMm)
            val tipAt = pins[pin] ?: continue
            val d = socket - tipAt
            val len = max(1f, d.getDistance())
            val u = d / len
            val handleEnd = tipAt + u * min(len * 0.7f, Cal.PROBE_HANDLE.toFloat() * s)
            wire(arc(handleEnd, socket, s), color, 1.6f * s, s)
            // Plug shroud standing in the jack.
            drawCircle(color.shade(.35f), 3.3f * s, socket)
            drawCircle(color, 2.6f * s, socket)
            drawCircle(Color.White.copy(alpha = .25f), 1.0f * s, socket - Offset(.8f * s, .8f * s))
            val fingerGuard = tipAt + u * min(5f * s, len * .35f)
            drawLine(METAL, tipAt, fingerGuard, 0.84f * s, StrokeCap.Round)
            drawLine(color.shade(.3f), fingerGuard, handleEnd, 4.2f * s, StrokeCap.Round)
            drawLine(color, fingerGuard, handleEnd, 3.4f * s, StrokeCap.Round)
            drawCircle(color, 2.7f * s, fingerGuard)
            drawLine(
                Color.White.copy(alpha = .26f),
                fingerGuard,
                handleEnd,
                .7f * s,
                StrokeCap.Round,
            )
        }
    }

    private val DIGIT_SEGMENTS = intArrayOf(63, 6, 91, 79, 102, 109, 125, 7, 127, 111)

    private fun DrawScope.meterDigits(reading: String, origin: Offset, lcd: Size, s: Float) {
        val slots = reading.sumOf { if (it == '.') 0.36 else 1.0 }.toFloat()
        val step = min(7.5f * s, (lcd.width - 15f * s) / slots)
        val y = origin.y + 5f * s
        val height = 12f * s
        var x = origin.x + (lcd.width - 8f * s - step * slots) / 2
        for (char in reading) {
            if (char == '.') {
                drawCircle(LCD_INK, .9f * s, Offset(x, y + height))
                x += step * .36f
                continue
            }
            val w = step * .66f
            val middle = y + height / 2
            val bottom = y + height
            val bits = if (char == '-') 64 else DIGIT_SEGMENTS[char - '0']
            fun segment(bit: Int, a: Offset, b: Offset) {
                if ((bits and (1 shl bit)) != 0) drawLine(LCD_INK, a, b, 1.5f * s, StrokeCap.Round)
            }
            segment(0, Offset(x, y), Offset(x + w, y))
            segment(1, Offset(x + w, y), Offset(x + w, middle))
            segment(2, Offset(x + w, middle), Offset(x + w, bottom))
            segment(3, Offset(x, bottom), Offset(x + w, bottom))
            segment(4, Offset(x, middle), Offset(x, bottom))
            segment(5, Offset(x, y), Offset(x, middle))
            segment(6, Offset(x, middle), Offset(x + w, middle))
            x += step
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

    /**
     * The LED is drawn from a slight angle, as it looks standing in a breadboard: the dome sits
     * above the two holes and two legs run down into them. The longer leg is the anode (+) and has
     * the usual bend; the rim has a flat edge on the cathode (−) side. The legs follow the pins, so
     * flipping the part swaps them.
     */
    private fun ledDome(a: Offset, k: Offset, s: Float, inTray: Boolean): Offset =
        mid(a, k) + Offset(0f, (if (inTray) -LED_LIFT / 2 else -LED_LIFT).toFloat() * s)

    private fun DrawScope.drawLed(
        part: Part,
        a0: Offset,
        k0: Offset,
        s: Float,
        ctx: RenderCtx,
        inTray: Boolean,
    ) {
        // In the tray the whole part is centred on its tile; on the bench the legs end exactly in
        // the holes.
        val shift = if (inTray) Offset(0f, (LED_LIFT / 2).toFloat() * s) else Offset.Zero
        val a = a0 + shift
        val k = k0 + shift
        val dead = part.flag("dead")
        val base =
            if (dead) Color(0xFF4A302A)
            else (LED_COLORS[part.str["color"]] ?: LED_COLORS.getValue("red"))
        val r = Cal.LED_R.toFloat() * s
        val c = ledDome(a0, k0, s, inTray) + shift
        val side = if (k.x >= a.x) 1f else -1f // which way the cathode (flat side) faces
        val rimY = c.y + r * 0.55f

        // Legs. The anode is the longer leg, so once it is pushed into the board it carries a bend.
        if (!inTray) {
            seat(a, s)
            seat(k, s)
        }
        val knee = Offset(a.x - side * 0.9f * s, (rimY + a.y) / 2f)
        leg(
            Path().apply {
                moveTo(c.x - side * r * 0.42f, rimY)
                lineTo(knee.x, knee.y)
                lineTo(a.x, a.y)
            },
            s,
        )
        leg(Offset(c.x + side * r * 0.42f, rimY), k, s)

        val lit = if (dead || inTray) 0f else fact(ctx, part.id + ".brightness").coerceIn(0f, 1f)
        ledEpoxy(c, r, s, base, side, lit, frame = true, dead = dead)

        // A small + beside the long leg once the bench is large enough to read it.
        if (!inTray && s > 3.2f)
            label(ctx, "+", Offset(knee.x - side * 1.3f * s, knee.y), 2.2f * s, RAIL_RED)
    }

    /**
     * An LED's epoxy body seen from slightly above: the flange with its flat on the cathode side,
     * the cylinder and the round top, lit from the upper left. In a clear LED the lead frame shows
     * through: the small post on the anode side and the larger anvil cup that holds the chip on the
     * cathode side, the same cue people use to tell the legs apart on a real one. [lit] (0 to 1)
     * brightens the whole body.
     */
    private fun DrawScope.ledEpoxy(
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
     * A common-cathode RGB LED: a milky, diffused dome on four legs, the longest (bent) one the
     * shared cathode.
     */
    private fun DrawScope.drawRgb(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        ctx: RenderCtx,
        inTray: Boolean,
    ) {
        val order = listOf("red", "cathode", "green", "blue")
        val shift = if (inTray) Offset(0f, (LED_LIFT / 2).toFloat() * s) else Offset.Zero
        val at = order.map { (pins[it] ?: return) + shift }
        val mid =
            Offset(
                at.sumOf { it.x.toDouble() }.toFloat() / 4,
                at.sumOf { it.y.toDouble() }.toFloat() / 4,
            )
        val r = Cal.LED_R.toFloat() * s * 1.12f
        val c = mid + Offset(0f, (if (inTray) -LED_LIFT / 2 else -LED_LIFT).toFloat() * s)
        val rimY = c.y + r * 0.55f
        val bw = r * 1.7f
        if (!inTray) at.forEach { seat(it, s) }
        at.forEachIndexed { i, p ->
            val topX = c.x + (i - 1.5f) * bw * .22f
            if (order[i] == "cathode") {
                val knee = Offset(p.x - .9f * s, (rimY + p.y) / 2f)
                leg(
                    Path().apply {
                        moveTo(topX, rimY)
                        lineTo(knee.x, knee.y)
                        lineTo(p.x, p.y)
                    },
                    s,
                )
            } else leg(Offset(topX, rimY), p, s)
        }
        val rr = fact(ctx, part.id + ".red.brightness")
        val gg = fact(ctx, part.id + ".green.brightness")
        val bb = fact(ctx, part.id + ".blue.brightness")
        val lit = if (inTray) 0f else max(rr, max(gg, bb)).coerceIn(0f, 1f)
        val milky = Color(0xFFE9ECEF)
        val base =
            if (lit > 0.01f) lerp(milky, mix(rr, gg * 0.9f, bb), (lit * 0.8f).coerceIn(0f, 0.8f))
            else milky
        ledEpoxy(c, r, s, base, 1f, lit * .4f, frame = false)
    }

    private fun DrawScope.glow(c: Offset, b: Float, color: Color, s: Float) {
        if (b <= 0.01f) return
        val radius = (2f + 6f * b) * s
        drawCircle(
            Brush.radialGradient(
                listOf(
                    Color.White.copy(alpha = min(.55f, b * 0.45f)),
                    color.copy(alpha = min(0.7f, b * 0.55f)),
                    color.copy(alpha = 0f),
                ),
                c,
                radius,
            ),
            radius,
            c,
            blendMode = BlendMode.Plus,
        )
        val spill = (5f + 10f * b) * s
        drawCircle(
            Brush.radialGradient(
                listOf(color.copy(alpha = min(0.4f, b * 0.3f)), color.copy(alpha = 0f)),
                c,
                spill,
            ),
            spill,
            c,
        )
    }

    // ---------------------------------------------------------------- cards and chips

    private fun cells(card: JsonElement, rect: Rect): List<Pair<String, Rect>> {
        val symbols = card["symbols"].strings()
        val top = rect.top + rect.height * 0.16f
        val cw = rect.width / 2
        val ch = (rect.bottom - top) / max(1, (symbols.size + 1) / 2)
        return symbols.mapIndexed { i, sName ->
            "symbol:$sName" to
                Rect(
                    rect.left + (i % 2) * cw,
                    top + (i / 2) * ch,
                    rect.left + (i % 2 + 1) * cw,
                    top + (i / 2 + 1) * ch,
                )
        }
    }

    override fun cardTargets(card: JsonElement, rect: Rect): List<Pair<String, Rect>> =
        if (card["type"].str() == "diagram") cells(card, rect) else emptyList()

    override fun DrawScope.drawCard(
        card: JsonElement,
        rect: Rect,
        highlight: String,
        ctx: RenderCtx,
    ) {
        drawRoundRect(
            Color.Black.copy(alpha = 0.3f),
            rect.topLeft + Offset(rect.width * 0.02f, rect.width * 0.035f),
            rect.size,
            CornerRadius(rect.width * 0.05f),
        )
        drawRoundRect(Ink.paper, rect.topLeft, rect.size, CornerRadius(rect.width * 0.05f))
        val u = rect.width / 40f
        if (card["type"].str() == "colorcode") {
            label(
                ctx,
                "COLOUR CODE",
                Offset(rect.center.x, rect.top + 3.5f * u),
                2.6f * u,
                Ink.muted,
            )
            for (i in 0..9) {
                val x = rect.left + (if (i < 5) 5f else 23f) * u
                val y = rect.top + (9f + (i % 5) * 7.4f) * u
                drawRoundRect(BANDS[i], Offset(x, y), Size(7f * u, 5f * u), CornerRadius(u))
                if (i == 9 || i == 4)
                    drawRoundRect(
                        Ink.line,
                        Offset(x, y),
                        Size(7f * u, 5f * u),
                        CornerRadius(u),
                        style = Stroke(0.3f * u),
                    )
                label(ctx, i.toString(), Offset(x + 10.5f * u, y + 2.5f * u), 4f * u, Ink.ink)
            }
            return
        }
        label(ctx, "CIRCUIT", Offset(rect.center.x, rect.top + 3.5f * u), 2.6f * u, Ink.muted)
        for ((id, r) in cells(card, rect)) {
            val c = r.center
            val k = min(r.width, r.height) / 16f
            val stroke = 0.85f * k
            if (id == highlight)
                drawRoundRect(
                    Ink.pop,
                    r.topLeft + Offset(k, k),
                    Size(r.width - 2 * k, r.height - 2 * k),
                    CornerRadius(2 * k),
                    style = Stroke(0.9f * k),
                )
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
                drawLine(
                    Ink.ink,
                    c + Offset(x1 * k, y1 * k),
                    c + Offset(x2 * k, y2 * k),
                    stroke,
                    StrokeCap.Round,
                )
            line(-6f, 0f, -3f, 0f)
            line(3f, 0f, 6f, 0f)
            when (id.substringAfter(':')) {
                "battery" -> {
                    line(-3f, 0f, -1f, 0f)
                    line(1f, 0f, 3f, 0f)
                    line(-1f, -3.5f, -1f, 3.5f)
                    line(1f, -1.8f, 1f, 1.8f)
                }
                "switch" -> {
                    line(-3f, 0f, 2.6f, -2.6f)
                    drawCircle(Ink.ink, 0.6f * k, c + Offset(-3f * k, 0f))
                    drawCircle(Ink.ink, 0.6f * k, c + Offset(3f * k, 0f))
                }
                "resistor" -> {
                    val xs = listOf(-3f, -2.25f, -0.75f, 0.75f, 2.25f, 3f)
                    val ys = listOf(0f, -2f, 2f, -2f, 2f, 0f)
                    for (i in 0 until 5) line(xs[i], ys[i], xs[i + 1], ys[i + 1])
                }
                "led" -> {
                    line(-3f, 0f, -1.6f, 0f)
                    line(1.6f, 0f, 3f, 0f)
                    line(-1.6f, -2.2f, -1.6f, 2.2f)
                    line(-1.6f, -2.2f, 1.6f, 0f)
                    line(-1.6f, 2.2f, 1.6f, 0f)
                    line(1.6f, -2.2f, 1.6f, 2.2f)
                    line(0.6f, -3f, 2.2f, -4.6f)
                    line(2.4f, -2.4f, 4f, -4f)
                }
            }
            label(
                ctx,
                id.substringAfter(':').uppercase(),
                Offset(c.x, r.bottom - 2.2f * k),
                1.9f * k,
                Ink.muted,
            )
        }
    }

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
