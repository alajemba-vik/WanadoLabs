package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.core.json.J
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.RectMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.theme.Fonts
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Draws the open PC case, its motherboard and every PC part in the app's flat style. Sizes come in as pixels per millimetre. */
object HardwareRenderer : FieldRenderer {
    override val workspaceName = "Motherboard"
    override val workspaceBounds = RectMm(-48.0, -8.0, 154.0, 166.0)
    override val cardRect = RectMm(-46.0, 70.0, 10.0, 10.0)
    override val chipPos = PointMm(-27.0, 90.0)

    private val CASE = Color(0xFF3D443E)
    private val CASE_EDGE = Color(0xFF535D54)
    private val PCB = Color(0xFF2F5F57)
    private val PCB_LINE = Color(0xFF3F7A70)
    private val SLOT = Color(0xFF1E2A27)
    private val SLOT_ALT = Color(0xFF6C7A75)
    private val METAL = Color(0xFFC9CED6)
    private val METAL_DARK = Color(0xFF8D949E)
    private val GOLD = Color(0xFFF6C94C)
    private val SHROUD = Color(0xFF2B302C)
    private val AQUA = Color(0xFF35BDB9)
    private val CORAL = Color(0xFFF27E68)
    private val CREAM = Color(0xFFFFF8DF)
    private val PLUG = Color(0xFF23262A)
    private val TEXT = Color(0xFFDDE8E2)

    override fun imageKeys(scene: Scene): List<String> = emptyList()

    // The CPU and its paste sit under the cooler; cables lie over everything, as they do in a real case.
    override fun partRenderLayer(part: Part): Int = when (part.type) {
        "cpu", "paste", "monitor", "power" -> 0
        "cable" -> 2
        else -> 1
    }

    // ---------------------------------------------------------------- helpers

    private fun DrawScope.rect(c: Offset, w: Float, h: Float, color: Color, r: Float = 0f) =
        drawRoundRect(color, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(r))

    private fun DrawScope.shadowRect(c: Offset, w: Float, h: Float, r: Float, s: Float) =
        drawRoundRect(Color.Black.copy(alpha = 0.25f), Offset(c.x - w / 2 + 0.4f * s, c.y - h / 2 + 0.8f * s), Size(w, h), CornerRadius(r))

