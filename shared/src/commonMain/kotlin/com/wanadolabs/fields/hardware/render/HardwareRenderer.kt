package com.wanadolabs.fields.hardware.render

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.RectMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.hardware.CableKind
import com.wanadolabs.fields.hardware.Case
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.fields.hardware.PcFacts
import com.wanadolabs.fields.hardware.PcKey
import com.wanadolabs.fields.hardware.PcPart
import com.wanadolabs.fields.hardware.PcPin
import com.wanadolabs.ui.bench.Camera
import com.wanadolabs.ui.bench.FieldRenderer
import com.wanadolabs.ui.bench.RackStyle
import com.wanadolabs.ui.bench.RenderCtx
import com.wanadolabs.ui.components.UiText
import kotlin.math.max
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.bench_wrong_slot_cooler
import wanadolabs.shared.generated.resources.bench_wrong_slot_cpu
import wanadolabs.shared.generated.resources.bench_wrong_slot_gpu
import wanadolabs.shared.generated.resources.bench_wrong_slot_paste
import wanadolabs.shared.generated.resources.bench_wrong_slot_psu
import wanadolabs.shared.generated.resources.bench_wrong_slot_ram
import wanadolabs.shared.generated.resources.bench_wrong_slot_ssd
import wanadolabs.shared.generated.resources.bench_wrong_slot_ssd_pcie

/**
 * Draws the open PC case lying on the mat, its motherboard and every PC part, lit like the rest of
 * the bench (see [com.wanadolabs.ui.bench.Light]). Sizes come in as pixels per millimetre.
 */
object HardwareRenderer : FieldRenderer {
    /** The case, walls and front panel included. The monitor stands on the desk beside it. */
    override val workspaceBounds = RectMm(-10.0, -10.0, 134.0, 172.0)
    override val cardRect = RectMm(-27.0, 60.0, 10.0, 10.0)
    override val chipPos = PointMm(-22.0, 140.0)

    /** On an upright phone the camera frames the case; the monitor beside it is a pan away. */
    override val narrowViewBounds = workspaceBounds

    // The CPU and its paste sit under the cooler; cables lie over everything, as they do in a real
    // case.
    override fun partRenderLayer(part: Part): Int =
        when (part.type) {
            PcPart.CPU,
            PcPart.PASTE,
            PcPart.MONITOR,
            PcPart.POWER -> 0
            PcPart.CABLE -> 2
            // On the case, the side panel covers everything inside it.
            PcPart.PANEL -> 3
            else -> 1
        }

    // ---------------------------------------------------------------- workspace

    override fun DrawScope.drawWorkspace(
        cam: Camera,
        scene: Scene,
        ctx: RenderCtx,
    ) {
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
        cam: Camera,
        inTray: Boolean,
        ctx: RenderCtx,
    ) {
        if (part.type == PcPart.CABLE) {
            drawCable(part, pins, s)
            return
        }
        val c = centerOf(part, pins, s, cam, inTray) ?: return
        when (part.type) {
            PcPart.CPU -> drawCpu(c, s, part.flag(PcKey.ROTATED), ctx, inTray)
            PcPart.PASTE -> if (part.inTray) drawPasteTube(c, s) else drawPasteDot(c, s)
            PcPart.COOLER -> drawCooler(c, s, running(ctx), ctx)
            // In the tray a stick lies flat, chips up; in its slot it stands on its edge.
            PcPart.RAM ->
                if (inTray) drawRamFlat(c, s) else drawRam(c, s, runningInPlace(part, ctx), ctx)
            PcPart.GPU ->
                drawGpu(
                    part,
                    c,
                    s,
                    runningInPlace(part, ctx) && ctx.facts[PcFacts.GPU_POWERED] == true,
                    ctx,
                    inTray,
                )
            PcPart.SSD -> drawSsd(c, s, ctx)
            PcPart.PSU -> drawPsu(part, c, s, ctx)
            PcPart.MONITOR -> drawMonitor(c, s, ctx)
            PcPart.POWER -> drawPower(c, s, running(ctx), ctx)
            PcPart.PANEL -> drawSidePanel(c, s, inTray)
        }
    }

    // ---------------------------------------------------------------- geometry

    /**
     * The bench sizes tray items by the spread of their connectors. One-piece PC parts have a
     * single connector, so two invisible guide points span the part's longest side and the tray
     * scales it to fit.
     */
    override fun naturalPins(part: Part): Map<String, PointMm> {
        if (part.type == PcPart.CABLE)
            return linkedMapOf(
                PcPin.END_A to PointMm(-11.0, 0.0),
                PcPin.END_B to PointMm(11.0, 0.0),
            )
        val pin = mainPin(part) ?: return emptyMap()
        val (w, h) = sizeOf(part.type)
        // Wider guides shrink the part: every PC part ends up about 44 dp across its longest side,
        // inside the 72 dp tray.
        val guide = (2.2 * max(w, h) - 8) / 2
        return linkedMapOf(
            pin to PointMm(0.0, 0.0),
            GUIDE_LEFT to PointMm(-guide, 0.0),
            GUIDE_RIGHT to PointMm(guide, 0.0),
        )
    }

    /** A loose cable end rests just beside its other end, or below the case if both are loose. */
    override fun restPin(
        part: Part,
        pin: String,
        scene: Scene,
    ): PointMm {
        val otherEnd = if (pin == PcPin.END_A) PcPin.END_B else PcPin.END_A
        val other = part.pins[otherEnd]?.let { Case.SOCKETS[it]?.pos }
        return if (other != null) PointMm(other.x + 9.0, other.y + 9.0) else PointMm(50.0, 150.0)
    }

