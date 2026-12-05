package com.wanadolabs.fields.hardware

import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.fields.hardware.PcPart as Type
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

    /** CPU temperatures: running well cooled, never run, and running with no cooler at all. */
    const val COOL_C = 42.0
    private const val ROOM_C = 25.0
    const val NO_COOLER_C = 100.0
    private const val NO_FAN_C = 96.0
    private const val NO_PASTE_C = 88.0

    /** Frame rate on the board's own graphics, and what a slow slot or one channel costs. */
    private const val ONBOARD_FPS = 25.0
    private const val X4_SLOT_FPS = 0.7
    private const val SINGLE_CHANNEL_FPS = 0.85

    // What a part is when its lab file doesn't say: shared by the field and the simulation.
    const val DEFAULT_CPU_WATTS = 125.0
    const val DEFAULT_PSU_WATTS = 650.0
    const val DEFAULT_GPU_WATTS = 320.0
    const val DEFAULT_GPU_FPS = 160.0
    const val DEFAULT_RAM_GB = 8.0

    /** The monitor's text once the PC boots to its desktop. */
    const val DESKTOP_READY = "Desktop ready"

    fun solve(scene: Scene): SimResult {
        val pc = Build(scene)
        val psu = pc.placedAt(Type.PSU, Case.PSU_BAY)
        val atx = psu != null && pc.cable(CableKind.ATX24, Case.PSU_24, Case.MB_24)
        val eps = psu != null && pc.cable(CableKind.EPS8, Case.PSU_EPS, Case.MB_EPS)
        val fp = pc.cable(CableKind.FRONT_PANEL, Case.CASE_FP, Case.F_PANEL)
        val button = scene.parts.firstOrNull { it.type == Type.POWER }
        val standby = psu?.flag(PcKey.ON) == true && atx
        val running = standby && fp && button?.flag(PcKey.ON) == true

        val cpu = pc.placedAt(Type.CPU, Case.CPU)
        val cpuSeated = cpu != null && !cpu.flag(PcKey.ROTATED)
        val paste = cpu != null && pc.placedAt(Type.PASTE, Case.PASTE) != null
        val cooler = pc.placedAt(Type.COOLER, Case.COOLER) != null
        val fan = cooler && pc.cable(CableKind.FAN, Case.COOLER_FAN, Case.CPU_FAN)

        val ram = memory(scene)
        val gpu = graphics(pc, hasPsu = psu != null)
        val hdmiTo = pc.hdmiTarget()
        val display = displayWorks(hdmiTo, gpu)
        val ssd = pc.placedAt(Type.SSD, Case.M2) != null

        val draw =
            BASE_WATTS +
                (if (cpu != null) cpu.numbers[PcKey.WATTS] ?: DEFAULT_CPU_WATTS else 0.0) +
                gpu.watts
        val psuWatts = psu?.numbers?.get(PcKey.WATTS) ?: 0.0
        val load = if (psuWatts > 0) draw / psuWatts else 0.0

        val lastTemp = cpu?.numbers?.get(PcKey.LAST_TEMP)
        val temp =
            when {
                !running || !cpuSeated || !eps -> lastTemp ?: ROOM_C
                !cooler -> NO_COOLER_C
                !fan -> NO_FAN_C
                !paste -> NO_PASTE_C
                else -> COOL_C
            }

        val status =
            when {
                !running -> PcStatus.OFF
                !eps -> PcStatus.NO_CPU_POWER
                !cpuSeated -> PcStatus.NO_CPU
                ram.sticks.isEmpty() -> PcStatus.NO_RAM
                !cooler -> PcStatus.OVERHEAT
                load > 1.0 -> PcStatus.SHUTDOWN
                !display -> PcStatus.NO_DISPLAY
                !fan -> PcStatus.FAN_ERROR
                !ssd -> PcStatus.NO_BOOT
                else -> PcStatus.BOOTS
            }

        val facts = LinkedHashMap<String, Any>()
        facts[PcFacts.STATUS] = status.name
        facts[PcFacts.SCREEN] = screenFor(status, running)
        facts[PcFacts.FPS] = fps(status, gpu, display && hdmiTo != Case.MB_HDMI, ram)
        facts[PcFacts.RUNNING] = running
        facts[PcFacts.BOARD_POWER] = if (standby) PcFacts.GOOD else "NONE"
        facts[PcFacts.BOARD_LED] = status.debugLight?.name ?: ""
        facts[PcFacts.FRONT_PANEL] = fp
        facts[PcFacts.CPU_STATUS] =
            when {
                cpu == null -> "NONE"
                cpu.flag(PcKey.ROTATED) -> "ROTATED"
                else -> "SEATED"
            }
        facts[PcFacts.CPU_TEMP] = temp
        facts[PcFacts.CPU_LAST_TEMP] = lastTemp ?: 0.0
        facts[PcFacts.CPU_COOLING] =
            when {
                !cooler -> "NONE"
                !paste || !fan -> "POOR"
                else -> PcFacts.GOOD
            }
        facts[PcFacts.RAM_STATUS] = ram.status.name
        facts[PcFacts.RAM_SLOTS] = ram.slots.joinToString("+")
        facts[PcFacts.RAM_GB] = ram.sticks.sumOf { it.numbers[PcKey.GB] ?: DEFAULT_RAM_GB }
        facts[PcFacts.GPU_STATUS] = gpu.status
        facts[PcFacts.GPU_LANES] = gpu.lanes.toDouble()
        facts[PcFacts.GPU_POWERED] = gpu.powered
        facts[PcFacts.PSU_STATUS] = psuStatus(psu != null, load)
        facts[PcFacts.PSU_DRAW] = draw
        facts[PcFacts.PSU_WATTS] = psuWatts
        facts[PcFacts.PSU_LOAD] = load
        facts[PcFacts.DISPLAY_OK] = display
        facts[PcFacts.SSD_PRESENT] = ssd
        return SimResult(facts)
    }

    /** Looks up what is placed and plugged in. Parts still in the tray don't count. */
    private class Build(val scene: Scene) {
        fun placedAt(type: String, socket: String): Part? =
            scene.parts.firstOrNull {
                it.type == type && !it.inTray && it.pins.values.firstOrNull() == socket
            }

        /** Whether a [kind] cable joins [from] and [to], either way round. */
        fun cable(kind: String, from: String, to: String): Boolean =
            scene.parts.any {
                it.type == Type.CABLE &&
                    it.texts[PcKey.KIND] == kind &&
                    !it.inTray &&
                    it.pins.values.filterNotNull().toSet() == setOf(from, to)
            }

        /** The socket at the other end of the monitor's display cable, if there is one. */
        fun hdmiTarget(): String? =
            scene.parts
                .firstOrNull {
                    it.type == Type.CABLE &&
                        it.texts[PcKey.KIND] == CableKind.HDMI &&
                        !it.inTray &&
                        Case.MON_HDMI in it.pins.values
                }
                ?.pins
                ?.values
                ?.filterNotNull()
                ?.firstOrNull { it != Case.MON_HDMI }
    }

    /** How the memory is laid out: none, one channel, two, or two in the recommended slots. */
    private enum class RamStatus {
        NONE,
        SINGLE,
        DUAL_OK,
        GOOD,
    }

    private class Memory(val sticks: List<Part>, val slots: List<String>, val status: RamStatus)

    /**
     * Which slots hold memory. Real boards run two channels best from [Case.FILL_FIRST], or all
     * four.
     */
    private fun memory(scene: Scene): Memory {
        val sticks =
            scene.parts.filter { it.type == Type.RAM && !it.inTray && it.pins[PcPin.SLOT] != null }
        val slots =
            sticks
                .mapNotNull { stick ->
                    Case.DIMMS.firstOrNull { it.second == stick.pins[PcPin.SLOT] }?.first
                }
                .sorted()
        val channels = slots.map { it.first() }.toSet()
        val status =
            when {
                slots.isEmpty() -> RamStatus.NONE
                channels.size < 2 -> RamStatus.SINGLE
                slots.toSet() == Case.FILL_FIRST || slots.size == 4 -> RamStatus.GOOD
                else -> RamStatus.DUAL_OK
            }
        return Memory(sticks, slots, status)
    }

    private class Graphics(
        val card: Part?,
        val slot: Int,
        val watts: Double,
        val powered: Boolean,
        val lanes: Int,
    ) {
        val status: String
            get() =
                when {
                    card == null -> "NONE"
                    !powered -> "NO_POWER"
                    lanes < 16 -> "SLOW"
                    else -> PcFacts.GOOD
                }
    }

    /** The graphics card: its slot's lanes, and whether the slot plus its cable can feed it. */
    private fun graphics(pc: Build, hasPsu: Boolean): Graphics {
        val card =
            pc.scene.parts.firstOrNull {
                it.type == Type.GPU && !it.inTray && it.pins[PcPin.SLOT] != null
            }
        val slot = Case.gpuSlot(card?.pins?.get(PcPin.SLOT))
        val watts = card?.numbers?.get(PcKey.WATTS) ?: 0.0
        val cableBudget =
            when {
                !hasPsu -> 0.0
                pc.cable(CableKind.GPU16, Case.PSU_PCIE, Case.gpuPower(slot)) -> GPU_16_PIN_WATTS
                pc.cable(CableKind.PCIE8, Case.PSU_PCIE, Case.gpuPower(slot)) -> PCIE_8_PIN_WATTS
                else -> 0.0
            }
        val lanes =
            when (slot) {
                1 -> 16
                2 -> 4
                else -> 0
            }
        return Graphics(card, slot, watts, card != null && watts <= SLOT_WATTS + cableBudget, lanes)
    }

    /** This lab motherboard's firmware gives the discrete card display priority. */
    private fun displayWorks(hdmiTo: String?, gpu: Graphics): Boolean =
        when {
            hdmiTo == null -> false
            hdmiTo == Case.MB_HDMI -> gpu.card == null
            hdmiTo == Case.gpuHdmi(gpu.slot) -> gpu.powered
            else -> false
        }

    private fun psuStatus(present: Boolean, load: Double): String =
        when {
            !present -> "NONE"
            load > 1.0 -> "OVERLOAD"
            load > 0.85 -> "TIGHT"
            load < 0.6 -> "OVERSIZED"
            else -> PcFacts.GOOD
        }

    /** What the monitor shows. These are the PC's own messages, not app text. */
    private fun screenFor(status: PcStatus, running: Boolean): String =
        when (status) {
            PcStatus.FAN_ERROR -> "CPU fan error!"
            PcStatus.NO_BOOT -> "No boot drive found"
            PcStatus.BOOTS -> DESKTOP_READY
            else -> if (running) "No signal" else ""
        }

    /** Frames per second once booted, on the card if the monitor is plugged into it. */
    private fun fps(status: PcStatus, gpu: Graphics, onCard: Boolean, ram: Memory): Double {
        if (status != PcStatus.BOOTS) return 0.0
        val card = gpu.card
        val base =
            if (card != null && onCard)
                (card.numbers[PcKey.FPS] ?: DEFAULT_GPU_FPS) *
                    (if (gpu.lanes == 16) 1.0 else X4_SLOT_FPS)
            else ONBOARD_FPS
        return (base * (if (ram.status == RamStatus.SINGLE) SINGLE_CHANNEL_FPS else 1.0))
            .roundToInt()
            .toDouble()
    }
}
