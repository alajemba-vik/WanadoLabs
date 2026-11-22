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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.wanadolabs.core.json.J
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.strings
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.RectMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.electronics.BenchCalibration as Cal
import com.wanadolabs.fields.electronics.sim.Breadboard
import com.wanadolabs.fields.electronics.sim.CircuitSolver
import com.wanadolabs.fields.electronics.sim.Nets
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.theme.Fonts
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.utils.ohmsLabel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Draws the breadboard, the electronic parts and their effects. All sizes come in as pixels per millimetre. */
object ElectronicsRenderer : FieldRenderer {
    override val workspaceName = "Breadboard"
    override val workspaceBounds = RectMm(0.0, 0.0, Breadboard.WIDTH, Breadboard.HEIGHT)
    override val cardRect = Cal.CARD
    override val chipPos = Cal.CHIP
    private const val BATTERY_IMAGE = "electronics-p1/parts/battery.png"

    private val BOARD = Color(0xFFEDEBE6)
    private val BOARD_EDGE = Color(0xFFCFCCC4)
    private val HOLE = Color(0xFF2B2B2E)
    private val METAL = Color(0xFFC3C8D0)
    private val METAL_DARK = Color(0xFF8D949E)
    private val BODY = Color(0xFF22262D)
    private val WIRES = mapOf(
        "yellow" to Color(0xFFE3B622), "green" to Color(0xFF2F9E5B), "white" to Color(0xFFE8E8E8),
        "black" to Color(0xFF22262D), "red" to Color(0xFFD3312B)
    )
    private val BANDS = listOf(
        Color(0xFF141414), Color(0xFF7B4A2A), Color(0xFFD12B2B), Color(0xFFEF7D1A), Color(0xFFF2D21B),
        Color(0xFF2E9E4F), Color(0xFF2B5FD1), Color(0xFF7D3FC0), Color(0xFF8A8A8A), Color(0xFFF2F2F2)
    )
    private val GOLD = Color(0xFFC9A43A)
    private val LED_COLORS = mapOf("red" to Color(0xFFE02A22), "green" to Color(0xFF2FBF5B), "blue" to Color(0xFF2E6BFF), "yellow" to Color(0xFFF2D21B), "white" to Color(0xFFF2F2F2))

    override fun imageKeys(scene: Scene): List<String> = listOf(BATTERY_IMAGE)

    // A jumper is a lead resting on the board. Its insulated curve must pass behind LEDs, resistors
    // and controls even when it was added to the scene after them. The connector also contains its
    // two trailing battery leads. The multimeter sits beside the board and its probes share that layer.
    override fun partRenderLayer(part: Part): Int = when (part.type) {
        "jumper", "connector", "meter" -> 0
        else -> 1
    }

    // ---------------------------------------------------------------- helpers

    private class Curve(val a: Offset, val c1: Offset, val c2: Offset, val b: Offset) {
        fun path() = Path().apply { moveTo(a.x, a.y); cubicTo(c1.x, c1.y, c2.x, c2.y, b.x, b.y) }
    }

    /** A wire that bows toward the near side of the board, like a jumper resting on it rather than floating above it. */
    private fun arc(a: Offset, b: Offset, s: Float): Curve {
        val d = b - a
        val len = max(1f, d.getDistance())
        var n = Offset(-d.y / len, d.x / len)
        // Screen y grows downwards. The previous rule forced every jumper to bow upwards, exposing a
        // very obvious cut metal end at each socket. Bow them down toward the bench and cover the last
        // fraction with the socket rim so the lead reads as inserted into the board.
        if (n.y < 0 || (n.y == 0f && n.x < 0)) n = Offset(-n.x, -n.y)
        val lift = min(len * Cal.JUMPER_LIFT.toFloat(), 9f * s)
        return Curve(a, a + d * 0.25f + n * lift, a + d * 0.75f + n * lift, b)
    }

    private fun DrawScope.wire(c: Curve, color: Color, width: Float, s: Float) {
        val p = c.path()
        translate(0.25f * s, 0.45f * s) { drawPath(p, Color.Black.copy(alpha = 0.28f), style = Stroke(width, cap = StrokeCap.Round)) }
        drawPath(p, color, style = Stroke(width, cap = StrokeCap.Round))
        translate(-0.12f * s, -0.18f * s) {
            drawPath(p, Color.White.copy(alpha = 0.19f), style = Stroke(width * 0.24f, cap = StrokeCap.Round))
        }
    }