    override fun bounds(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        cam: Camera,
        inTray: Boolean,
    ): Rect {
        if (part.type == PcPart.CABLE) {
            val ends = listOfNotNull(pins[PcPin.END_A], pins[PcPin.END_B])
            if (ends.isEmpty()) return Rect.Zero
            val pad = 3f * s
            return Rect(
                ends.minOf { it.x } - pad,
                ends.minOf { it.y } - pad,
                ends.maxOf { it.x } + pad,
                ends.maxOf { it.y } + pad,
            )
        }
        val center = centerOf(part, pins, s, cam, inTray) ?: return Rect.Zero
        if (part.type == PcPart.GPU && !inTray) {
            // Out of the tray, its bracket reaches the case's rear wall: a touch there is on the
            // card.
            val (w, h) = sizeOf(part.type)
            val reach = Case.at(Case.PCIE1).x + bodyOffset(PcPart.GPU).x - Case.REAR_OUT
            val half = h / 2 + BRACKET_MM
            return Rect(
                center.x - (reach * s).toFloat(),
                center.y - (half * s).toFloat(),
                center.x + (w * s / 2).toFloat(),
                center.y + (half * s).toFloat(),
            )
        }
        val (w, h) =
            if (inTray && part.type == PcPart.RAM) sizeOf(part.type).second to RAM_FLAT_H
            else sizeOf(part.type)
        return Rect(
            center.x - (w * s / 2).toFloat(),
            center.y - (h * s / 2).toFloat(),
            center.x + (w * s / 2).toFloat(),
            center.y + (h * s / 2).toFloat(),
        )
    }

    override fun anchoredEnd(part: Part): Pair<String, String>? =
        if (part.type == PcPart.CABLE)
            Case.sourceOf(part.texts[PcKey.KIND])?.let { PcPin.END_A to it }
        else null

    /**
     * A power or display cable let go anywhere on a graphics card (its top edge, its bracket in the
     * case's rear wall) goes into the card's socket for it, not down on the card looking plugged
     * in. Over an empty slot it names that slot's socket, which takes nothing while no card is
     * there.
     */
    override fun socketCovering(part: Part, pin: String, at: PointMm): String? {
        if (part.type != PcPart.CABLE) return null
        val (w, h) = sizeOf(PcPart.GPU)
        val body = bodyOffset(PcPart.GPU)
        val slot =
            Case.EXPANSION_SLOTS.firstOrNull {
                val c = Case.at(it.socket)
                val x = c.x + body.x
                val y = c.y + body.y
                at.x in Case.REAR_OUT..x + w / 2 &&
                    at.y in y - h / 2 - BRACKET_MM..y + h / 2 + BRACKET_MM
            } ?: return null
        return when (part.texts[PcKey.KIND]) {
            CableKind.HDMI -> slot.display
            CableKind.PCIE8,
            CableKind.GPU16 -> slot.power
            else -> null
        }
    }

    override fun carriedSockets(part: Part): List<String> =
        when {
            part.inTray -> emptyList()
            part.type == PcPart.GPU ->
                Case.expansionSlot(part.pins[PcPin.SLOT])?.let { listOf(it.power, it.display) }
                    ?: emptyList()
            part.type == PcPart.COOLER && part.pins[PcPin.MOUNT] == Case.COOLER ->
                listOf(Case.COOLER_FAN)
            else -> emptyList()
        }

    override fun touches(
        part: Part,
        pins: Map<String, Offset>,
        s: Float,
        cam: Camera,
        inTray: Boolean,
        at: Offset,
        slop: Float,
    ): Boolean =
        if (part.type == PcPart.CABLE && !inTray) cableTouched(part, pins, s, at, slop)
        else bounds(part, pins, s, cam, inTray).inflate(slop).contains(at)

    override fun tagName(part: Part, hideValues: Boolean): String =
        HardwareField.label(part).replaceFirstChar { it.uppercase() }

    /** PC parts are big, so they wait on a staging mat rather than in drawers. */
    override val rackStyle = RackStyle.Mat

    override fun drawerName(type: String): String =
        when (type) {
            PcPart.CPU -> "processors"
            PcPart.RAM -> "memory sticks"
            PcPart.GPU -> "graphics cards"
            PcPart.CABLE -> "cables"
            PcPart.PASTE -> "thermal paste"
            PcPart.COOLER -> "coolers"
            PcPart.SSD -> "drives"
            PcPart.PSU -> "power supplies"
            PcPart.PANEL -> "side panels"
            else -> type + "s"
        }

    override fun wrongSlotNote(part: Part, socket: String): UiText? =
        when (part.type) {
            PcPart.SSD ->
                if (Case.kindOf(socket) == PcPart.GPU) Res.string.bench_wrong_slot_ssd_pcie
                else Res.string.bench_wrong_slot_ssd
            PcPart.RAM -> Res.string.bench_wrong_slot_ram
            PcPart.GPU -> Res.string.bench_wrong_slot_gpu
            PcPart.CPU -> Res.string.bench_wrong_slot_cpu
            PcPart.PASTE -> Res.string.bench_wrong_slot_paste
            PcPart.COOLER -> Res.string.bench_wrong_slot_cooler
            PcPart.PSU -> Res.string.bench_wrong_slot_psu
            else -> null
        }?.let { UiText.Resource(it) }

    /** How far (mm) a graphics card's bracket reaches past its shroud, above and below. */
    private const val BRACKET_MM = 2.0

    /** The invisible guide pins that size a one-piece part in the tray. */
    private const val GUIDE_LEFT = "_l"
    private const val GUIDE_RIGHT = "_r"
}
