package com.wanadolabs.fields.hardware

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.ActionKind.*
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PartType
import com.wanadolabs.core.field.buildPart
import com.wanadolabs.core.json.get
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.core.sim.Simulator
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonElement

/** The PC Hardware field: build a desktop PC part by part. */
object HardwareField : Field {
    private const val DEFAULT_GPU_NAME = "RX-320"
    private const val DEFAULT_SSD_GB = 1000.0

    override val id = "hardware"
    override val simulator: Simulator = Simulator { scene -> PcSim.solve(scene) }

    private val WHOLE =
        mapOf(
            "cpu" to "socket",
            "paste" to "dot",
            "cooler" to "mount",
            "ram" to "slot",
            "gpu" to "slot",
            "ssd" to "slot",
            "psu" to "bay",
        )

    override val partTypes: Map<String, PartType> =
        listOf(
                PartType("cpu", listOf("socket"), false, setOf(PLACE, FLIP, SELECT)),
                PartType("paste", listOf("dot"), false, setOf(PLACE, SELECT)),
                PartType("cooler", listOf("mount"), false, setOf(PLACE, SELECT)),
                PartType("ram", listOf("slot"), false, setOf(PLACE, SELECT)),
                PartType("gpu", listOf("slot"), false, setOf(PLACE, SELECT)),
                PartType("ssd", listOf("slot"), false, setOf(PLACE, SELECT)),
                PartType("psu", listOf("bay"), false, setOf(PLACE, TOGGLE, SELECT)),
                PartType("cable", listOf("a", "b"), true, setOf(CONNECT, SELECT)),
                PartType("monitor", emptyList(), false, setOf(SELECT)),
                PartType("power", emptyList(), false, setOf(PRESS, SELECT)),
            )
            .associateBy { it.id }

    override fun socketExists(workspace: String, socket: String): Boolean = socket in Case.SOCKETS

    override fun allSockets(workspace: String): List<String> = Case.SOCKETS.keys.toList()

    override fun socketPos(workspace: String, socket: String): PointMm? = Case.SOCKETS[socket]?.pos

    override fun socketGroup(socket: String): String = socket

    override fun pinsFor(part: Part, anchor: String, workspace: String): Map<String, String>? {
        val pin = WHOLE[part.type] ?: return null
        return if (Case.kindOf(anchor) == part.type) mapOf(pin to anchor) else null
    }

    /**
     * The lab's GPU power position supports either legacy 8-pin or high-power 16-pin lab setups.
     */
    override fun pinAllowed(part: Part, pin: String, socket: String): Boolean =
        part.type == "cable" &&
            Case.kindOf(socket) ==
                when (part.str["kind"]) {
                    "gpu16" -> "pcie8"
                    else -> part.str["kind"]
                }

    override fun newPart(id: String, type: String, spec: JsonElement): Part =
        buildPart(id, type, spec, Case.TYPE) {
            when (type) {
                "cpu" -> {
                    num["rot"] = 0.0
                    num["watts"] = PcSim.DEFAULT_CPU_WATTS
                }
                "psu" -> {
                    num["on"] = 0.0
                    num["watts"] = PcSim.DEFAULT_PSU_WATTS
                }
                "gpu" -> {
                    num["watts"] = PcSim.DEFAULT_GPU_WATTS
                    num["fps"] = PcSim.DEFAULT_GPU_FPS
                    str["name"] = DEFAULT_GPU_NAME
                }
                "ram" -> num["gb"] = PcSim.DEFAULT_RAM_GB
                "ssd" -> num["gb"] = DEFAULT_SSD_GB
                "cable" -> str["kind"] = "atx24"
                "power" -> {
                    num["on"] = 0.0
                    num["presses"] = 0.0
                }
                "monitor" -> fixed = true
            }
        }

    override fun act(part: Part, action: ActionKind, value: Double): Boolean {
        when (part.type to action) {
            "cpu" to FLIP -> part.toggle("rot")
            "psu" to TOGGLE -> part.toggle("on")
            "power" to PRESS ->
                if (value != 0.0) {
                    part.num["presses"] = (part.num["presses"] ?: 0.0) + 1
                    part.num["on"] = if (part.flag("on")) 0.0 else 1.0
                }
            else -> return false
        }
        return true
    }

    /**
     * The case button is a momentary switch on a cable. If that press cannot reach a powered board,
     * or the PC has shut itself down, the PC is simply off again, so the learner has to press once
     * more after fixing it.
     */
    override fun tick(scene: Scene, result: SimResult, dtMs: Double): List<String> {
        val standby = result.facts["board.power"] == "GOOD"
        val fp = result.facts["fp.connected"] == true
        val shutdown =
            result.facts["pc.status"] == "SHUTDOWN" || result.facts["pc.status"] == "OVERHEAT"
        if (result.facts["pc.status"] == "OVERHEAT") {
            // A real board cuts power when a CPU reaches its protection limit. Keep the last
            // observed temperature on the CPU so the monitor does not misleadingly jump back to
            // room temperature the instant it switches off.
            scene.parts
                .firstOrNull { it.type == "cpu" }
                ?.num
                ?.set("lastTemp", (result.facts["cpu.temp"] as? Number)?.toDouble() ?: 100.0)
        } else if (result.facts["pc.status"] == "BOOTS") {
            // Once cooling works, the latest measurement replaces the old shutdown reading.
            scene.parts
                .firstOrNull { it.type == "cpu" }
                ?.num
                ?.set("lastTemp", (result.facts["cpu.temp"] as? Number)?.toDouble() ?: PcSim.COOL_C)
        }
        for (p in scene.parts) if (
            p.type == "power" && p.flag("on") && (!standby || !fp || shutdown)
        )
            p.num["on"] = 0.0
        return emptyList()
    }

    override fun joined(scene: Scene, a: String, b: String): Boolean =
        a == b ||
            scene.parts.any {
                it.type == "cable" && it.pins.values.filterNotNull().toSet() == setOf(a, b)
            }

    override fun probe(scene: Scene, socket: String): Map<String, Any> = mapOf("live" to false)

    override fun label(part: Part): String =
        when (part.type) {
            "cpu" -> "CPU"
            "paste" -> "thermal paste"
            "cooler" -> "CPU cooler"
            "ram" -> "${(part.num["gb"] ?: PcSim.DEFAULT_RAM_GB).roundToInt()} GB RAM stick"
            "gpu" -> "${part.str["name"] ?: "graphics"} graphics card"
            "ssd" -> "M.2 SSD"
            "psu" -> "${(part.num["watts"] ?: PcSim.DEFAULT_PSU_WATTS).roundToInt()} W power supply"
            "monitor" -> "monitor"
            "power" -> "power button"
            "cable" ->
                when (part.str["kind"]) {
                    "atx24" -> "24-pin power cable"
                    "eps8" -> "8-pin CPU power cable"
                    "pcie8" -> "PCIe power cable"
                    "gpu16" -> "16-pin GPU power cable"
                    "fan" -> "fan cable"
                    "hdmi" -> "display cable"
                    "fp" -> "front-panel cable"
                    else -> "cable"
                }
            else -> part.type
        }
}