    private fun DrawScope.leadEnd(at: Offset, along: Offset, s: Float, jacket: Color, seated: Boolean) {
        val delta = along - at
        val axis = delta / delta.getDistance().coerceAtLeast(1f)
        val shoulder = at + axis * (if (seated) .30f else 1.65f) * s
        drawLine(jacket, shoulder, shoulder + axis * (1.65f * s), 1.75f * s, StrokeCap.Round)
        if (seated) {
            drawCircle(jacket, .55f * s, at)
        } else {
            drawLine(METAL_DARK, at, shoulder, .70f * s, StrokeCap.Round)
            drawLine(METAL, at, at + axis * (1.1f * s), .53f * s, StrokeCap.Round)
        }
    }

    private fun DrawScope.box(center: Offset, w: Float, h: Float, color: Color, radius: Float, shadow: Float = 0f) {
        val tl = Offset(center.x - w / 2, center.y - h / 2)
        if (shadow > 0) drawRoundRect(Color.Black.copy(alpha = 0.28f), tl + Offset(shadow * 0.5f, shadow), Size(w, h), CornerRadius(radius))
        drawRoundRect(color, tl, Size(w, h), CornerRadius(radius))
    }

    private fun DrawScope.label(ctx: RenderCtx, text: String, center: Offset, px: Float, color: Color, weight: FontWeight = FontWeight.Bold, mono: Boolean = false) {
        if (px < 5f || text.isEmpty()) return
        val layout = ctx.measurer.measure(text, TextStyle(color = color, fontSize = px.toSp(), fontWeight = weight, fontFamily = if (mono) Fonts.readout else Fonts.body))
        drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
    }

    private fun mid(a: Offset, b: Offset) = (a + b) / 2f
    private fun center(pins: Map<String, Offset>): Offset {
        var x = 0f; var y = 0f
        for (p in pins.values) { x += p.x; y += p.y }
        val n = max(1, pins.size)
        return Offset(x / n, y / n)
    }

    /** The colour an RGB LED shows for three channel brightnesses. Also used for the target chip. */
    fun mix(r: Float, g: Float, b: Float): Color {
        val m = max(max(r, g), max(b, 0.001f))
        val k = min(1f, m) / m
        return Color((r * k).coerceIn(0f, 1f), (g * k).coerceIn(0f, 1f), (b * k).coerceIn(0f, 1f))
    }

    private fun fact(ctx: RenderCtx, key: String): Float = ((ctx.facts[key] as? Number)?.toFloat()) ?: 0f

    // ---------------------------------------------------------------- workspace

