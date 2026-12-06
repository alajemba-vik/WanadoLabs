package com.wanadolabs.fields.hardware

import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.core.sim.Simulator
import com.wanadolabs.fields.hardware.PcPart as Type
import kotlin.math.roundToInt

/**
 * Decides what the PC does, as a pure function of the scene. It walks the same order a real
 * motherboard checks things in at power-on (the "POST"), and stops at the first problem, lighting
 * the matching debug light: CPU, DRAM, VGA or BOOT.
 */
object PcSim : Simulator {
    /** What the board itself draws, and what an expansion slot feeds a card without a cable. */
    private const val BASE_WATTS = 50.0
    private const val SLOT_WATTS = 75.0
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

    /**
     * The power supply's load as a share of its rating: over [FULL_LOAD] it cuts out, over
     * [TIGHT_LOAD] it is cutting it fine, and under [LIGHT_LOAD] it is far bigger than needed.
     */
    private const val FULL_LOAD = 1.0
    private const val TIGHT_LOAD = 0.85
    private const val LIGHT_LOAD = 0.6

    /**
     * How long (s) an overloaded power supply carries the PC before its overload protection trips:
     * it boots, then cuts out as the parts reach full power, as a real one does.
     */
    const val TRIP_AFTER_S = 3.0

    /** The monitor's text once the PC boots to its desktop. */
    const val DESKTOP_READY = "Desktop ready"

