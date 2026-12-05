package com.wanadolabs.fields.hardware

import com.wanadolabs.core.field.ActionKind.*
import com.wanadolabs.core.json.get
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import kotlin.math.roundToInt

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

    // What a part is when its lab file doesn't say: shared by the field and the simulation.
    const val DEFAULT_CPU_WATTS = 125.0
    const val DEFAULT_PSU_WATTS = 650.0
    const val DEFAULT_GPU_WATTS = 320.0
    const val DEFAULT_GPU_FPS = 160.0
    const val DEFAULT_RAM_GB = 8.0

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

        val draw =
            BASE_WATTS +
                (if (cpu != null) cpu.num["watts"] ?: DEFAULT_CPU_WATTS else 0.0) +
                gpuWatts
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
                        (gpu.num["fps"] ?: DEFAULT_GPU_FPS) * (if (lanes == 16) 1.0 else 0.7)
                    else 25.0
                (base * (if (ramStatus == "SINGLE") 0.85 else 1.0)).roundToInt().toDouble()
            }
        val gb = rams.sumOf { it.num["gb"] ?: DEFAULT_RAM_GB }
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