    override fun DrawScope.drawWorkspace(cam: Camera, scene: Scene, ctx: RenderCtx) {
        val s = cam.scale
        // Battery
        val bTl = cam.toPx(Breadboard.BAT_X, Breadboard.BAT_Y)
        val bSize = Size(Breadboard.BAT_W.toFloat() * s, Breadboard.BAT_H.toFloat() * s)
        drawRoundRect(Color.Black.copy(alpha = 0.3f), bTl + Offset(1.2f * s, 2f * s), bSize, CornerRadius(1.5f * s))
        val img = ctx.images[BATTERY_IMAGE]
        if (img != null) {
            drawImage(img, dstOffset = IntOffset(bTl.x.roundToInt(), bTl.y.roundToInt()), dstSize = IntSize(bSize.width.roundToInt(), bSize.height.roundToInt()))
        } else {
            drawRoundRect(BODY, bTl, bSize, CornerRadius(1.5f * s))
            drawRoundRect(Color(0xFFE8862E), bTl, Size(bSize.width, bSize.height * 0.28f), CornerRadius(1.5f * s))
            drawCircle(METAL, 2.2f * s, cam.toPx(Breadboard.BAT_PLUS))
            drawCircle(METAL_DARK, 3f * s, cam.toPx(Breadboard.BAT_MINUS))
            label(ctx, "9V", cam.toPx(Breadboard.BAT_X + Breadboard.BAT_W / 2, Breadboard.BAT_Y + Breadboard.BAT_H * 0.62), 7f * s, Ink.paper)
        }
        // Board
        val tl = cam.toPx(0.0, 0.0)
        val size = Size(Breadboard.WIDTH.toFloat() * s, Breadboard.HEIGHT.toFloat() * s)
        drawRoundRect(Color.Black.copy(alpha = 0.3f), tl + Offset(1f * s, 1.8f * s), size, CornerRadius(1.5f * s))
        drawRoundRect(BOARD_EDGE, tl + Offset(0f, 1.2f * s), size, CornerRadius(1.5f * s))
        drawRoundRect(BOARD, tl, size, CornerRadius(1.5f * s))
        val gTop = cam.toPx(0.0, 26.3)
        drawRect(Color(0xFFDAD7CF), gTop, Size(size.width, 2.4f * s))
        fun rail(y: Double, color: Color) = drawLine(color, cam.toPx(Breadboard.colX(2) - 1.0, y), cam.toPx(Breadboard.colX(30) + 1.0, y), 0.35f * s)
        rail(2.9, Color(0xFFD3312B)); rail(8.7, Color(0xFF2B5FD1)); rail(46.3, Color(0xFFD3312B)); rail(52.1, Color(0xFF2B5FD1))
        val hs = 1.0f * s
        for (socket in Breadboard.all()) {
            val p = cam.toPx(Breadboard.pos(socket)!!)
            drawRect(HOLE, Offset(p.x - hs / 2, p.y - hs / 2), Size(hs, hs))
        }
        if (s > 3.2f) {
            val grey = Color(0xFF8A8A8F)
            for (c in listOf(1, 5, 10, 15, 20, 25, 30)) {
                label(ctx, c.toString(), cam.toPx(Breadboard.colX(c), 10.9), 1.7f * s, grey, FontWeight.Medium)
                label(ctx, c.toString(), cam.toPx(Breadboard.colX(c), 44.1), 1.7f * s, grey, FontWeight.Medium)
            }
            for (row in Breadboard.UPPER + Breadboard.LOWER) {
                val y = Breadboard.ROW_Y.getValue(row)
                label(ctx, row, cam.toPx(1.7, y), 1.7f * s, grey, FontWeight.Medium)
                label(ctx, row, cam.toPx(Breadboard.WIDTH - 1.7, y), 1.7f * s, grey, FontWeight.Medium)
            }
            label(ctx, "+", cam.toPx(1.9, 4.53), 2.2f * s, Color(0xFFD3312B)); label(ctx, "−", cam.toPx(1.9, 7.07), 2.2f * s, Color(0xFF2B5FD1))
            label(ctx, "+", cam.toPx(1.9, 47.93), 2.2f * s, Color(0xFFD3312B)); label(ctx, "−", cam.toPx(1.9, 50.47), 2.2f * s, Color(0xFF2B5FD1))
        }
    }

    override fun DrawScope.drawConnections(cam: Camera, scene: Scene, ctx: RenderCtx) {
        val s = cam.scale
        val nets = Nets.build(scene)
        val live = nets.find("BAT+")
        val w = 1.5f * s
        fun strip(a: String, b: String, group: String) {
            val color = if (nets.find(group) == live) Ink.pop else Ink.brand
            drawLine(color.copy(alpha = 0.55f), cam.toPx(Breadboard.pos(a)!!), cam.toPx(Breadboard.pos(b)!!), w, StrokeCap.Round)
        }
        for (r in Breadboard.RAILS) strip("$r:2", "$r:30", r)
        for (c in 1..Breadboard.COLUMNS) { strip("A:$c", "E:$c", "U$c"); strip("F:$c", "J:$c", "L$c") }
    }

    // ---------------------------------------------------------------- parts