    override fun solve(scene: Scene): SimResult {
        val pc = Build(scene)
        val psu = pc.placedAt(Type.PSU, Case.PSU_BAY)
        val atx = psu != null && pc.cable(CableKind.ATX24, Case.PSU_24, Case.MB_24)
        val eps = psu != null && pc.cable(CableKind.EPS8, Case.PSU_EPS, Case.MB_EPS)
        val frontPanel = pc.cable(CableKind.FRONT_PANEL, Case.CASE_FP, Case.F_PANEL)
        val button = scene.parts.firstOrNull { it.type == Type.POWER }
        val standby = scene.externalPowerConnected && psu?.flag(PcKey.ON) == true && atx
        val running = standby && frontPanel && button?.flag(PcKey.ON) == true

        val cpu = pc.placedAt(Type.CPU, Case.CPU)
        val cpuSeated = cpu != null && !cpu.flag(PcKey.ROTATED)
        val pastePart = pc.placedAt(Type.PASTE, Case.PASTE)
        val pasteOnCooler = pastePart?.flag(PcKey.ON_COOLER) == true
        val paste = cpu != null && pastePart != null && !pasteOnCooler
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
                load > FULL_LOAD && (button?.numbers?.get(PcKey.UPTIME) ?: 0.0) >= TRIP_AFTER_S ->
                    PcStatus.SHUTDOWN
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
        facts[PcFacts.BOARD_POWER] = (if (standby) BoardPower.GOOD else BoardPower.NONE).name
        val noPicture =
            if (status == PcStatus.NO_DISPLAY) noPicture(pc, hdmiTo, gpu) else DisplayStatus.NONE
        // The VGA light means the graphics could not start. A card that starts but whose screen
        // cable is missing or in the wrong port passes that check: the light stays off.
        val light =
            status.debugLight.takeIf {
                status != PcStatus.NO_DISPLAY || noPicture == DisplayStatus.CARD_UNPOWERED
            }
        facts[PcFacts.BOARD_LED] = light?.name ?: ""
        facts[PcFacts.FRONT_PANEL] = frontPanel
        facts[PcFacts.CPU_STATUS] =
            when {
                cpu == null -> CpuStatus.NONE
                cpu.flag(PcKey.ROTATED) -> CpuStatus.ROTATED
                else -> CpuStatus.SEATED
            }.name
        facts[PcFacts.CPU_TEMP] = temp
        facts[PcFacts.CPU_LAST_TEMP] = lastTemp ?: 0.0
        facts[PcFacts.CPU_COOLING] =
            when {
                !cooler -> CoolingStatus.NONE
                !paste || !fan -> CoolingStatus.POOR
                else -> CoolingStatus.GOOD
            }.name
        facts[PcFacts.PASTE_STATUS] =
            when {
                pasteOnCooler && cooler -> PasteStatus.ON_COOLER
                paste -> PasteStatus.GOOD
                else -> PasteStatus.NONE
            }.name
        facts[PcFacts.COOLER_STATUS] =
            when {
                !cooler -> CoolerStatus.NONE
                !paste -> CoolerStatus.BARE
                else -> CoolerStatus.GOOD
            }.name
        facts[PcFacts.RAM_STATUS] = ram.status.name
        facts[PcFacts.RAM_SLOTS] = ram.slots.joinToString("+")
        facts[PcFacts.RAM_GB] = ram.sticks.sumOf { it.numbers[PcKey.GB] ?: DEFAULT_RAM_GB }
        facts[PcFacts.GPU_STATUS] = gpu.status.name
        facts[PcFacts.GPU_LANES] = gpu.lanes.toDouble()
        facts[PcFacts.GPU_POWERED] = gpu.powered
        facts[PcFacts.PSU_STATUS] = psuStatus(psu != null, load).name
        facts[PcFacts.PSU_DRAW] = draw
        facts[PcFacts.PSU_WATTS] = psuWatts
        facts[PcFacts.PSU_LOAD] = load
        facts[PcFacts.DISPLAY_OK] = display
        facts[PcFacts.DISPLAY_STATUS] = noPicture.name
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
        fun cable(
            kind: String,
            from: String,
            to: String,
        ): Boolean =
            scene.parts.any { it.texts[PcKey.KIND] == kind && !it.inTray && joins(it, from, to) }

        /** Whether a [kind] cable has an end in [socket]. */
        fun cableAt(kind: String, socket: String): Boolean =
            scene.parts.any {
                it.texts[PcKey.KIND] == kind && !it.inTray && socket in it.pins.values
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

    /** The memory sticks in place, the printed names of their slots in order, and the layout. */
    private class Memory(
        val sticks: List<Part>,
        val slots: List<String>,
        val status: RamStatus,
    )

    /**
     * Which slots hold memory. Real boards run two channels best from the colour-coded pair, or all
     * four.
     */
    private fun memory(scene: Scene): Memory {
        val sticks =
            scene.parts.filter { it.type == Type.RAM && !it.inTray && it.pins[PcPin.SLOT] != null }
        val dimms =
            sticks
                .mapNotNull { stick ->
                    Case.DIMMS.firstOrNull { it.socket == stick.pins[PcPin.SLOT] }
                }
                .sortedBy { it.label }
        val status =
            when {
                dimms.isEmpty() -> RamStatus.NONE
                dimms.map { it.channel }.toSet().size < 2 -> RamStatus.SINGLE
                dimms.toSet() == Case.DIMMS.filter { it.fillFirst }.toSet() ||
                    dimms.size == Case.DIMMS.size -> RamStatus.GOOD
                else -> RamStatus.DUAL_OK
            }
        return Memory(sticks, dimms.map { it.label }, status)
    }

    /** The graphics card, the slot it sits in, what it draws, and whether it gets enough power. */
    private class Graphics(
        val card: Part?,
        val slot: Case.ExpansionSlot?,
        val watts: Double,
        val powered: Boolean,
    ) {
        val lanes: Int
            get() = slot?.lanes ?: 0

        val status: GpuStatus
            get() =
                when {
                    card == null -> GpuStatus.NONE
                    // The wrong slot is said first: it is the placement to fix, power or not.
                    lanes < Case.FULL_LANES -> GpuStatus.SLOW
                    !powered -> GpuStatus.NO_POWER
                    else -> GpuStatus.GOOD
                }
    }

    /** The graphics card: its slot's lanes, and whether the slot plus its cable can feed it. */
    private fun graphics(pc: Build, hasPsu: Boolean): Graphics {
        val card =
            pc.scene.parts.firstOrNull {
                it.type == Type.GPU && !it.inTray && it.pins[PcPin.SLOT] != null
            }
        val slot = Case.expansionSlot(card?.pins?.get(PcPin.SLOT))
        val watts = card?.numbers?.get(PcKey.WATTS) ?: 0.0
        val cableBudget =
            when {
                !hasPsu || slot == null -> 0.0
                pc.cable(CableKind.GPU16, Case.PSU_PCIE, slot.power) -> GPU_16_PIN_WATTS
                pc.cable(CableKind.PCIE8, Case.PSU_PCIE, slot.power) -> PCIE_8_PIN_WATTS
                else -> 0.0
            }
        return Graphics(card, slot, watts, card != null && watts <= SLOT_WATTS + cableBudget)
    }

    /** This lab motherboard's firmware gives the discrete card display priority. */
    private fun displayWorks(hdmiTo: String?, gpu: Graphics): Boolean =
        when {
            hdmiTo == null -> false
            hdmiTo == Case.MB_HDMI -> gpu.card == null
            hdmiTo == gpu.slot?.display -> gpu.powered
            else -> false
        }

    /** Why the screen has no picture, for a PC that stopped at [PcStatus.NO_DISPLAY]. */
    private fun noPicture(pc: Build, hdmiTo: String?, gpu: Graphics): DisplayStatus =
        when {
            hdmiTo == null ->
                if (pc.cableAt(CableKind.HDMI, Case.MON_HDMI)) DisplayStatus.CABLE_LOOSE
                else DisplayStatus.NO_CABLE
            hdmiTo == Case.MB_HDMI -> DisplayStatus.ONBOARD_PORT
            hdmiTo == gpu.slot?.display -> DisplayStatus.CARD_UNPOWERED
            else -> DisplayStatus.WRONG_PORT
        }

    private fun psuStatus(present: Boolean, load: Double): PsuStatus =
        when {
            !present -> PsuStatus.NONE
            load > FULL_LOAD -> PsuStatus.OVERLOAD
            load > TIGHT_LOAD -> PsuStatus.TIGHT
            load < LIGHT_LOAD -> PsuStatus.OVERSIZED
            else -> PsuStatus.GOOD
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
    private fun fps(
        status: PcStatus,
        gpu: Graphics,
        onCard: Boolean,
        ram: Memory,
    ): Double {
        if (status != PcStatus.BOOTS) return 0.0
        val card = gpu.card
        val base =
            if (card != null && onCard)
                (card.numbers[PcKey.FPS] ?: DEFAULT_GPU_FPS) *
                    (if (gpu.lanes == Case.FULL_LANES) 1.0 else X4_SLOT_FPS)
            else ONBOARD_FPS
        return (base * (if (ram.status == RamStatus.SINGLE) SINGLE_CHANNEL_FPS else 1.0))
            .roundToInt()
            .toDouble()
    }
}

/** Whether [cable] runs between [from] and [to], either way round. */
internal fun joins(
    cable: Part,
    from: String,
    to: String,
): Boolean =
    cable.type == Type.CABLE && cable.pins.values.filterNotNull().toSet() == setOf(from, to)
