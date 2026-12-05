package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import com.wanadolabs.core.json.get
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.RectMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.fields.hardware.PcSim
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonElement

/**
 * Draws the open PC case lying on the mat, its motherboard and every PC part, lit like the rest of
 * the bench (see [com.wanadolabs.ui.bench.Light]). Sizes come in as pixels per millimetre.
 */
object HardwareRenderer : FieldRenderer {
    override val workspaceName = "Motherboard"
    override val workspaceBounds = RectMm(-48.0, -8.0, 154.0, 166.0)
    override val cardRect = RectMm(-46.0, 70.0, 10.0, 10.0)
    override val chipPos = PointMm(-27.0, 90.0)

    private val CASE = Color(0xFF2F3337) // painted steel inside the case
    private val CASE_EDGE = Color(0xFF5A6067) // the folded steel rim
    private val PCB = Color(0xFF1D2023) // matte black board
    private val PCB_LINE = Color(0xFF2B3035) // traces under the solder mask
    private val SILK = Color(0xFFD9DDE1) // white silkscreen
    private val SLOT = Color(0xFF141618)
    private val SLOT_ALT = Color(0xFF8C9298) // the colour-coded memory slots to fill first
    private val METAL = Color(0xFFC9CED6)
    private val METAL_DARK = Color(0xFF8D949E)
    private val GOLD = Color(0xFFE2B23F)
    private val SHROUD = Color(0xFF23262A)
    private val AQUA = Color(0xFF35BDB9)
    private val CORAL = Color(0xFFF27E68)
    private val CREAM = Color(0xFFFFF8DF)
    private val PLUG = Color(0xFF1A1C1F)
    private val TEXT = SILK
    private val SUBSTRATE = Color(0xFF2F6E4E) // a CPU's green carrier board

    override fun imageKeys(scene: Scene): List<String> = emptyList()

    // The CPU and its paste sit under the cooler; cables lie over everything, as they do in a real
    // case.
    override fun partRenderLayer(part: Part): Int =
        when (part.type) {
            "cpu",
            "paste",
            "monitor",
            "power" -> 0
            "cable" -> 2
            else -> 1
        }

    // ---------------------------------------------------------------- helpers

    private fun DrawScope.rect(c: Offset, w: Float, h: Float, color: Color, r: Float = 0f) =
        drawRoundRect(color, Offset(c.x - w / 2, c.y - h / 2), Size(w, h), CornerRadius(r))

    private fun DrawScope.shadowRect(
        c: Offset,
        w: Float,
        h: Float,
        r: Float,
        s: Float,
        height: Float = 3f,
    ) = softShadow(Offset(c.x - w / 2, c.y - h / 2), Size(w, h), r, height, s)

    /**
     * A solid block lit from the upper left: a darker side face showing its [depth] below, and a
     * top face with a gentle diagonal falloff and a thin lit edge.
     */
    private fun DrawScope.block(
        c: Offset,
        w: Float,
        h: Float,
        color: Color,
        r: Float,
        s: Float,
        depth: Float = 1f,
        height: Float = 3f,
    ) {
        val tl = Offset(c.x - w / 2, c.y - h / 2)
        softShadow(tl, Size(w, h), r, height, s)
        if (depth > 0)
            drawRoundRect(
                color.shade(.42f),
                tl + Offset(0f, depth * s),
                Size(w, h),
                CornerRadius(r),
            )
        drawRoundRect(
            Brush.linearGradient(
                listOf(color.tint(.14f), color, color.shade(.12f)),
                tl,
                tl + Offset(w, h),
            ),
            tl,
            Size(w, h),
            CornerRadius(r),
        )
        drawRoundRect(
            Color.White.copy(alpha = .10f),
            tl + Offset(.2f * s, .2f * s),
            Size(w - .4f * s, h - .4f * s),
            CornerRadius(r),
            style = Stroke(.25f * s),
        )
    }