    override fun DrawScope.drawPart(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?, ctx: RenderCtx) {
        when (part.type) {
            "jumper" -> {
                val a = pins["a"] ?: return; val b = pins["b"] ?: return
                val color = WIRES[part.str["color"]] ?: WIRES.getValue("yellow")
                val cable = arc(a, b, s)
                wire(cable, color, Cal.WIRE.toFloat() * s, s)
                leadEnd(a, cable.c1, s, color, cam != null && part.pins["a"] != null)
                leadEnd(b, cable.c2, s, color, cam != null && part.pins["b"] != null)
            }
            "connector" -> {
                val cap = pins["cap"] ?: return
                val w = Cal.CAP_W.toFloat() * s; val h = Cal.CAP_H.toFloat() * s
                for ((pin, y) in listOf("red" to -.2f, "black" to .2f)) {
                    val end = pins[pin] ?: continue
                    val color = WIRES.getValue(pin)
                    val cable = arc(cap + Offset(w * .3f, h * y), end, s)
                    wire(cable, color, 1.5f * s, s)
                    leadEnd(end, cable.c2, s, color, cam != null && part.pins[pin] != null)
                }
                box(cap, w, h, BODY, 1.6f * s, 1.2f * s)
                drawCircle(METAL_DARK, 2.4f * s, cap + Offset(-w * 0.27f, 0f)); drawCircle(METAL, 3.1f * s, cap + Offset(w * 0.25f, 0f), style = Stroke(0.7f * s))
            }
            "resistor" -> {
                val a = pins["a"] ?: return; val b = pins["b"] ?: return
                drawLine(METAL, a, b, Cal.LEAD.toFloat() * s, StrokeCap.Round)
                val c = mid(a, b)
                val l = Cal.RESISTOR_BODY_L.toFloat() * s; val d = Cal.RESISTOR_BODY_D.toFloat() * s
                val hot = ctx.facts[part.id + ".overheating"] == true
                box(c, l, d, if (hot) Color(0xFFE0A07A) else Color(0xFFD9BD8F), d * 0.45f, 0.5f * s)
                val ohms = part.num["ohms"] ?: 470.0
                var v = ohms; var exp = 0
                while (v >= 100) { v /= 10; exp++ }
                val digits = v.roundToInt()
                val bands = listOf(BANDS[(digits / 10).coerceIn(0, 9)], BANDS[digits % 10], BANDS[exp.coerceIn(0, 9)])
                val bw = l * 0.085f
                bands.forEachIndexed { i, col -> drawRect(col, Offset(c.x - l * 0.34f + i * l * 0.15f, c.y - d / 2), Size(bw, d)) }
                drawRect(GOLD, Offset(c.x + l * 0.27f, c.y - d / 2), Size(bw, d))
                drawRect(Color.White.copy(alpha = 0.22f), Offset(c.x - l / 2 + d * 0.3f, c.y - d * 0.32f), Size(l - d * 0.6f, d * 0.2f))
            }
            "led" -> {
                val a = pins["anode"] ?: return; val k = pins["cathode"] ?: return
                val c = mid(a, k)
                val dead = part.flag("dead")
                val base = if (dead) Color(0xFF3A2A26) else (LED_COLORS[part.str["color"]] ?: LED_COLORS.getValue("red"))
                val r = Cal.LED_R.toFloat() * s
                drawCircle(Color.Black.copy(alpha = 0.3f), r, c + Offset(0.5f * s, 0.9f * s))
                drawCircle(base.copy(alpha = 1f).let { Color(it.red * 0.7f, it.green * 0.7f, it.blue * 0.7f) }, r, c)
                // The flat edge of the rim marks the cathode side, as on a real LED.
                val side = if (k.x >= a.x) 1f else -1f
                drawCircle(base, r * 0.84f, c)
                drawLine(Color.Black.copy(alpha = 0.35f), c + Offset(side * r * 0.93f, -r * 0.45f), c + Offset(side * r * 0.93f, r * 0.45f), 0.35f * s)
                drawCircle(Color.White.copy(alpha = if (dead) 0.08f else 0.45f), r * 0.28f, c + Offset(-r * 0.3f, -r * 0.32f))
            }
            "rgb" -> {
                val c = center(pins)
                val r = Cal.LED_R.toFloat() * s
                for (p in pins.values) drawLine(METAL, p, c, Cal.LEAD.toFloat() * s, StrokeCap.Round)
                drawCircle(Color.Black.copy(alpha = 0.3f), r, c + Offset(0.5f * s, 0.9f * s))
                drawCircle(Color(0xFFB9BEC6), r, c); drawCircle(Color(0xFFE9ECF1), r * 0.84f, c)
                drawCircle(Color.White.copy(alpha = 0.7f), r * 0.28f, c + Offset(-r * 0.3f, -r * 0.32f))
            }
            "switch" -> {
                val c = pins["p2"] ?: return
                box(c, 8.6f * s, 4.4f * s, Color(0xFFB7BDC6), 0.5f * s, 0.6f * s)
                drawRect(Color(0xFF7E8690), Offset(c.x - 3.2f * s, c.y - 0.9f * s), Size(6.4f * s, 1.8f * s))
                box(c + Offset(if (part.flag("pos")) 1.6f * s else -1.6f * s, 0f), 2.6f * s, 2.6f * s, BODY, 0.4f * s)
            }
            "button" -> {
                val c = center(pins)
                for (p in pins.values) drawLine(METAL, p, c, Cal.LEAD.toFloat() * s, StrokeCap.Round)
                box(c, 6.2f * s, 6.2f * s, BODY, 0.6f * s, 0.6f * s)
                box(c, 5.2f * s, 5.2f * s, Color(0xFFAEB4BD), 0.4f * s)
                val down = part.flag("pressed")
                drawCircle(if (down) Color(0xFF14171C) else Color(0xFF2E333B), (if (down) 1.55f else 1.8f) * s, c)
            }
            "pot" -> {
                val p2 = pins["p2"] ?: return
                val c = p2 + Offset(0f, -3.2f * s)
                box(c, 9.5f * s, 9.5f * s, Color(0xFF2F5FD0), 0.8f * s, 0.7f * s)
                drawCircle(Color(0xFFF2F2F2), 3.6f * s, c)
                val ang = ((-225.0 + (part.num["p"] ?: 0.5) * 270.0) * PI / 180.0).toFloat()
                drawLine(BODY, c, c + Offset(cos(ang), sin(ang)) * (3.2f * s), 0.7f * s, StrokeCap.Round)
                drawCircle(BODY, 0.6f * s, c)
            }
            "meter" -> if (cam != null) drawMeter(part, pins, s, cam, ctx)
        }
    }

