package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.wanadolabs.core.json.get
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.RectMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.bench.RenderCtx
import kotlin.math.max

/**
 * Draws the open PC case lying on the mat, its motherboard and every PC part, lit like the rest of
 * the bench (see [com.wanadolabs.ui.bench.Light]). Sizes come in as pixels per millimetre.
 */
object HardwareRenderer : FieldRenderer {
    override val workspaceBounds = RectMm(-48.0, -8.0, 154.0, 166.0)
    override val cardRect = RectMm(-46.0, 70.0, 10.0, 10.0)
    override val chipPos = PointMm(-27.0, 90.0)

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

    override fun DrawScope.drawWorkspace(cam: Camera, scene: Scene, ctx: RenderCtx) {
        val mm = Mm(this, cam)
        drawCase(mm, ctx)
        drawMotherboard(mm, ctx)
        drawCpuSocket(mm, ctx)
        drawMemorySlots(mm, ctx)
        drawPowerHeaders(mm, ctx)
        drawDebugLights(mm, ctx)
        drawExpansion(mm, ctx)
    }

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
}