    private fun DrawScope.text(
        ctx: RenderCtx,
        t: String,
        c: Offset,
        px: Float,
        color: Color,
        weight: FontWeight = FontWeight.Bold,
        mono: Boolean = false,
    ) {
        if (px < 5f || t.isEmpty()) return
        val layout =
            ctx.measurer.measure(
                t,
                TextStyle(
                    color = color,
                    fontSize = px.toSp(),
                    fontWeight = weight,
                    fontFamily = if (mono) Fonts.mono else Fonts.body,
                ),
            )
        drawText(
            layout,
            topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f),
        )
    }

    private fun running(ctx: RenderCtx) = ctx.facts["pc.running"] == true

    /**
     * Size in millimetres of each one-piece part as drawn, used for the tray and for hit-testing.
     */
    private fun sizeOf(type: String): Pair<Double, Double> =
        when (type) {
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
    private fun bodyOffset(type: String): PointMm =
        if (type == "gpu") PointMm(4.0, 5.0) else PointMm(0.0, 0.0)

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
        fun sz(w: Double, h: Double) = Size((w * s).toFloat(), (h * s).toFloat())
        fun box(x0: Double, y0: Double, x1: Double, y1: Double, color: Color, r: Float = 0f) =
            drawRoundRect(color, p(x0, y0), sz(x1 - x0, y1 - y0), CornerRadius(r * s))
        fun boxBrush(x0: Double, y0: Double, x1: Double, y1: Double, brush: Brush, r: Float = 0f) =
            drawRoundRect(brush, p(x0, y0), sz(x1 - x0, y1 - y0), CornerRadius(r * s))

        // The case on its side: folded steel rim, painted interior, the front-panel strip and the
        // PSU bay.
        softShadow(p(-36.0, -6.0), sz(141.0, 163.0), 5f * s, 14f, s)
        box(-36.0, -6.0 + 2.5, 105.0, 157.0 + 2.5, CASE_EDGE.shade(.45f), 5f)
        boxBrush(
            -36.0,
            -6.0,
            105.0,
            157.0,
            metalBrush(p(-36.0, -6.0), p(105.0, 157.0), CASE_EDGE),
            5f,
        )
        boxBrush(
            -2.0,
            -4.0,
            103.0,
            155.0,
            Brush.linearGradient(
                listOf(CASE.tint(.08f), CASE, CASE.shade(.12f)),
                p(-2.0, -4.0),
                p(103.0, 155.0),
            ),
            3f,
        )
        drawRoundRect(
            Color.Black.copy(alpha = .35f),
            p(-2.0, -4.0),
            sz(105.0, 159.0),
            CornerRadius(3 * s),
            style = Stroke(.5f * s),
        )
        boxBrush(
            -34.0,
            48.0,
            -20.0,
            155.0,
            Brush.horizontalGradient(
                listOf(CASE.tint(.12f), CASE.tint(.04f), CASE.shade(.10f)),
                p(-34.0, 0.0).x,
                p(-20.0, 0.0).x,
            ),
            3f,
        )
        text(ctx, "FRONT", p(-27.0, 80.0), 2.4f * s, TEXT.copy(alpha = 0.5f))
        drawCircle(PLUG, 1.4f * s, p(-27.0, 120.0))
        // Rubber grommets where cables pass behind the motherboard tray.
        for (y in listOf(30.0, 70.0, 110.0)) {
            box(100.6, y - 5.0, 102.6, y + 5.0, Color(0xFF15171A), 1f)
            box(100.9, y - 4.4, 101.6, y + 4.4, Color.White.copy(alpha = .06f), .5f)
        }
        drawRoundRect(
            Color.White.copy(alpha = .14f),
            p(18.0, 128.0),
            sz(64.0, 24.0),
            CornerRadius(2 * s),
            style =
                Stroke(
                    0.45f * s,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2 * s, 1.5f * s)),
                ),
        )
        text(ctx, "PSU BAY", p(50.0, 146.0), 2.4f * s, TEXT.copy(alpha = 0.35f))

        // Motherboard: matte black, standing on brass standoffs.
        softShadow(p(0.0, 0.0), sz(100.0, 118.0), 2f * s, 2.5f, s)
        boxBrush(
            0.0,
            0.0,
            100.0,
            118.0,
            Brush.linearGradient(
                listOf(PCB.tint(.07f), PCB, PCB.shade(.10f)),
                p(0.0, 0.0),
                p(100.0, 118.0),
            ),
            2f,
        )
        for (i in 0 until 9) {
            val y = 8.0 + i * 12.5
            drawLine(PCB_LINE, p(4.0, y), p(18.0, y + 4), 0.3f * s)
            drawLine(PCB_LINE, p(18.0, y + 4), p(24.0, y + 4), 0.3f * s)
            drawLine(PCB_LINE, p(58.0, y + 2), p(92.0, y + 2), 0.3f * s)
        }
        for (hole in listOf(4.0 to 4.0, 96.0 to 4.0, 4.0 to 114.0, 96.0 to 114.0, 50.0 to 60.0)) {
            drawCircle(Color(0xFFB8A46A), 1.5f * s, p(hole.first, hole.second))
            drawCircle(
                metalBrush(p(hole.first - 1, hole.second - 1), p(hole.first + 1, hole.second + 1)),
                1.0f * s,
                p(hole.first, hole.second),
            )
            drawCircle(Color.Black.copy(alpha = .5f), .35f * s, p(hole.first, hole.second))
        }

        // Rear I/O cover with stacked USB ports above the board's own HDMI output.
        boxBrush(
            0.0,
            12.0,
            8.0,
            34.0,
            Brush.horizontalGradient(
                listOf(SHROUD.tint(.12f), SHROUD, SHROUD.shade(.2f)),
                p(0.0, 0.0).x,
                p(8.0, 0.0).x,
            ),
            1f,
        )
        for (y in listOf(15.0, 20.0, 25.0, 30.0)) {
            box(0.6, y - 1.4, 4.6, y + 1.4, METAL_DARK, .3f)
            box(1.2, y - .7, 4.0, y + .7, Color(0xFF2F5FD0), .2f)
        }
        // VRM heatsinks round the CPU socket: finned aluminium blocks.
        for ((x0, y0, x1, y1) in
            listOf(listOf(20.0, 6.0, 52.0, 12.0), listOf(14.0, 14.0, 20.0, 44.0))) {
            softShadow(p(x0, y0), sz(x1 - x0, y1 - y0), .8f * s, 2.5f, s)
            boxBrush(x0, y0, x1, y1, metalBrush(p(x0, y0), p(x1, y1), Color(0xFF6E757D)), .8f)
            val horizontal = x1 - x0 > y1 - y0
            var t = if (horizontal) x0 + 1.5 else y0 + 1.5
            while (t < (if (horizontal) x1 - 1 else y1 - 1)) {
                if (horizontal)
                    drawLine(Color.Black.copy(alpha = .35f), p(t, y0 + .8), p(t, y1 - .8), .3f * s)
                else drawLine(Color.Black.copy(alpha = .35f), p(x0 + .8, t), p(x1 - .8, t), .3f * s)
                t += 1.6
            }
        }
        // Chipset heatsink between the expansion slots.
        softShadow(p(58.0, 77.0), sz(20.0, 15.0), 1.2f * s, 2.5f, s)
        boxBrush(
            58.0,
            77.0,
            78.0,
            92.0,
            metalBrush(p(58.0, 77.0), p(78.0, 92.0), Color(0xFF7A8189)),
            1.2f,
        )
        drawRoundRect(
            Color.Black.copy(alpha = .25f),
            p(60.0, 79.0),
            sz(16.0, 11.0),
            CornerRadius(.8f * s),
            style = Stroke(.3f * s),
        )

        // CPU socket: the steel load plate and its lever, the pin field and the gold corner mark.
        softShadow(p(23.0, 15.0), sz(26.0, 26.0), 1.5f * s, 1.5f, s)
        boxBrush(23.0, 15.0, 49.0, 41.0, metalBrush(p(23.0, 15.0), p(49.0, 41.0)), 1.5f)
        box(26.0, 18.0, 46.0, 38.0, Color(0xFF3B3F44), 1f)
        for (i in 0 until 7) for (j in 0 until 7) drawCircle(
            GOLD.copy(alpha = 0.60f),
            0.30f * s,
            p(28.5 + i * 2.5, 20.5 + j * 2.5),
        )
        drawPath(
            Path().apply {
                val a = p(26.0, 18.0)
                moveTo(a.x, a.y)
                lineTo(a.x + 4 * s, a.y)
                lineTo(a.x, a.y + 4 * s)
                close()
            },
            GOLD,
        )
        drawLine(METAL.shade(.25f), p(50.5, 17.0), p(50.5, 40.0), .9f * s, StrokeCap.Round)
        drawLine(METAL.tint(.3f), p(50.3, 17.0), p(50.3, 40.0), .35f * s, StrokeCap.Round)
        drawLine(METAL.shade(.25f), p(50.5, 40.0), p(47.5, 41.5), .9f * s, StrokeCap.Round)
        for (h in listOf(21.0 to 13.0, 51.0 to 13.0, 21.0 to 43.0, 51.0 to 43.0)) {
            drawCircle(Color.Black.copy(alpha = .5f), 1.15f * s, p(h.first, h.second))
            drawCircle(METAL, 0.8f * s, p(h.first, h.second))
        }
        text(ctx, "CPU", p(36.0, 42.6), 2.2f * s, TEXT)

        // Memory slots with their latches. Real boards colour the slots to fill first; here A2 and
        // B2.
        for ((i, name) in listOf("A1", "A2", "B1", "B2").withIndex()) {
            val x = 64.0 + i * 6
            val col = if (name.endsWith("2")) SLOT_ALT else SLOT
            boxBrush(
                x - 1.8,
                8.0,
                x + 1.8,
                52.0,
                Brush.horizontalGradient(
                    listOf(col.tint(.15f), col, col.shade(.25f)),
                    p(x - 1.8, 0.0).x,
                    p(x + 1.8, 0.0).x,
                ),
                0.6f,
            )
            drawLine(Color.Black.copy(alpha = .6f), p(x, 10.0), p(x, 50.0), .5f * s)
            for (y in listOf(7.0, 51.4)) boxBrush(
                x - 1.6,
                y,
                x + 1.6,
                y + 1.6,
                metalBrush(p(x - 1.6, y), p(x + 1.6, y + 1.6), Color(0xFFE4E6E8)),
                0.4f,
            )
            text(ctx, name, p(x, 55.0), 2.0f * s, TEXT)
        }

        // Power headers.
        box(93.5, 25.0, 98.5, 43.0, SLOT, 0.8f)
        for (i in 0 until 12) for (dx in listOf(95.0, 97.0)) {
            drawRect(Color.Black, p(dx - .55, 26.0 + i * 1.45 - .5), sz(1.1, 1.0))
            drawCircle(GOLD.copy(alpha = .5f), .22f * s, p(dx, 26.0 + i * 1.45))
        }
        text(ctx, "24-PIN", p(91.0, 22.0), 2.0f * s, TEXT)
        box(7.5, 3.0, 16.5, 7.0, SLOT, 0.6f)
        for (i in 0 until 4) for (j in 0 until 2) drawRect(
            Color.Black,
            p(8.4 + i * 2.0, 3.6 + j * 1.8),
            sz(1.2, 1.1),
        )
        text(ctx, "CPU 8-PIN", p(12.0, 9.6), 2.0f * s, TEXT)
        box(57.5, 4.0, 62.5, 6.0, Color(0xFFEDEBE6), 0.4f)
        text(ctx, "CPU_FAN", p(60.0, 8.4), 1.8f * s, TEXT)

        // Debug lights: the first place the board got stuck stays lit.
        val led = ctx.facts["board.led"] as? String ?: ""
        for ((i, name) in listOf("CPU", "DRAM", "VGA", "BOOT").withIndex()) {
            val y = 50.0 + i * 5
            val on = led == name
            if (on)
                drawCircle(
                    Brush.radialGradient(
                        listOf(CORAL.copy(alpha = .75f), CORAL.copy(alpha = 0f)),
                        p(96.0, y),
                        3.4f * s,
                    ),
                    3.4f * s * (0.9f + 0.1f * kotlin.math.sin(ctx.timeSec * 6f)),
                    p(96.0, y),
                )
            drawRoundRect(
                if (on) CORAL.tint(.25f) else Color(0xFF3A2724),
                p(94.6, y - 1.0),
                sz(2.8, 2.0),
                CornerRadius(0.5f * s),
            )
            drawRoundRect(
                Color.White.copy(alpha = if (on) .55f else .12f),
                p(94.9, y - .8),
                sz(1.4, .5),
                CornerRadius(.2f * s),
            )
            text(ctx, name, p(89.5, y), 1.8f * s, if (on) CREAM else TEXT.copy(alpha = 0.75f))
        }

        // Storage and expansion.
        box(29.0, 54.0, 31.5, 58.0, SLOT, 0.4f)
        drawCircle(Color(0xFFB8A46A), 1.1f * s, p(52.0, 56.0))
        drawCircle(METAL, 0.7f * s, p(52.0, 56.0))
        text(ctx, "M.2", p(40.0, 60.6), 2.0f * s, TEXT)
        for ((y, label) in listOf(70.0 to "PCIe x16", 98.0 to "PCIe x4")) {
            if (label == "PCIe x16")
                boxBrush(
                    12.4,
                    y - 2.3,
                    79.6,
                    y + 2.3,
                    metalBrush(p(12.4, y - 2.3), p(79.6, y + 2.3)),
                    0.7f,
                ) // steel-armoured slot
            boxBrush(
                13.0,
                y - 1.8,
                79.0,
                y + 1.8,
                Brush.verticalGradient(
                    listOf(SLOT.tint(.12f), SLOT, SLOT.shade(.3f)),
                    p(0.0, y - 1.8).y,
                    p(0.0, y + 1.8).y,
                ),
                0.6f,
            )
            drawLine(Color.Black, p(14.0, y), p(78.0, y), .5f * s)
            box(79.5, y - 1.8, 82.0, y + 1.8, SLOT_ALT, 0.4f)
            text(ctx, label, p(46.0, y + 5.4), 2.2f * s, TEXT)
        }

        // The board's HDMI port and the front-panel header.
        box(1.5, 42.5, 6.0, 45.5, PLUG, 0.5f)
        boxBrush(1.2, 42.2, 6.2, 45.8, metalBrush(p(1.2, 42.2), p(6.2, 45.8)), .5f)
        box(1.9, 43.1, 5.5, 44.9, PLUG, .3f)
        text(ctx, "HDMI", p(10.0, 48.6), 1.8f * s, TEXT)
        box(10.5, 111.5, 17.5, 114.5, SLOT, 0.4f)
        for (i in 0 until 5) drawCircle(GOLD, 0.35f * s, p(11.6 + i * 1.2, 113.0))
        text(ctx, "F_PANEL", p(14.0, 108.6), 1.8f * s, TEXT)
    }

    override fun DrawScope.drawConnections(cam: Camera, scene: Scene, ctx: RenderCtx) {}

    // ---------------------------------------------------------------- parts

    override fun DrawScope.drawPart(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        cam: Camera?,
        ctx: RenderCtx,
    ) {
        if (part.type == "cable") {
            drawCable(part, pins, s)
            return
        }
        val c = centerOf(part, pins, s, cam) ?: return
        when (part.type) {
            "cpu" -> drawCpu(c, s, part.flag("rot"), ctx)
            "paste" ->
                if (part.inTray) drawPasteTube(c, s)
                else {
                    drawCircle(METAL_DARK, 2.4f * s, c)
                    drawCircle(METAL, 1.6f * s, c + Offset(-0.4f * s, -0.4f * s))
                }
            "cooler" -> drawCooler(c, s, running(ctx), ctx)
            "ram" -> drawRam(c, s, running(ctx) && !part.inTray && !part.loose(), ctx)
            "gpu" ->
                drawGpu(
                    part,
                    c,
                    s,
                    running(ctx) &&
                        !part.inTray &&
                        !part.loose() &&
                        ctx.facts["gpu.powered"] == true,
                    ctx,
                )
            "ssd" -> drawSsd(c, s, ctx)
            "psu" -> drawPsu(part, c, s, ctx)
            "monitor" -> drawMonitor(c, s, ctx)
            "power" -> drawPower(c, s, running(ctx), ctx)
        }
    }

    /**
     * A desktop CPU: green carrier board, nickel-plated heat spreader, and the gold triangle that
     * marks pin 1.
     */
    private fun DrawScope.drawCpu(c: Offset, s: Float, rot: Boolean, ctx: RenderCtx) {
        block(c, 18 * s, 18 * s, SUBSTRATE, 1.0f * s, s, depth = .5f, height = 1.5f)
        for (i in 0 until 6) drawRect(
            GOLD.copy(alpha = .7f),
            c + Offset((-7f + i * 2.6f) * s, 7.6f * s),
            Size(.9f * s, .6f * s),
        )
        val ihs = 13.6f * s
        val tl = c - Offset(ihs / 2, ihs / 2)
        softShadow(tl, Size(ihs, ihs), 1.4f * s, 1f, s)
        drawRoundRect(
            metalBrush(tl, tl + Offset(ihs, ihs), Color(0xFFCFD3D8)),
            tl,
            Size(ihs, ihs),
            CornerRadius(1.4f * s),
        )
        drawRoundRect(
            Color.White.copy(alpha = .35f),
            tl + Offset(.3f * s, .3f * s),
            Size(ihs - .6f * s, ihs - .6f * s),
            CornerRadius(1.2f * s),
            style = Stroke(.25f * s),
        )
        text(ctx, "CPU", c, 3.0f * s, METAL_DARK.shade(.25f))
        val corner = if (rot) c + Offset(8.6f * s, 8.6f * s) else c + Offset(-8.6f * s, -8.6f * s)
        val d = if (rot) -1f else 1f
        drawPath(
            Path().apply {
                moveTo(corner.x, corner.y)
                lineTo(corner.x + d * 3.4f * s, corner.y)
                lineTo(corner.x, corner.y + d * 3.4f * s)
                close()
            },
            GOLD,
        )
    }

    /** A syringe of thermal paste: clear barrel, grey paste, white plunger. */
    private fun DrawScope.drawPasteTube(c: Offset, s: Float) {
        val tl = c + Offset(-2.2f * s, -4f * s)
        softShadow(tl, Size(4.4f * s, 11f * s), 1.4f * s, 1.5f, s)
        drawRoundRect(
            Color(0xFFF2F4F5),
            c + Offset(-1.4f * s, 6.5f * s),
            Size(2.8f * s, 2.6f * s),
            CornerRadius(.5f * s),
        )
        drawRoundRect(
            Brush.horizontalGradient(
                listOf(Color(0xFF8E959B), Color(0xFFB8BEC3), Color(0xFF6C7379)),
                tl.x,
                tl.x + 4.4f * s,
            ),
            tl + Offset(.4f * s, 3f * s),
            Size(3.6f * s, 7.6f * s),
            CornerRadius(1f * s),
        )
        drawRoundRect(
            Color.White.copy(alpha = .35f),
            tl,
            Size(4.4f * s, 11f * s),
            CornerRadius(1.4f * s),
        )
        drawRoundRect(
            Color.White.copy(alpha = .6f),
            tl,
            Size(4.4f * s, 11f * s),
            CornerRadius(1.4f * s),
            style = Stroke(.25f * s),
        )
        drawRoundRect(
            Color(0xFF9AA1A7),
            c + Offset(-.6f * s, -6.4f * s),
            Size(1.2f * s, 2.6f * s),
            CornerRadius(.4f * s),
        )
    }

    /**
     * A fan seen from the front: frame, translucent swept blades and the hub. Spinning blades blur
     * into a disc.
     */
    private fun DrawScope.fan(
        c: Offset,
        r: Float,
        spin: Boolean,
        ctx: RenderCtx,
        frame: Color = SHROUD,
    ) {
        drawCircle(
            Brush.radialGradient(listOf(Color(0xFF0B0C0D), Color(0xFF1B1D20)), c, r),
            r * 0.94f,
            c,
        )
        val angle = if (spin) (ctx.timeSec * 900f) % 360f else 18f
        if (spin)
            drawCircle(
                Brush.radialGradient(
                    listOf(
                        Color(0xFF4A5056).copy(alpha = .55f),
                        Color(0xFF3A3F44).copy(alpha = .35f),
                        Color.Transparent,
                    ),
                    c,
                    r * .9f,
                ),
                r * .9f,
                c,
            )
        rotate(angle, c) {
            for (i in 0 until 7) rotate(i * 360f / 7, c) {
                val blade =
                    Path().apply {
                        moveTo(c.x, c.y - r * .26f)
                        cubicTo(
                            c.x + r * .30f,
                            c.y - r * .45f,
                            c.x + r * .34f,
                            c.y - r * .78f,
                            c.x + r * .10f,
                            c.y - r * .88f,
                        )
                        cubicTo(
                            c.x - r * .12f,
                            c.y - r * .70f,
                            c.x - r * .14f,
                            c.y - r * .42f,
                            c.x,
                            c.y - r * .26f,
                        )
                    }
                drawPath(blade, Color(0xFF5B6268).copy(alpha = if (spin) .35f else .92f))
                drawPath(
                    blade,
                    Color.White.copy(alpha = if (spin) .04f else .10f),
                    style = Stroke(r * .02f),
                )
            }
        }
        drawCircle(
            Brush.radialGradient(
                listOf(frame.tint(.25f), frame),
                c - Offset(r * .08f, r * .08f),
                r * .3f,
            ),
            r * 0.28f,
            c,
        )
        drawCircle(AQUA.copy(alpha = if (spin) 0.9f else 0.35f), r * 0.10f, c)
    }

    private fun DrawScope.drawCooler(c: Offset, s: Float, spin: Boolean, ctx: RenderCtx) {
        block(c, 32 * s, 32 * s, SHROUD, 4 * s, s, depth = 1.5f, height = 7f)
        drawCircle(Color.Black.copy(alpha = .5f), 14.6f * s, c)
        for (corner in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) {
            val at = c + Offset(corner.first * 13.5f * s, corner.second * 13.5f * s)
            drawCircle(Color.Black.copy(alpha = .5f), 1.5f * s, at)
            drawCircle(metalBrush(at - Offset(s, s), at + Offset(s, s)), 1.2f * s, at)
            drawLine(
                Color.Black.copy(alpha = .4f),
                at - Offset(.6f * s, 0f),
                at + Offset(.6f * s, 0f),
                .25f * s,
            )
        }
        fan(c, 14 * s, spin, ctx)
        // Its fan lead ends in a small plug at the corner, where the fan cable starts.
        rect(c + Offset(14f * s, -14f * s), 3f * s, 2f * s, PLUG, 0.4f * s)
    }

    /**
     * A memory stick seen from above: its aluminium heat spreader and the light bar along the top.
     */
    private fun DrawScope.drawRam(c: Offset, s: Float, lit: Boolean, ctx: RenderCtx) {
        block(c, 3.4f * s, 44 * s, Color(0xFF2E3338), 0.7f * s, s, depth = .6f, height = 6f)
        drawRoundRect(
            metalBrush(
                c - Offset(1.4f * s, 21f * s),
                c + Offset(1.4f * s, 21f * s),
                Color(0xFF8A9199),
            ),
            c - Offset(1.4f * s, 21.4f * s),
            Size(.9f * s, 42.8f * s),
            CornerRadius(.4f * s),
        )
        val bar = Color(0xFFE9ECEF)
        val col =
            if (lit) {
                val h = (ctx.timeSec * 0.25f) % 1f
                listOf(AQUA, Color(0xFF78C79B), GOLD, Color(0xFFF47D9C))[
                    (h * 4).toInt().coerceIn(0, 3)]
            } else bar
        drawRoundRect(
            col.copy(alpha = if (lit) 1f else .55f),
            c + Offset(.1f * s, -21f * s),
            Size(1.1f * s, 42 * s),
            CornerRadius(.5f * s),
        )
        if (lit)
            drawRoundRect(
                col.copy(alpha = 0.25f),
                c + Offset(-3.4f * s, -22.5f * s),
                Size(5.2f * s, 45 * s),
                CornerRadius(2 * s),
            )
    }

    private fun DrawScope.drawGpu(part: Part, c: Offset, s: Float, spin: Boolean, ctx: RenderCtx) {
        val w = 84 * s
        val h = 18 * s
        // Bracket and its display port on the left, where it meets the back of the case.
        drawRoundRect(
            metalBrush(c + Offset(-43.3f * s, -11f * s), c + Offset(-40.7f * s, 11f * s)),
            c + Offset(-43.3f * s, -11f * s),
            Size(2.6f * s, 22 * s),
            CornerRadius(0.6f * s),
        )
        rect(c + Offset(-42f * s, 3f * s), 2.2f * s, 3f * s, PLUG, 0.4f * s)
        block(c, w, h, SHROUD, 2.5f * s, s, depth = 2f, height = 9f)
        // Brushed accent panels on the shroud and a soft white light bar along the top edge.
        drawRoundRect(
            metalBrush(
                c + Offset(-38f * s, -7.6f * s),
                c + Offset(38f * s, -6.4f * s),
                Color(0xFF9AA1A8),
            ),
            c + Offset(-39f * s, -8.2f * s),
            Size(78f * s, 1.0f * s),
            CornerRadius(.5f * s),
        )
        drawRoundRect(
            if (spin) Color.White.copy(alpha = .9f) else Color.White.copy(alpha = .25f),
            c + Offset(-30f * s, 7.4f * s),
            Size(60f * s, .6f * s),
            CornerRadius(.3f * s),
        )
        val big = (part.num["watts"] ?: PcSim.DEFAULT_GPU_WATTS) >= TRIPLE_FAN_WATTS
        val fans = if (big) listOf(-24f, 0f, 24f) else listOf(-14f, 14f)
        for (fx in fans) {
            drawCircle(Color.Black.copy(alpha = .45f), 7.9f * s, c + Offset(fx * s, 1f * s))
            fan(c + Offset(fx * s, 1f * s), 7.4f * s, spin, ctx)
        }
        // Its own power socket on the top edge, near the end.
        rect(c + Offset(36f * s, -8f * s), 5f * s, 2.6f * s, PLUG, 0.4f * s)
        text(ctx, part.str["name"] ?: "", c + Offset(36f * s, 4.5f * s), 2.0f * s, TEXT)
    }

    /**
     * An M.2 2280 SSD: a black board with gold edge fingers, memory chips under a printed label,
     * and its screw notch.
     */
    private fun DrawScope.drawSsd(c: Offset, s: Float, ctx: RenderCtx) {
        block(c, 22 * s, 6 * s, Color(0xFF202427), 0.6f * s, s, depth = .3f, height = 1f)
        for (i in 0 until 6) drawRect(
            GOLD,
            c + Offset(-10.9f * s, (-2.5f + i * .9f) * s),
            Size(1.2f * s, .55f * s),
        )
        drawRoundRect(
            Color(0xFF111315),
            c + Offset(-7.6f * s, -2.3f * s),
            Size(4.4f * s, 4.6f * s),
            CornerRadius(.3f * s),
        )
        drawRoundRect(
            Brush.linearGradient(listOf(CREAM, Color(0xFFEDE6CC)), c, c + Offset(10f * s, 4f * s)),
            c + Offset(-2.6f * s, -2.4f * s),
            Size(12.2f * s, 4.8f * s),
            CornerRadius(.5f * s),
        )
        text(ctx, "SSD", c + Offset(3.5f * s, 0f), 2.4f * s, SHROUD)
        drawCircle(Color.Black.copy(alpha = .6f), .8f * s, c + Offset(11f * s, 0f))
    }

    /**
     * The power supply: a black steel box with a fan grille, modular sockets, a rating label and
     * its rocker switch.
     */
    private fun DrawScope.drawPsu(part: Part, c: Offset, s: Float, ctx: RenderCtx) {
        block(c, 64 * s, 24 * s, Color(0xFF26292C), 2 * s, s, depth = 2f, height = 9f)
        val fc = c + Offset(-14f * s, 2f * s)
        fan(fc, 9 * s, running(ctx) && !part.inTray && !part.loose(), ctx, Color(0xFF3D443E))
        // Wire grille over the fan.
        for (k in 1..3) drawCircle(
            METAL.copy(alpha = .55f),
            (9f * s) * k / 3.4f,
            fc,
            style = Stroke(.28f * s),
        )
        drawLine(
            METAL.copy(alpha = .55f),
            fc - Offset(9f * s, 0f),
            fc + Offset(9f * s, 0f),
            .28f * s,
        )
        drawLine(
            METAL.copy(alpha = .55f),
            fc - Offset(0f, 9f * s),
            fc + Offset(0f, 9f * s),
            .28f * s,
        )
        // Modular sockets on the top edge, lined up with the cable ends.
        for (dx in listOf(-10f, 3f, 16f)) {
            rect(c + Offset(dx * s, -9f * s), 7f * s, 3f * s, PLUG, 0.5f * s)
            for (i in 0 until 4) drawRect(
                Color(0xFF3A3E43),
                c + Offset((dx - 2.8f + i * 1.5f) * s, -9.6f * s),
                Size(.9f * s, 1.1f * s),
            )
        }
        drawRoundRect(
            Brush.linearGradient(
                listOf(Color(0xFFEFF1F2), Color(0xFFD4D8DC)),
                c + Offset(2f * s, 0f),
                c + Offset(18f * s, 8f * s),
            ),
            c + Offset(2f * s, 0f),
            Size(16f * s, 8f * s),
            CornerRadius(.8f * s),
        )
        text(
            ctx,
            "${(part.num["watts"] ?: PcSim.DEFAULT_PSU_WATTS).roundToInt()} W",
            c + Offset(10f * s, 4f * s),
            3.0f * s,
            SHROUD,
        )
        // Rocker switch: I (on) is lit green, O (off) is grey.
        val on = part.flag("on")
        rect(c + Offset(27f * s, 4f * s), 5f * s, 8f * s, PLUG, 1f * s)
        val rocker = c + Offset(27f * s, if (on) 2f * s else 6f * s)
        drawRoundRect(
            roundBrush(
                if (on) Color(0xFF52B878) else METAL_DARK,
                rocker.y - 1.8f * s,
                rocker.y + 1.8f * s,
            ),
            rocker - Offset(2f * s, 1.8f * s),
            Size(4f * s, 3.6f * s),
            CornerRadius(.8f * s),
        )
        text(ctx, if (on) "I" else "O", rocker, 2.4f * s, CREAM)
    }

    private fun roundBrush(base: Color, top: Float, bottom: Float) =
        Brush.verticalGradient(listOf(base.tint(.35f), base, base.shade(.30f)), top, bottom)

    private fun DrawScope.drawMonitor(c: Offset, s: Float, ctx: RenderCtx) {
        val screen = ctx.facts["pc.screen"] as? String ?: ""
        softShadow(c + Offset(-20f * s, -14f * s), Size(40 * s, 38 * s), 2 * s, 6f, s)
        drawRoundRect(
            metalBrush(c + Offset(-2f * s, 13f * s), c + Offset(2f * s, 23f * s)),
            c + Offset(-2f * s, 13f * s),
            Size(4f * s, 10f * s),
        )
        drawRoundRect(
            metalBrush(c + Offset(-8f * s, 20.8f * s), c + Offset(8f * s, 23.2f * s)),
            c + Offset(-8f * s, 20.8f * s),
            Size(16f * s, 2.4f * s),
            CornerRadius(1f * s),
        )
        rect(c, 40 * s, 28 * s, Color(0xFF16181B), 2 * s)
        drawRoundRect(
            Color.White.copy(alpha = .10f),
            c - Offset(19.8f * s, 13.8f * s),
            Size(39.6f * s, 27.6f * s),
            CornerRadius(2 * s),
            style = Stroke(.25f * s),
        )
        val inner = c
        val bg =
            when (screen) {
                "" -> Color(0xFF0D0F10)
                "Desktop ready" -> Color(0xFF117773)
                else -> Color(0xFF1F2B4A)
            }
        rect(inner, 38 * s, 25 * s, bg, .6f * s)
        when (screen) {
            "" -> {}
            "Desktop ready" -> {
                drawRect(
                    Brush.linearGradient(
                        listOf(Color(0xFF1A9A93), Color(0xFF0E5F5B)),
                        inner - Offset(19f * s, 12.5f * s),
                        inner + Offset(19f * s, 12.5f * s),
                    ),
                    inner - Offset(19f * s, 12.5f * s),
                    Size(38 * s, 25 * s),
                )
                rect(inner + Offset(-8f * s, -3f * s), 14f * s, 9f * s, CREAM, 1f * s)
                rect(inner + Offset(7f * s, 2f * s), 12f * s, 8f * s, Color(0xFF78C79B), 1f * s)
                rect(inner + Offset(0f, 10.5f * s), 38f * s, 3f * s, Color(0xFF0B4E4B))
                val fps = (ctx.facts["pc.fps"] as? Double) ?: 0.0
                if (fps > 0)
                    text(
                        ctx,
                        "${fps.roundToInt()} FPS",
                        inner + Offset(11f * s, -8.5f * s),
                        2.6f * s,
                        GOLD,
                        mono = true,
                    )
            }
            else -> text(ctx, screen, inner, 2.6f * s, CREAM, mono = true)
        }
        // Glass: a faint diagonal reflection.
        drawRect(
            Brush.linearGradient(
                listOf(Color.White.copy(alpha = .07f), Color.Transparent),
                inner - Offset(19f * s, 12.5f * s),
                inner + Offset(0f, 2f * s),
            ),
            inner - Offset(19f * s, 12.5f * s),
            Size(38 * s, 25 * s),
        )
        rect(Offset(c.x + 13f * s, c.y + 21f * s), 3f * s, 2f * s, PLUG, 0.4f * s)
    }

    private fun DrawScope.drawPower(c: Offset, s: Float, on: Boolean, ctx: RenderCtx) {
        if (on)
            drawCircle(
                Brush.radialGradient(
                    listOf(AQUA.copy(alpha = .55f), AQUA.copy(alpha = 0f)),
                    c,
                    7f * s,
                ),
                7f * s * (0.92f + 0.08f * kotlin.math.sin(ctx.timeSec * 3f)),
                c,
            )
        softShadowOval(c, 4.4f * s, 4.4f * s, 1.5f, s)
        drawCircle(
            metalBrush(c - Offset(4.4f * s, 4.4f * s), c + Offset(4.4f * s, 4.4f * s)),
            4.4f * s,
            c,
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFE6E9EC), Color(0xFFAEB4BB)),
                c - Offset(1f * s, 1.2f * s),
                4f * s,
            ),
            3.5f * s,
            c,
        )
        drawCircle(if (on) AQUA else METAL_DARK, 1.9f * s, c, style = Stroke(0.6f * s))
        drawLine(
            if (on) AQUA else METAL_DARK,
            c + Offset(0f, -2.6f * s),
            c + Offset(0f, -0.6f * s),
            0.6f * s,
            StrokeCap.Round,
        )
        text(ctx, "POWER", c + Offset(0f, 7f * s), 2.0f * s, TEXT)
    }

    private fun cableStyle(kind: String?): Triple<Color, Float, Pair<Float, Float>> =
        when (kind) {
            "atx24" -> Triple(Color(0xFF1B1D1F), 3.2f, 5f to 9f)
            "eps8",
            "pcie8" -> Triple(Color(0xFF1B1D1F), 2.2f, 4f to 4.5f)
            "gpu16" -> Triple(Color(0xFF1B1D1F), 2.7f, 4.3f to 6.4f)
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
        val seated = part.pins["a"] != null && part.pins["b"] != null
        val path =
            if (part.str["kind"] == "atx24" && seated) {
                // As in a tidy real build, the 24-pin runs straight up the right-hand edge of the
                // board to its
                // header, not diagonally across the parts.
                val top = if (a.y < b.y) a else b
                val bottom = if (a.y < b.y) b else a
                val edge = top.x + 5.5f * s
                Path().apply {
                    moveTo(top.x, top.y)
                    cubicTo(top.x + 3f * s, top.y, edge, top.y + 2f * s, edge, top.y + 7f * s)
                    lineTo(edge, bottom.y - 16f * s)
                    cubicTo(
                        edge,
                        bottom.y - 6f * s,
                        bottom.x + 10f * s,
                        bottom.y - 6f * s,
                        bottom.x,
                        bottom.y,
                    )
                }
            } else if (part.str["kind"] == "eps8" && seated) {
                // The CPU power cable comes round the left-hand edge of the board (behind the tray
                // in a real
                // case) rather than across the socket and heatsinks.
                val top = if (a.y < b.y) a else b
                val bottom = if (a.y < b.y) b else a
                val edge = top.x - 13f * s
                Path().apply {
                    moveTo(top.x, top.y)
                    cubicTo(
                        top.x - 2f * s,
                        top.y - 5f * s,
                        edge,
                        top.y - 4f * s,
                        edge,
                        top.y + 4f * s,
                    )
                    lineTo(edge, bottom.y - 14f * s)
                    cubicTo(
                        edge,
                        bottom.y - 4f * s,
                        bottom.x - 12f * s,
                        bottom.y - 6f * s,
                        bottom.x,
                        bottom.y,
                    )
                }
            } else
                Path().apply {
                    moveTo(a.x, a.y)
                    cubicTo(
                        a.x + d.x * 0.25f,
                        a.y + d.y * 0.25f + sag,
                        a.x + d.x * 0.75f,
                        a.y + d.y * 0.75f + sag,
                        b.x,
                        b.y,
                    )
                }
        tube(path, color, width * s, s, lift = 2.2f)
        // Braided sleeving on the thick power cables: a faint cross-weave.
        if (width >= 2.2f)
            drawPath(
                path,
                Color.White.copy(alpha = .06f),
                style =
                    Stroke(
                        width * s * .6f,
                        cap = StrokeCap.Butt,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(.5f * s, .7f * s)),
                    ),
            )
        for (end in listOf(a, b)) {
            val w = plug.first * s
            val h = plug.second * s
            block(end, w, h, PLUG, 0.6f * s, s, depth = .5f, height = 1.5f)
            rect(end, w - 0.8f * s, h - 0.8f * s, Color(0xFF2E3237), 0.4f * s)
            // The latch clip that snaps over the socket.
            drawRoundRect(
                Color(0xFF3E4348),
                Offset(end.x - w * .18f, end.y - h / 2 - .5f * s),
                Size(w * .36f, .9f * s),
                CornerRadius(.3f * s),
            )
            if (part.str["kind"] == "gpu16") rect(end, 1.1f * s, 2.5f * s, PLUG, 0.3f * s)
        }
    }

    override fun DrawScope.drawEffects(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        ctx: RenderCtx,
    ) {}

    // ---------------------------------------------------------------- cards (not used by this
    // field)

    override fun DrawScope.drawCard(
        card: JsonElement,
        rect: Rect,
        highlight: String,
        ctx: RenderCtx,
    ) {}

    override fun cardTargets(card: JsonElement, rect: Rect): List<Pair<String, Rect>> = emptyList()

    override fun DrawScope.drawChip(spec: String, center: Offset, radius: Float, ctx: RenderCtx) {}

    // ---------------------------------------------------------------- geometry

    /**
     * The bench sizes tray items by the spread of their connectors. One-piece PC parts have a
     * single connector, so two invisible guide points span the part's longest side and the tray
     * scales it to fit.
     */
    override fun naturalPins(part: Part): Map<String, PointMm> {
        if (part.type == "cable")
            return linkedMapOf("a" to PointMm(-11.0, 0.0), "b" to PointMm(11.0, 0.0))
        val pin = mainPin(part) ?: return emptyMap()
        val (w, h) = sizeOf(part.type)
        // Wider guides shrink the part: every PC part ends up about 44 dp across its longest side,
        // inside the 72 dp tray.
        val d = (2.2 * max(w, h) - 8) / 2
        return linkedMapOf(
            pin to PointMm(0.0, 0.0),
            "_l" to PointMm(-d, 0.0),
            "_r" to PointMm(d, 0.0),
        )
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
            return Rect(
                pts.minOf { it.x } - pad,
                pts.minOf { it.y } - pad,
                pts.maxOf { it.x } + pad,
                pts.maxOf { it.y } + pad,
            )
        }
        val c = centerOf(part, pins, s, cam) ?: return Rect.Zero
        val (w, h) = sizeOf(part.type)
        return Rect(
            c.x - (w * s / 2).toFloat(),
            c.y - (h * s / 2).toFloat(),
            c.x + (w * s / 2).toFloat(),
            c.y + (h * s / 2).toFloat(),
        )
    }

    override fun tagName(part: Part, hideValues: Boolean): String =
        HardwareField.label(part).replaceFirstChar { it.uppercase() }

    override fun eventPos(event: String, scene: Scene): PointMm? = null
}

/** A graphics card drawing this many watts or more gets three fans. */
private const val TRIPLE_FAN_WATTS = 300.0
