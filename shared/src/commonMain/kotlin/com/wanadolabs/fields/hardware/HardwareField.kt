package com.wanadolabs.fields.hardware

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.ActionKind.*
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PartType
import com.wanadolabs.core.json.boolean
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.number
import com.wanadolabs.core.json.string
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.core.sim.Simulator
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonElement

/**
 * The open PC case: a motherboard with its sockets, slots and headers, the PSU bay under it, the
 * case's front panel on the left and a monitor beside it. Positions are in millimetres of the
 * drawing, not of a real ATX board; they only need to be consistent with
 * [com.wanadolabs.fields.hardware.render.HardwareRenderer].
 */
object Case {
    const val TYPE = "pc-case"
    const val BOARD_W = 100.0
    const val BOARD_H = 118.0

    /** What can plug into a socket. Whole parts use their type; cables use their kind. */
    class Socket(val name: String, val kind: String, val pos: PointMm)

    private fun s(name: String, kind: String, x: Double, y: Double) =
        Socket(name, kind, PointMm(x, y))

    val SOCKETS: Map<String, Socket> =
        listOf(
                s("CPU", "cpu", 36.0, 28.0),
                s("PASTE", "paste", 36.0, 28.0),
                s("COOLER", "cooler", 36.0, 28.0),
                s("DIMM_A1", "ram", 64.0, 30.0),
                s("DIMM_A2", "ram", 70.0, 30.0),
                s("DIMM_B1", "ram", 76.0, 30.0),
                s("DIMM_B2", "ram", 82.0, 30.0),
                s("M2_1", "ssd", 40.0, 56.0),
                s("PCIE1", "gpu", 46.0, 70.0),
                s("PCIE2", "gpu", 46.0, 98.0),
                s("PSU_BAY", "psu", 50.0, 140.0),
                // Cable ends. Each cable kind has exactly one source on the PSU/monitor/case and
                // one or more targets.
                s("PSU_24", "atx24", 66.0, 131.0),
                s("MB_24", "atx24", 96.0, 34.0),
                s("PSU_EPS", "eps8", 53.0, 131.0),
                s("MB_EPS", "eps8", 12.0, 5.0),
                s("PSU_PCIE", "pcie8", 40.0, 131.0),
                s("GPU1_PWR", "pcie8", 86.0, 67.0),
                s("GPU2_PWR", "pcie8", 86.0, 95.0),
                s("COOLER_FAN", "fan", 50.0, 14.0),
                s("CPU_FAN", "fan", 60.0, 5.0),
                s("MON_HDMI", "hdmi", -14.0, 40.0),
                s("MB_HDMI", "hdmi", 4.0, 44.0),
                s("GPU1_HDMI", "hdmi", 8.0, 78.0),
                s("GPU2_HDMI", "hdmi", 8.0, 106.0),
                s("CASE_FP", "fp", -27.0, 120.0),
                s("F_PANEL", "fp", 14.0, 113.0),
            )
            .associateBy { it.name }

    /** Fixed things that are not in a socket. */
    val POWER_BUTTON = PointMm(-27.0, 62.0)
    val MONITOR = PointMm(-27.0, 19.0)

    /**
     * The end of each cable that stays with its source when the learner is told to "plug it in".
     */
    val SOURCES = setOf("PSU_24", "PSU_EPS", "PSU_PCIE", "COOLER_FAN", "MON_HDMI", "CASE_FP")

    fun kindOf(socket: String): String? = SOCKETS[socket]?.kind

    fun gpuSlot(socket: String?): Int =
        when (socket) {
            "PCIE1" -> 1
            "PCIE2" -> 2
            else -> 0
        }
}

/** The PC Hardware field: build a desktop PC part by part. */
object HardwareField : Field {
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

    override fun newPart(id: String, type: String, spec: JsonElement): Part {
        val t = partTypes.getValue(type)
        val p = Part(id, type)
        for (pin in t.pins) p.pins[pin] = null
        when (type) {
            "cpu" -> {
                p.num["rot"] = 0.0
                p.num["watts"] = 125.0
            }
            "psu" -> {
                p.num["on"] = 0.0
                p.num["watts"] = 650.0
            }
            "gpu" -> {
                p.num["watts"] = 320.0
                p.num["fps"] = 160.0
                p.str["name"] = "RX-320"
            }
            "ram" -> p.num["gb"] = 8.0
            "ssd" -> p.num["gb"] = 1000.0
            "cable" -> p.str["kind"] = "atx24"
            "power" -> {
                p.num["on"] = 0.0
                p.num["presses"] = 0.0
            }
            "monitor" -> p.fixed = true
        }
        var anchor: String? = null
        for ((k, v) in spec.members) {
            when {
                k == "id" || k == "type" || k == "tray" -> {}
                k == "at" -> anchor = v.string
                k in t.pins -> p.pins[k] = v.string
                v.number != null -> p.num[k] = v.number!!
                v.boolean != null -> p.num[k] = if (v.boolean!!) 1.0 else 0.0
                v.string != null -> p.str[k] = v.string!!
            }
        }
        if (anchor != null)
            pinsFor(p, anchor, Case.TYPE)?.let { p.pins.putAll(it) }
                ?: throw IllegalArgumentException("Part '$id' does not fit at '$anchor'")
        return p
    }