    private fun DrawScope.text(ctx: RenderCtx, t: String, c: Offset, px: Float, color: Color, weight: FontWeight = FontWeight.Bold, mono: Boolean = false) {
        if (px < 5f || t.isEmpty()) return
        val layout = ctx.measurer.measure(t, TextStyle(color = color, fontSize = px.toSp(), fontWeight = weight, fontFamily = if (mono) Fonts.readout else Fonts.body))
        drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f))
    }

    private fun running(ctx: RenderCtx) = ctx.facts["pc.running"] == true

    /** Size in millimetres of each one-piece part as drawn, used for the tray and for hit-testing. */
    private fun sizeOf(type: String): Pair<Double, Double> = when (type) {
        "cpu" -> 18.0 to 18.0
        "paste" -> 5.0 to 16.0
        "cooler" -> 32.0 to 32.0
        "ram" -> 3.4 to 44.0
        "gpu" -> 84.0 to 18.0
        "ssd" -> 22.0 to 6.0
        "psu" -> 64.0 to 24.0
        "monitor" -> 40.0 to 34.0
        "power" -> 10.0 to 10.0
        else -> 10.0 to 10.0
    }

    /** Where a one-piece part's body centre sits relative to its connector, on the board. */
    private fun bodyOffset(type: String): PointMm = if (type == "gpu") PointMm(4.0, 5.0) else PointMm(0.0, 0.0)

    private fun mainPin(part: Part) = HardwareField.partTypes[part.type]?.pins?.firstOrNull()

    private fun centerOf(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?): Offset? {
        if (part.type == "monitor") return cam?.toPx(Case.MONITOR)
        if (part.type == "power") return cam?.toPx(Case.POWER_BUTTON)
        val pin = pins[mainPin(part) ?: return null] ?: return null
        if (cam == null) return pin
        val o = bodyOffset(part.type)
        return pin + Offset((o.x * s).toFloat(), (o.y * s).toFloat())
    }

    // ---------------------------------------------------------------- workspace

    override fun DrawScope.drawWorkspace(cam: Camera, scene: Scene, ctx: RenderCtx) {
        val s = cam.scale
        fun p(x: Double, y: Double) = cam.toPx(x, y)
        fun box(x0: Double, y0: Double, x1: Double, y1: Double, color: Color, r: Float = 0f) =
            drawRoundRect(color, p(x0, y0), Size(((x1 - x0) * s).toFloat(), ((y1 - y0) * s).toFloat()), CornerRadius(r * s))

        // Case: interior, front panel strip, PSU bay.
        drawRoundRect(Color.Black.copy(alpha = 0.22f), p(-35.0, -4.0), Size(141 * s, 164 * s), CornerRadius(5 * s))
        box(-36.0, -6.0, 105.0, 157.0, CASE_EDGE, 5f)
        box(-2.0, -4.0, 103.0, 155.0, CASE, 3f)
        box(-34.0, 48.0, -20.0, 155.0, Color(0xFF4A524B), 3f)
        text(ctx, "FRONT", p(-27.0, 80.0), 2.4f * s, TEXT.copy(alpha = 0.6f))
        drawCircle(PLUG, 1.4f * s, p(-27.0, 120.0))
        drawRoundRect(PCB_LINE, p(18.0, 128.0), Size(64 * s, 24 * s), CornerRadius(2 * s), style = Stroke(0.5f * s, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * s, 1.5f * s))))
        text(ctx, "PSU BAY", p(50.0, 146.0), 2.4f * s, TEXT.copy(alpha = 0.45f))

        // Motherboard.
        box(0.0, 0.0, 100.0, 118.0, PCB, 2f)
        for (i in 0 until 9) {
            val y = 8.0 + i * 12.5
            drawLine(PCB_LINE, p(4.0, y), p(26.0, y + 4), 0.35f * s)
            drawLine(PCB_LINE, p(58.0, y + 2), p(92.0, y + 2), 0.35f * s)
        }
        for (hole in listOf(4.0 to 4.0, 96.0 to 4.0, 4.0 to 114.0, 96.0 to 114.0, 50.0 to 60.0)) drawCircle(METAL_DARK, 1.1f * s, p(hole.first, hole.second))

        // CPU socket with its gold corner mark, and the cooler's mounting holes.
        box(24.0, 16.0, 48.0, 40.0, METAL_DARK, 1.5f)
        box(26.0, 18.0, 46.0, 38.0, Color(0xFF59615E), 1f)
        for (i in 0 until 7) for (j in 0 until 7) drawCircle(GOLD.copy(alpha = 0.55f), 0.32f * s, p(28.5 + i * 2.5, 20.5 + j * 2.5))
        drawPath(Path().apply { val a = p(26.0, 18.0); moveTo(a.x, a.y); lineTo(a.x + 4 * s, a.y); lineTo(a.x, a.y + 4 * s); close() }, GOLD)
        for (h in listOf(21.0 to 13.0, 51.0 to 13.0, 21.0 to 43.0, 51.0 to 43.0)) drawCircle(METAL, 0.9f * s, p(h.first, h.second))
        text(ctx, "CPU", p(36.0, 42.6), 2.2f * s, TEXT)

        // Memory slots. Real boards colour the slots to fill first; here A2 and B2 are the light ones.
        for ((i, name) in listOf("A1", "A2", "B1", "B2").withIndex()) {
            val x = 64.0 + i * 6
            box(x - 1.8, 8.0, x + 1.8, 52.0, if (name.endsWith("2")) SLOT_ALT else SLOT, 0.8f)
            box(x - 1.8, 8.0, x + 1.8, 9.6, METAL, 0.4f); box(x - 1.8, 50.4, x + 1.8, 52.0, METAL, 0.4f)
            text(ctx, name, p(x, 55.0), 2.0f * s, TEXT)
        }

        // Power headers.
        box(93.5, 25.0, 98.5, 43.0, SLOT, 0.8f)
        for (i in 0 until 12) { drawCircle(METAL_DARK, 0.45f * s, p(95.0, 26.0 + i * 1.45)); drawCircle(METAL_DARK, 0.45f * s, p(97.0, 26.0 + i * 1.45)) }
        text(ctx, "24-PIN", p(91.0, 22.0), 2.0f * s, TEXT)
        box(7.5, 3.0, 16.5, 7.0, SLOT, 0.6f)
        text(ctx, "CPU 8-PIN", p(12.0, 9.6), 2.0f * s, TEXT)
        box(57.5, 4.0, 62.5, 6.0, SLOT, 0.4f)
        text(ctx, "CPU_FAN", p(60.0, 8.4), 1.8f * s, TEXT)

        // Debug lights: the first place the board got stuck stays lit.
        val led = ctx.facts["board.led"] as? String ?: ""
        for ((i, name) in listOf("CPU", "DRAM", "VGA", "BOOT").withIndex()) {
            val y = 50.0 + i * 5
            val on = led == name
            if (on) drawCircle(CORAL.copy(alpha = 0.45f + 0.25f * kotlin.math.sin(ctx.timeSec * 6f)), 2.4f * s, p(96.0, y))
            drawRoundRect(if (on) CORAL else Color(0xFF1C2523), p(94.6, y - 1.0), Size(2.8f * s, 2f * s), CornerRadius(0.6f * s))
            text(ctx, name, p(89.5, y), 1.8f * s, if (on) CREAM else TEXT.copy(alpha = 0.7f))
        }

        // Storage and expansion.
        box(29.0, 54.0, 31.5, 58.0, SLOT, 0.4f)
        drawCircle(METAL, 0.8f * s, p(52.0, 56.0))
        text(ctx, "M.2", p(40.0, 60.6), 2.0f * s, TEXT)
        for ((y, label) in listOf(70.0 to "PCIe x16", 98.0 to "PCIe x4")) {
            box(13.0, y - 1.8, 79.0, y + 1.8, SLOT, 0.6f)
            box(79.5, y - 1.8, 82.0, y + 1.8, SLOT_ALT, 0.4f)
            text(ctx, label, p(46.0, y + 5.4), 2.2f * s, TEXT)
        }

        // Rear I/O with the board's own display port, and the front-panel header.
        box(0.0, 36.0, 6.0, 52.0, METAL_DARK, 0.8f)
        box(1.5, 42.5, 6.0, 45.5, PLUG, 0.5f)
        text(ctx, "HDMI", p(10.0, 48.6), 1.8f * s, TEXT)
        box(10.5, 111.5, 17.5, 114.5, SLOT, 0.4f)
        for (i in 0 until 5) drawCircle(GOLD, 0.35f * s, p(11.6 + i * 1.2, 113.0))
        text(ctx, "F_PANEL", p(14.0, 108.6), 1.8f * s, TEXT)
    }

    override fun DrawScope.drawConnections(cam: Camera, scene: Scene, ctx: RenderCtx) {}

    // ---------------------------------------------------------------- parts

    override fun DrawScope.drawPart(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?, ctx: RenderCtx) {
        if (part.type == "cable") { drawCable(part, pins, s); return }
        val c = centerOf(part, pins, s, cam) ?: return
        when (part.type) {
            "cpu" -> drawCpu(c, s, part.flag("rot"), ctx)
            "paste" -> if (part.inTray) drawPasteTube(c, s) else {
                drawCircle(METAL_DARK, 2.4f * s, c); drawCircle(METAL, 1.6f * s, c + Offset(-0.4f * s, -0.4f * s))
            }
            "cooler" -> drawCooler(c, s, running(ctx), ctx)
            "ram" -> drawRam(c, s, running(ctx) && !part.inTray, ctx)
            "gpu" -> drawGpu(part, c, s, running(ctx) && !part.inTray && ctx.facts["gpu.powered"] == true, ctx)
            "ssd" -> drawSsd(c, s, ctx)
            "psu" -> drawPsu(part, c, s, ctx)
            "monitor" -> drawMonitor(c, s, ctx)
            "power" -> drawPower(c, s, running(ctx), ctx)
        }
    }

    private fun DrawScope.drawCpu(c: Offset, s: Float, rot: Boolean, ctx: RenderCtx) {
        shadowRect(c, 18 * s, 18 * s, 1.2f * s, s)
        rect(c, 18 * s, 18 * s, Color(0xFF2E7D5B), 1.2f * s)
        rect(c, 14 * s, 14 * s, METAL, 1.6f * s)
        rect(c + Offset(-1.2f * s, -1.2f * s), 9 * s, 2 * s, Color.White.copy(alpha = 0.35f), 1f * s)
        text(ctx, "CPU", c, 3.0f * s, METAL_DARK)
        val corner = if (rot) c + Offset(8.6f * s, 8.6f * s) else c + Offset(-8.6f * s, -8.6f * s)
        val d = if (rot) -1f else 1f
        drawPath(Path().apply { moveTo(corner.x, corner.y); lineTo(corner.x + d * 3.4f * s, corner.y); lineTo(corner.x, corner.y + d * 3.4f * s); close() }, GOLD)
    }

    private fun DrawScope.drawPasteTube(c: Offset, s: Float) {
        rect(c + Offset(0f, 1.5f * s), 4.4f * s, 11f * s, METAL, 1.4f * s)
        rect(c + Offset(0f, -5.4f * s), 1.6f * s, 3.4f * s, METAL_DARK, 0.5f * s)
        rect(c + Offset(0f, 2.5f * s), 4.4f * s, 3f * s, AQUA, 0.5f * s)
    }

    private fun DrawScope.fan(c: Offset, r: Float, spin: Boolean, ctx: RenderCtx, frame: Color = SHROUD) {
        drawCircle(frame, r, c)
        drawCircle(Color(0xFF151816), r * 0.9f, c)
        val angle = if (spin) (ctx.timeSec * 900f) % 360f else 18f
        rotate(angle, c) {
            for (i in 0 until 7) rotate(i * 360f / 7, c) {
                drawOval(Color(0xFF59615E), Offset(c.x - r * 0.18f, c.y - r * 0.86f), Size(r * 0.36f, r * 0.7f))
            }
        }
        drawCircle(frame, r * 0.28f, c)
        drawCircle(AQUA.copy(alpha = if (spin) 0.9f else 0.4f), r * 0.12f, c)
    }

    private fun DrawScope.drawCooler(c: Offset, s: Float, spin: Boolean, ctx: RenderCtx) {
        shadowRect(c, 32 * s, 32 * s, 4 * s, s)
        rect(c, 32 * s, 32 * s, SHROUD, 4 * s)
        for (corner in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) drawCircle(METAL, 1.2f * s, c + Offset(corner.first * 13.5f * s, corner.second * 13.5f * s))
        fan(c, 14 * s, spin, ctx)
        // Its fan lead ends in a small plug at the corner, where the fan cable starts.
        rect(c + Offset(14f * s, -14f * s), 3f * s, 2f * s, PLUG, 0.4f * s)
    }

    private fun DrawScope.drawRam(c: Offset, s: Float, lit: Boolean, ctx: RenderCtx) {
        shadowRect(c, 3.4f * s, 44 * s, 0.8f * s, s)
        rect(c, 3.4f * s, 44 * s, CORAL, 0.8f * s)
        rect(c + Offset(0.6f * s, 0f), 1.2f * s, 40 * s, Color(0xFFAA4E40), 0.5f * s)
        if (lit) {
            val h = (ctx.timeSec * 0.25f) % 1f
            val col = listOf(AQUA, Color(0xFF78C79B), GOLD, Color(0xFFF47D9C))[(h * 4).toInt().coerceIn(0, 3)]
            rect(c + Offset(-1.1f * s, 0f), 1.0f * s, 42 * s, col, 0.5f * s)
            drawRoundRect(col.copy(alpha = 0.25f), c + Offset(-3.4f * s, -22.5f * s), Size(5.2f * s, 45 * s), CornerRadius(2 * s))
        }
    }

    private fun DrawScope.drawGpu(part: Part, c: Offset, s: Float, spin: Boolean, ctx: RenderCtx) {
        val w = 84 * s; val h = 18 * s
        shadowRect(c, w, h, 2.5f * s, s)
        // Bracket and its display port on the left, where it meets the back of the case.
        rect(c + Offset(-42f * s, 0f), 2.6f * s, 22 * s, METAL, 0.6f * s)
        rect(c + Offset(-42f * s, 3f * s), 2.2f * s, 3f * s, PLUG, 0.4f * s)
        rect(c, w, h, SHROUD, 2.5f * s)
        rect(c + Offset(0f, -7.6f * s), w - 4 * s, 1.2f * s, AQUA, 0.6f * s)
        val big = (part.num["watts"] ?: 320.0) >= 300
        val fans = if (big) listOf(-24f, 0f, 24f) else listOf(-14f, 14f)
        for (fx in fans) fan(c + Offset(fx * s, 1f * s), 7.4f * s, spin, ctx)
        // Its own power socket on the top edge, near the end.
        rect(c + Offset(36f * s, -8f * s), 5f * s, 2.6f * s, PLUG, 0.4f * s)
        text(ctx, part.str["name"] ?: "", c + Offset(36f * s, 4.5f * s), 2.0f * s, TEXT)
    }

    private fun DrawScope.drawSsd(c: Offset, s: Float, ctx: RenderCtx) {
        shadowRect(c, 22 * s, 6 * s, 0.8f * s, s)
        rect(c, 22 * s, 6 * s, Color(0xFF1E2A27), 0.8f * s)
        rect(c + Offset(-10.4f * s, 0f), 1.4f * s, 5 * s, GOLD, 0.3f * s)
        rect(c + Offset(1.5f * s, 0f), 13 * s, 4.2f * s, CREAM, 0.6f * s)
        text(ctx, "SSD", c + Offset(1.5f * s, 0f), 2.4f * s, SHROUD)
    }

    private fun DrawScope.drawPsu(part: Part, c: Offset, s: Float, ctx: RenderCtx) {
        shadowRect(c, 64 * s, 24 * s, 2 * s, s)
        rect(c, 64 * s, 24 * s, Color(0xFF2B302C), 2 * s)
        fan(c + Offset(-14f * s, 2f * s), 9 * s, running(ctx) && !part.inTray, ctx, Color(0xFF3D443E))
        // Modular sockets on the top edge, lined up with the cable ends.
        for (dx in listOf(-10f, 3f, 16f)) rect(c + Offset(dx * s, -9f * s), 7f * s, 3f * s, PLUG, 0.5f * s)
        rect(c + Offset(10f * s, 4f * s), 16f * s, 8f * s, CREAM, 1f * s)
        text(ctx, "${(part.num["watts"] ?: 650.0).roundToInt()} W", c + Offset(10f * s, 4f * s), 3.0f * s, SHROUD)
        // Rocker switch: I (on) is lit green, O (off) is grey.
        val on = part.flag("on")
        rect(c + Offset(27f * s, 4f * s), 5f * s, 8f * s, PLUG, 1f * s)
        rect(c + Offset(27f * s, if (on) 2f * s else 6f * s), 4f * s, 3.6f * s, if (on) Color(0xFF52B878) else METAL_DARK, 0.8f * s)
        text(ctx, if (on) "I" else "O", c + Offset(27f * s, if (on) 2f * s else 6f * s), 2.4f * s, CREAM)
    }

    private fun DrawScope.drawMonitor(c: Offset, s: Float, ctx: RenderCtx) {
        val screen = ctx.facts["pc.screen"] as? String ?: ""
        rect(c + Offset(0f, 18f * s), 4f * s, 10f * s, METAL_DARK)
        rect(c + Offset(0f, 22f * s), 16f * s, 2.4f * s, METAL_DARK, 1f * s)
        rect(c, 40 * s, 28 * s, Color(0xFF23262A), 2 * s)
        val inner = c
        val bg = when (screen) { "" -> Color(0xFF121413); "Desktop ready" -> Color(0xFF117773); else -> Color(0xFF1F2B4A) }
        rect(inner, 37 * s, 24 * s, bg, 1 * s)
        when (screen) {
            "" -> {}
            "Desktop ready" -> {
                rect(inner + Offset(-8f * s, -3f * s), 14f * s, 9f * s, CREAM, 1f * s)
                rect(inner + Offset(7f * s, 2f * s), 12f * s, 8f * s, Color(0xFF78C79B), 1f * s)
                rect(inner + Offset(0f, 10.5f * s), 37f * s, 3f * s, Color(0xFF0B4E4B))
                val fps = (ctx.facts["pc.fps"] as? Double) ?: 0.0
                if (fps > 0) text(ctx, "${fps.roundToInt()} FPS", inner + Offset(11f * s, -8.5f * s), 2.6f * s, GOLD, mono = true)
            }
            else -> text(ctx, screen, inner, 2.6f * s, CREAM, mono = true)
        }
        rect(Offset(c.x + 13f * s, c.y + 21f * s), 3f * s, 2f * s, PLUG, 0.4f * s)
    }

    private fun DrawScope.drawPower(c: Offset, s: Float, on: Boolean, ctx: RenderCtx) {
        if (on) drawCircle(AQUA.copy(alpha = 0.35f + 0.15f * kotlin.math.sin(ctx.timeSec * 3f)), 6.5f * s, c)
        drawCircle(METAL_DARK, 4.4f * s, c)
        drawCircle(METAL, 3.6f * s, c)
        drawCircle(if (on) AQUA else METAL_DARK, 1.9f * s, c, style = Stroke(0.6f * s))
        drawLine(if (on) AQUA else METAL_DARK, c + Offset(0f, -2.6f * s), c + Offset(0f, -0.6f * s), 0.6f * s, StrokeCap.Round)
        text(ctx, "POWER", c + Offset(0f, 7f * s), 2.0f * s, TEXT)
    }

    private fun cableStyle(kind: String?): Triple<Color, Float, Pair<Float, Float>> = when (kind) {
        "atx24" -> Triple(Color(0xFF1B1D1F), 3.2f, 5f to 9f)
        "eps8", "pcie8" -> Triple(Color(0xFF1B1D1F), 2.2f, 4f to 4.5f)
        "fan" -> Triple(Color(0xFF2B2B2E), 0.8f, 2.4f to 1.8f)
        "hdmi" -> Triple(Color(0xFF151618), 1.7f, 3f to 2.4f)
        "fp" -> Triple(Color(0xFF6C7A75), 1.0f, 2.4f to 2f)
        else -> Triple(Color(0xFF1B1D1F), 1.5f, 3f to 3f)
    }

    private fun DrawScope.drawCable(part: Part, pins: Map<String, Offset>, s: Float) {
        val a = pins["a"] ?: return
        val b = pins["b"] ?: return
        val (color, width, plug) = cableStyle(part.str["kind"])
        val d = b - a
        val len = max(1f, d.getDistance())
        val sag = min(len * 0.18f, 14f * s)
        val path = Path().apply {
            moveTo(a.x, a.y)
            cubicTo(a.x + d.x * 0.25f, a.y + d.y * 0.25f + sag, a.x + d.x * 0.75f, a.y + d.y * 0.75f + sag, b.x, b.y)
        }
        translate(0.3f * s, 0.7f * s) { drawPath(path, Color.Black.copy(alpha = 0.28f), style = Stroke(width * s, cap = StrokeCap.Round)) }
        drawPath(path, color, style = Stroke(width * s, cap = StrokeCap.Round))
        if (part.str["kind"] == "fp") {
            drawPath(path, Color(0xFFF27E68), style = Stroke(width * 0.35f * s, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * s, 2 * s))))
        } else drawPath(path, Color.White.copy(alpha = 0.14f), style = Stroke(width * 0.3f * s, cap = StrokeCap.Round))
        for (end in listOf(a, b)) {
            rect(end, plug.first * s, plug.second * s, PLUG, 0.6f * s)
            rect(end, plug.first * s - 0.8f * s, plug.second * s - 0.8f * s, Color(0xFF3A3F44), 0.4f * s)
        }
    }

    override fun DrawScope.drawEffects(part: Part, pins: Map<String, Offset>, s: Float, ctx: RenderCtx) {}

    // ---------------------------------------------------------------- cards (not used by this field)

    override fun DrawScope.drawCard(card: J, rect: Rect, highlight: String, ctx: RenderCtx) {}
    override fun cardTargets(card: J, rect: Rect): List<Pair<String, Rect>> = emptyList()
    override fun DrawScope.drawChip(spec: String, center: Offset, radius: Float, ctx: RenderCtx) {}

    // ---------------------------------------------------------------- geometry

    /**
     * The bench sizes tray items by the spread of their connectors. One-piece PC parts have a single
     * connector, so two invisible guide points span the part's longest side and the tray scales it to fit.
     */
    override fun naturalPins(part: Part): Map<String, PointMm> {
        if (part.type == "cable") return linkedMapOf("a" to PointMm(-11.0, 0.0), "b" to PointMm(11.0, 0.0))
        val pin = mainPin(part) ?: return emptyMap()
        val (w, h) = sizeOf(part.type)
        // Wider guides shrink the part: every PC part ends up about 44 dp across its longest side, inside the 72 dp tray.
        val d = (2.2 * max(w, h) - 8) / 2
        return linkedMapOf(pin to PointMm(0.0, 0.0), "_l" to PointMm(-d, 0.0), "_r" to PointMm(d, 0.0))
    }

    override fun restPin(part: Part, pin: String, scene: Scene): PointMm {
        val other = part.pins[if (pin == "a") "b" else "a"]?.let { Case.SOCKETS[it]?.pos }
        return if (other != null) PointMm(other.x + 9.0, other.y + 9.0) else PointMm(50.0, 150.0)
    }

    override fun bounds(part: Part, pins: Map<String, Offset>, s: Float, cam: Camera?): Rect {
        if (part.type == "cable") {
            val pts = listOfNotNull(pins["a"], pins["b"])
            if (pts.isEmpty()) return Rect.Zero
            val pad = 3f * s
            return Rect(pts.minOf { it.x } - pad, pts.minOf { it.y } - pad, pts.maxOf { it.x } + pad, pts.maxOf { it.y } + pad)
        }
        val c = centerOf(part, pins, s, cam) ?: return Rect.Zero
        val (w, h) = sizeOf(part.type)
        return Rect(c.x - (w * s / 2).toFloat(), c.y - (h * s / 2).toFloat(), c.x + (w * s / 2).toFloat(), c.y + (h * s / 2).toFloat())
    }

    override fun tagName(part: Part, hideValues: Boolean): String = HardwareField.label(part).replaceFirstChar { it.uppercase() }

    override fun eventPos(event: String, scene: Scene): PointMm? = null
}