    private fun DrawScope.drawMeter(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera, ctx: RenderCtx) {
        val b = Cal.METER_BODY
        val tl = cam.toPx(b.x, b.y)
        val size = Size(b.w.toFloat() * s, b.h.toFloat() * s)
        val bumper = CornerRadius(8f * s)
        drawRoundRect(Color.Black.copy(alpha = 0.24f), tl + Offset(1.9f * s, 2.7f * s), size, bumper)
        drawRoundRect(Ink.forestEdge, tl + Offset(0f, 1.2f * s), size, bumper)
        drawRoundRect(
            Brush.linearGradient(listOf(Color(0xFF61917E), Ink.forest, Ink.forestEdge), tl, tl + Offset(size.width, size.height)),
            tl, size, bumper
        )
        val panel = tl + Offset(4f * s, 4f * s)
        drawRoundRect(Color(0xFF222925), panel, Size(size.width - 8f * s, size.height - 8f * s), CornerRadius(5f * s))
        for (side in listOf(2.0, b.w - 2.0)) for (i in 0 until 5) {
            val grip = cam.toPx(b.x + side, b.y + 42.0 + i * 3.0)
            drawLine(Ink.forestEdge, grip - Offset(1.05f * s, 0f), grip + Offset(1.05f * s, 0f), .75f * s, StrokeCap.Round)
        }
        val lcd = Cal.METER_LCD
        val lcdTl = cam.toPx(lcd.x, lcd.y)
        val lcdSize = Size(lcd.w.toFloat() * s, lcd.h.toFloat() * s)
        val mode = part.str["mode"] ?: "OFF"
        val reading = (ctx.facts[part.id + ".text"] as? String).orEmpty()
        val face = when {
            mode == "OFF" -> Color(0xFF87947A)
            reading in listOf("FUSE", "OVER", "PWR") -> Ink.brandLight
            else -> Ink.lcd
        }
        drawRoundRect(Color(0xFF111815), lcdTl - Offset(s, s), Size(lcdSize.width + 2 * s, lcdSize.height + 2 * s), CornerRadius(2.5f * s))
        drawRoundRect(Brush.verticalGradient(listOf(face, face.copy(alpha = .82f)), lcdTl.y, lcdTl.y + lcdSize.height), lcdTl, lcdSize, CornerRadius(1.5f * s))
        if (mode != "OFF") {
            if (reading.isNotEmpty() && reading.all { it in '0'..'9' || it == '.' || it == '-' }) {
                meterDigits(reading, lcdTl, lcdSize, s)
                val unit = when (mode) { "V" -> "V"; "mA" -> "mA"; else -> "Ω" }
                label(ctx, unit, cam.toPx(lcd.x + lcd.w - 6.0, lcd.y + 16.0), 4.4f * s, Ink.forestEdge, FontWeight.SemiBold)
            } else label(ctx, reading, cam.toPx(lcd.x + lcd.w / 2, lcd.y + lcd.h / 2), 9f * s, Ink.forestEdge, mono = true)
        }
        label(ctx, "DIGITAL MULTIMETER", cam.toPx(b.x + b.w / 2, lcd.y + lcd.h + 6.0), 3.6f * s, Ink.paper, FontWeight.SemiBold)
        val dc = cam.toPx(Cal.METER_DIAL); val dr = Cal.METER_DIAL_R.toFloat() * s
        drawCircle(Color(0xFF101613), dr * 1.04f, dc + Offset(0f, .8f * s))
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF4E5C54), Color(0xFF303934)), dc.y - dr, dc.y + dr), dr * .94f, dc)
        val modes = listOf("OFF", "V DC", "mA DC", "♪")
        val index = listOf("OFF", "V", "mA", "CONT").indexOf(mode).coerceAtLeast(0)
        modes.forEachIndexed { i, m ->
            val a = ((-225.0 + i * 90.0) * PI / 180.0).toFloat()
            label(ctx, m, dc + Offset(cos(a), sin(a)) * (dr + 6.2f * s), 4.3f * s, if (i == index) Ink.glow else Ink.paper.copy(alpha = 0.82f))
        }
        val a = ((-225.0 + index * 90.0) * PI / 180.0).toFloat()
        val direction = Offset(cos(a), sin(a))
        drawLine(Color(0xFF202824), dc - direction * (dr * .55f), dc + direction * (dr * .72f), 7f * s, StrokeCap.Round)
        drawLine(Color(0xFF65736A), dc - direction * (dr * .50f), dc + direction * (dr * .67f), 4.8f * s, StrokeCap.Round)
        drawLine(Ink.glow, dc + direction * (dr * .26f), dc + direction * (dr * .72f), 1.4f * s, StrokeCap.Round)
        for ((pin, socketMm, color) in listOf(Triple("red", Cal.METER_SOCKET_RED, WIRES.getValue("red")), Triple("black", Cal.METER_SOCKET_BLACK, Color(0xFF0E1014)))) {
            val socket = cam.toPx(socketMm)
            label(ctx, if (pin == "black") "COM" else "V / mA", cam.toPx(socketMm.x, socketMm.y - 8.5), 4f * s, Ink.paper, FontWeight.SemiBold)
            drawCircle(Ink.nightLine, 4.1f * s, socket)
            drawCircle(color, 3.3f * s, socket)
            val tipAt = pins[pin] ?: continue
            val d = socket - tipAt
            val len = max(1f, d.getDistance())
            val u = d / len
            val handleEnd = tipAt + u * min(len * 0.7f, Cal.PROBE_HANDLE.toFloat() * s)
            wire(arc(handleEnd, socket, s), color, 1.6f * s, s)
            drawLine(Color(0xFF101613), socket, socket - u * (3.5f * s), 3.1f * s, StrokeCap.Round)
            val fingerGuard = tipAt + u * min(5f * s, len * .35f)
            drawLine(METAL, tipAt, fingerGuard, 0.84f * s, StrokeCap.Round)
            drawLine(color, fingerGuard, handleEnd, 3.8f * s, StrokeCap.Round)
            drawCircle(color, 2.7f * s, fingerGuard)
            drawLine(Color.White.copy(alpha = .24f), fingerGuard, handleEnd, .75f * s, StrokeCap.Round)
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
                drawCircle(Ink.forestEdge, .82f * s, Offset(x, y + height))
                x += step * .36f
                continue
            }
            val w = step * .66f
            val middle = y + height / 2
            val bottom = y + height
            val bits = if (char == '-') 64 else DIGIT_SEGMENTS[char - '0']
            fun segment(bit: Int, a: Offset, b: Offset) {
                if ((bits and (1 shl bit)) != 0) drawLine(Ink.forestEdge, a, b, 1.35f * s, StrokeCap.Round)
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

    override fun DrawScope.drawEffects(part: Part, pins: Map<String, Offset>, s: Float, ctx: RenderCtx) {
        if (part.inTray) return
        when (part.type) {
            "led" -> {
                val a = pins["anode"] ?: return; val k = pins["cathode"] ?: return
                var b = fact(ctx, part.id + ".brightness")
                if (ctx.facts[part.id + ".status"] == "BURNING") b *= 1f + 0.5f * sin(ctx.timeSec * 36f)
                glow(mid(a, k), b, LED_COLORS[part.str["color"]] ?: LED_COLORS.getValue("red"), s)
            }
            "rgb" -> {
                val r = fact(ctx, part.id + ".red.brightness"); val g = fact(ctx, part.id + ".green.brightness"); val bl = fact(ctx, part.id + ".blue.brightness")
                glow(center(pins), max(r, max(g, bl)), mix(r, g * 0.9f, bl), s)
            }
        }
    }

    private fun DrawScope.glow(c: Offset, b: Float, color: Color, s: Float) {
        if (b <= 0.01f) return
        val radius = (2f + 6f * b) * s
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = min(1f, b * 0.8f)), color.copy(alpha = min(0.8f, b * 0.6f)), color.copy(alpha = 0f)), c, radius),
            radius, c, blendMode = BlendMode.Plus
        )
        val spill = (5f + 10f * b) * s
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = min(0.4f, b * 0.3f)), color.copy(alpha = 0f)), c, spill), spill, c)
    }

    // ---------------------------------------------------------------- cards and chips

    private fun cells(card: J, rect: Rect): List<Pair<String, Rect>> {
        val symbols = card["symbols"].strings()
        val top = rect.top + rect.height * 0.16f
        val cw = rect.width / 2; val ch = (rect.bottom - top) / max(1, (symbols.size + 1) / 2)
        return symbols.mapIndexed { i, sName -> "symbol:$sName" to Rect(rect.left + (i % 2) * cw, top + (i / 2) * ch, rect.left + (i % 2 + 1) * cw, top + (i / 2 + 1) * ch) }
    }

    override fun cardTargets(card: J, rect: Rect): List<Pair<String, Rect>> = if (card["type"].str() == "diagram") cells(card, rect) else emptyList()

    override fun DrawScope.drawCard(card: J, rect: Rect, highlight: String, ctx: RenderCtx) {
        drawRoundRect(Color.Black.copy(alpha = 0.3f), rect.topLeft + Offset(rect.width * 0.02f, rect.width * 0.035f), rect.size, CornerRadius(rect.width * 0.05f))
        drawRoundRect(Ink.paper, rect.topLeft, rect.size, CornerRadius(rect.width * 0.05f))
        val u = rect.width / 40f
        if (card["type"].str() == "colorcode") {
            label(ctx, "COLOUR CODE", Offset(rect.center.x, rect.top + 3.5f * u), 2.6f * u, Ink.muted)
            for (i in 0..9) {
                val x = rect.left + (if (i < 5) 5f else 23f) * u; val y = rect.top + (9f + (i % 5) * 7.4f) * u
                drawRoundRect(BANDS[i], Offset(x, y), Size(7f * u, 5f * u), CornerRadius(u))
                if (i == 9 || i == 4) drawRoundRect(Ink.line, Offset(x, y), Size(7f * u, 5f * u), CornerRadius(u), style = Stroke(0.3f * u))
                label(ctx, i.toString(), Offset(x + 10.5f * u, y + 2.5f * u), 4f * u, Ink.ink)
            }
            return
        }
        label(ctx, "CIRCUIT", Offset(rect.center.x, rect.top + 3.5f * u), 2.6f * u, Ink.muted)
        for ((id, r) in cells(card, rect)) {
            val c = r.center; val k = min(r.width, r.height) / 16f
            val stroke = 0.85f * k
            if (id == highlight) drawRoundRect(Ink.pop, r.topLeft + Offset(k, k), Size(r.width - 2 * k, r.height - 2 * k), CornerRadius(2 * k), style = Stroke(0.9f * k))
            fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(Ink.ink, c + Offset(x1 * k, y1 * k), c + Offset(x2 * k, y2 * k), stroke, StrokeCap.Round)
            line(-6f, 0f, -3f, 0f); line(3f, 0f, 6f, 0f)
            when (id.substringAfter(':')) {
                "battery" -> { line(-3f, 0f, -1f, 0f); line(1f, 0f, 3f, 0f); line(-1f, -3.5f, -1f, 3.5f); line(1f, -1.8f, 1f, 1.8f) }
                "switch" -> { line(-3f, 0f, 2.6f, -2.6f); drawCircle(Ink.ink, 0.6f * k, c + Offset(-3f * k, 0f)); drawCircle(Ink.ink, 0.6f * k, c + Offset(3f * k, 0f)) }
                "resistor" -> { val xs = listOf(-3f, -2.25f, -0.75f, 0.75f, 2.25f, 3f); val ys = listOf(0f, -2f, 2f, -2f, 2f, 0f); for (i in 0 until 5) line(xs[i], ys[i], xs[i + 1], ys[i + 1]) }
                "led" -> {
                    line(-3f, 0f, -1.6f, 0f); line(1.6f, 0f, 3f, 0f); line(-1.6f, -2.2f, -1.6f, 2.2f); line(-1.6f, -2.2f, 1.6f, 0f); line(-1.6f, 2.2f, 1.6f, 0f); line(1.6f, -2.2f, 1.6f, 2.2f)
                    line(0.6f, -3f, 2.2f, -4.6f); line(2.4f, -2.4f, 4f, -4f)
                }
            }
            label(ctx, id.substringAfter(':').uppercase(), Offset(c.x, r.bottom - 2.2f * k), 1.9f * k, Ink.muted)
        }
    }

    override fun DrawScope.drawChip(spec: String, center: Offset, radius: Float, ctx: RenderCtx) {
        val v = spec.split(',').mapNotNull { it.trim().toFloatOrNull() }
        if (v.size != 3) return
        drawCircle(Color.Black.copy(alpha = 0.3f), radius * 1.25f, center + Offset(radius * 0.1f, radius * 0.18f))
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
            "led" -> row(if (part.flag("flip")) listOf("cathode", "anode") else listOf("anode", "cathode"), 2.54)
            "switch", "pot" -> row(listOf("p1", "p2", "p3"), 2.54).let { m -> if (part.type == "pot") m.mapValues { PointMm(it.value.x, 3.2) } else m }
            "rgb" -> row(listOf("red", "cathode", "green", "blue"), 2.54)
            "button" -> mapOf("a1" to PointMm(-2.54, -3.81), "a2" to PointMm(-2.54, 3.81), "b1" to PointMm(2.54, -3.81), "b2" to PointMm(2.54, 3.81))
            "jumper" -> row(listOf("a", "b"), 13.0)
            "connector" -> mapOf("cap" to PointMm(0.0, -2.5), "red" to PointMm(-7.0, 6.0), "black" to PointMm(7.0, 6.0))
            else -> emptyMap()
        }
    }

    override fun restPin(part: Part, pin: String, scene: Scene): PointMm = when (part.type) {
        "connector" -> when (pin) {
            "cap" -> PointMm(Breadboard.BAT_CAP.x, Breadboard.BAT_Y - 9.0)
            "red" -> PointMm(Breadboard.BAT_X + Breadboard.BAT_W + 4.0, Breadboard.BAT_Y + 5.0)
            else -> PointMm(Breadboard.BAT_X + Breadboard.BAT_W + 4.0, Breadboard.BAT_Y + Breadboard.BAT_H - 5.0)
        }
        "meter" -> if (pin == "red") Cal.PROBE_REST_RED else Cal.PROBE_REST_BLACK
        else -> {
            val other = part.pins.entries.firstOrNull { it.key != pin && it.value != null }?.value?.let { Breadboard.pos(it) }
            if (other != null) PointMm(other.x + if (other.x < Breadboard.WIDTH * .67) 13.0 else -13.0, other.y + 10.0)
            else PointMm(Breadboard.WIDTH / 2 + if (pin == "a") -9.0 else 9.0, Breadboard.HEIGHT + 6.0)
        }
    }

    override fun bounds(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?): Rect {
        if (part.type == "battery" && cam != null) return Rect(cam.toPx(Breadboard.BAT_X, Breadboard.BAT_Y), Size(Breadboard.BAT_W.toFloat() * s, Breadboard.BAT_H.toFloat() * s))
        if (part.type == "meter" && cam != null) { val b = Cal.METER_BODY; return Rect(cam.toPx(b.x, b.y), Size(b.w.toFloat() * s, b.h.toFloat() * s)) }
        if (pins.isEmpty()) return Rect.Zero
        val pad = s * when (part.type) { "resistor" -> 2.0f; "led", "rgb" -> 3.3f; "switch" -> 3.2f; "button" -> 3.4f; "pot" -> 5.0f; "connector" -> 6.0f; else -> 1.6f }
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (p in pins.values) { l = min(l, p.x); t = min(t, p.y); r = max(r, p.x); b = max(b, p.y) }
        val up = if (part.type == "pot") 6.5f * s else 0f
        return Rect(l - pad, t - pad - up, r + pad, b + pad)
    }

    override fun hitsFixedDial(part: Part, at: Offset, camera: Camera): Boolean =
        part.type == "meter" && (at - camera.toPx(Cal.METER_DIAL)).getDistance() <= (Cal.METER_DIAL_R + 5).toFloat() * camera.scale

    override fun tagName(part: Part, hideValues: Boolean): String = when (part.type) {
        "resistor" -> if (hideValues) "Resistor" else "Resistor " + ohmsLabel(part.num["ohms"] ?: 0.0)
        "led" -> "LED"; "rgb" -> "RGB LED"; "pot" -> "Potentiometer"; "connector" -> "Snap connector"; "jumper" -> "Jumper"
        "meter" -> "Multimeter"; "battery" -> "9 V battery"; "button" -> "Push button"; "switch" -> "Switch"
        else -> part.type
    }

    override fun eventPos(event: String, scene: Scene): PointMm? {
        val part = scene.part(event.substringBefore('.')) ?: return null
        val pts = part.pins.values.filterNotNull().mapNotNull { Breadboard.pos(it) }
        if (pts.isEmpty()) return null
        return PointMm(pts.sumOf { it.x } / pts.size, pts.sumOf { it.y } / pts.size)
    }
}