    override fun act(part: Part, action: ActionKind, value: Double): Boolean {
        when (part.type to action) {
            "cpu" to FLIP -> part.num["rot"] = if (part.flag("rot")) 0.0 else 1.0
            "psu" to TOGGLE -> part.num["on"] = if (part.flag("on")) 0.0 else 1.0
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
            "ram" -> "${(part.num["gb"] ?: 8.0).roundToInt()} GB RAM stick"
            "gpu" -> "${part.str["name"] ?: "graphics"} graphics card"
            "ssd" -> "M.2 SSD"
            "psu" -> "${(part.num["watts"] ?: 650.0).roundToInt()} W power supply"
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

/**
 * Decides what the PC does, as a pure function of the scene. It walks the same order a real
 * motherboard checks things in at power-on (the "POST"), and stops at the first problem, lighting
 * the matching debug light: CPU, DRAM, VGA or BOOT.
 */
object PcSim {
    const val BASE_WATTS = 50.0
    const val SLOT_WATTS = 75.0
    private const val PCIE_8_PIN_WATTS = 150.0
    private const val GPU_16_PIN_WATTS = 450.0
    const val COOL_C = 42.0

    fun solve(scene: Scene): SimResult {
        val f = LinkedHashMap<String, Any>()
        fun placedAt(type: String, socket: String) =
            scene.parts.firstOrNull {
                it.type == type && !it.inTray && it.pins.values.firstOrNull() == socket
            }
        fun cable(kind: String, a: String, b: String) =
            scene.parts.any {
                it.type == "cable" &&
                    it.str["kind"] == kind &&
                    !it.inTray &&
                    it.pins.values.filterNotNull().toSet() == setOf(a, b)
            }

        val psu = placedAt("psu", "PSU_BAY")
        val psuOn = psu?.flag("on") == true
        val atx = psu != null && cable("atx24", "PSU_24", "MB_24")
        val eps = psu != null && cable("eps8", "PSU_EPS", "MB_EPS")
        val fp = cable("fp", "CASE_FP", "F_PANEL")
        val button = scene.parts.firstOrNull { it.type == "power" }
        val standby = psuOn && atx
        val running = standby && fp && button?.flag("on") == true

        val cpu = placedAt("cpu", "CPU")
        val cpuSeated = cpu != null && !cpu.flag("rot")
        val paste = cpu != null && placedAt("paste", "PASTE") != null
        val cooler = placedAt("cooler", "COOLER") != null
        val fan = cooler && cable("fan", "COOLER_FAN", "CPU_FAN")

        val rams = scene.parts.filter { it.type == "ram" && !it.inTray && it.pins["slot"] != null }
        val slots = rams.mapNotNull { it.pins["slot"]?.removePrefix("DIMM_") }.sorted()
        val channels = slots.map { it.first() }.toSet()
        val ramStatus =
            when {
                slots.isEmpty() -> "NONE"
                channels.size < 2 -> "SINGLE"
                slots.toSet() == setOf("A2", "B2") || slots.size == 4 -> "GOOD"
                else -> "DUAL_OK"
            }

        val gpu =
            scene.parts.firstOrNull { it.type == "gpu" && !it.inTray && it.pins["slot"] != null }
        val slot = Case.gpuSlot(gpu?.pins?.get("slot"))
        val gpuWatts = gpu?.num?.get("watts") ?: 0.0
        val gpuCableBudget =
            when {
                psu == null -> 0.0
                cable("gpu16", "PSU_PCIE", "GPU${slot}_PWR") -> GPU_16_PIN_WATTS
                cable("pcie8", "PSU_PCIE", "GPU${slot}_PWR") -> PCIE_8_PIN_WATTS
                else -> 0.0
            }
        val gpuPowered = gpu != null && gpuWatts <= SLOT_WATTS + gpuCableBudget
        val lanes =
            when (slot) {
                1 -> 16
                2 -> 4
                else -> 0
            }
        val gpuStatus =
            when {
                gpu == null -> "NONE"
                !gpuPowered -> "NO_POWER"
                lanes < 16 -> "SLOW"
                else -> "GOOD"
            }

        val hdmiTo =
            scene.parts
                .firstOrNull {
                    it.type == "cable" &&
                        it.str["kind"] == "hdmi" &&
                        !it.inTray &&
                        "MON_HDMI" in it.pins.values
                }
                ?.pins
                ?.values
                ?.filterNotNull()
                ?.firstOrNull { it != "MON_HDMI" }
        // This lab motherboard's firmware gives the discrete card display priority.
        val display =
            when {
                hdmiTo == null -> false
                hdmiTo == "MB_HDMI" -> gpu == null
                hdmiTo == "GPU${slot}_HDMI" -> gpuPowered
                else -> false
            }
        val ssd = placedAt("ssd", "M2_1") != null

        val draw = BASE_WATTS + (if (cpu != null) cpu.num["watts"] ?: 125.0 else 0.0) + gpuWatts
        val psuWatts = psu?.num?.get("watts") ?: 0.0
        val load = if (psuWatts > 0) draw / psuWatts else 0.0
        val psuStatus =
            when {
                psu == null -> "NONE"
                load > 1.0 -> "OVERLOAD"
                load > 0.85 -> "TIGHT"
                load < 0.6 -> "OVERSIZED"
                else -> "GOOD"
            }

        val lastTemp = cpu?.num?.get("lastTemp")
        val temp =
            when {
                !running || !cpuSeated || !eps -> lastTemp ?: 25.0
                !cooler -> 100.0
                !fan -> 96.0
                !paste -> 88.0
                else -> COOL_C
            }

        val status =
            when {
                !running -> "OFF"
                !eps -> "NO_CPU_POWER"
                !cpuSeated -> "NO_CPU"
                rams.isEmpty() -> "NO_RAM"
                !cooler -> "OVERHEAT"
                load > 1.0 -> "SHUTDOWN"
                !display -> "NO_DISPLAY"
                !fan -> "FAN_ERROR"
                !ssd -> "NO_BOOT"
                else -> "BOOTS"
            }
        val led =
            when (status) {
                "NO_CPU_POWER",
                "NO_CPU",
                "OVERHEAT" -> "CPU"
                "NO_RAM" -> "DRAM"
                "NO_DISPLAY" -> "VGA"
                "NO_BOOT" -> "BOOT"
                else -> ""
            }
        val fps =
            if (status != "BOOTS") 0.0
            else {
                val base =
                    if (gpu != null && display && hdmiTo != "MB_HDMI")
                        (gpu.num["fps"] ?: 160.0) * (if (lanes == 16) 1.0 else 0.7)
                    else 25.0
                (base * (if (ramStatus == "SINGLE") 0.85 else 1.0)).roundToInt().toDouble()
            }
        val gb = rams.sumOf { it.num["gb"] ?: 8.0 }
        val screen =
            when (status) {
                "OFF",
                "NO_CPU_POWER",
                "NO_CPU",
                "NO_RAM",
                "OVERHEAT",
                "SHUTDOWN",
                "NO_DISPLAY" -> if (running) "No signal" else ""
                "FAN_ERROR" -> "CPU fan error!"
                "NO_BOOT" -> "No boot drive found"
                else -> "Desktop ready"
            }

        f["pc.status"] = status
        f["pc.screen"] = screen
        f["pc.fps"] = fps
        f["pc.running"] = running
        f["board.power"] = if (standby) "GOOD" else "NONE"
        f["board.led"] = led
        f["fp.connected"] = fp
        f["cpu.status"] =
            when {
                cpu == null -> "NONE"
                cpu.flag("rot") -> "ROTATED"
                else -> "SEATED"
            }
        f["cpu.temp"] = temp
        f["cpu.lastTemp"] = lastTemp ?: 0.0
        f["cpu.cooling"] =
            when {
                !cooler -> "NONE"
                !paste || !fan -> "POOR"
                else -> "GOOD"
            }
        f["ram.status"] = ramStatus
        f["ram.slots"] = slots.joinToString("+")
        f["ram.gb"] = gb
        f["gpu.status"] = gpuStatus
        f["gpu.lanes"] = lanes.toDouble()
        f["gpu.powered"] = gpuPowered
        f["psu.status"] = psuStatus
        f["psu.draw"] = draw
        f["psu.watts"] = psuWatts
        f["psu.load"] = load
        f["display.ok"] = display
        f["ssd.present"] = ssd
        return SimResult(f)
    }
}
