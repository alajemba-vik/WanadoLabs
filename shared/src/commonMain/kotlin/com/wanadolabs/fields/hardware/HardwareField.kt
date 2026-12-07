package com.wanadolabs.fields.hardware

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.ActionKind.*
import com.wanadolabs.core.field.BenchSafety
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PartType
import com.wanadolabs.core.field.StatusScale
import com.wanadolabs.core.field.buildPart
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.core.sim.Simulator
import com.wanadolabs.core.sim.numberFact
import com.wanadolabs.fields.hardware.PcPart as Type
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlinx.serialization.json.JsonElement

/** The PC Hardware field: build a desktop PC part by part. */
object HardwareField : Field {
    /** The workshop's catalogue id, as lab files and Lab Studio name it. */
    const val ID = "hardware"

    override val id = ID
    override val simulator: Simulator = PcSim
    override val safety: BenchSafety = HardwareSafety

    /**
     * A part reported working is good news. Two statuses are wrong placements, and cost like a
     * hint: a CPU seated the wrong way round, and a graphics card put in the slow 4-lane slot. They
     * count only when the learner's move makes them (a lab that starts that way doesn't), and a
     * removal never does. The build's other statuses are steps the labs teach (no RAM yet, an
     * overheat to watch), not mistakes. Every part's working status is named GOOD.
     */
    private val GOOD = GpuStatus.GOOD.name

    /**
     * Why there is no picture outranks the PC's own "no display" status, which changes with it, so
     * Puff-Puff names the cause rather than only the symptom.
     */
    private val NO_PICTURE = DisplayStatus.entries - DisplayStatus.NONE

    override val statusScale =
        StatusScale(
            bySeverity =
                listOf(CpuStatus.ROTATED.name, GpuStatus.SLOW.name) +
                    NO_PICTURE.map { it.name } +
                    GOOD,
            mistakes = setOf(CpuStatus.ROTATED.name, GpuStatus.SLOW.name),
            good = setOf(GOOD),
            // Memory moved off A2 and B2 into another dual-channel pair still works, but Puff-Puff
            // says the manual's pair comes first.
            regressions = setOf(RamStatus.DUAL_OK.name),
        )

    override val partTypes: Map<String, PartType> =
        listOf(
                PartType(Type.CPU, listOf(PcPin.SOCKET), false, setOf(PLACE, FLIP, SELECT)),
                PartType(Type.PASTE, listOf(PcPin.DOT), false, setOf(PLACE, SELECT)),
                PartType(Type.COOLER, listOf(PcPin.MOUNT), false, setOf(PLACE, SELECT)),
                PartType(Type.RAM, listOf(PcPin.SLOT), false, setOf(PLACE, SELECT)),
                PartType(Type.GPU, listOf(PcPin.SLOT), false, setOf(PLACE, SELECT)),
                PartType(Type.SSD, listOf(PcPin.SLOT), false, setOf(PLACE, SELECT)),
                PartType(Type.PSU, listOf(PcPin.BAY), false, setOf(PLACE, TOGGLE, SELECT)),
                PartType(
                    Type.CABLE,
                    listOf(PcPin.END_A, PcPin.END_B),
                    true,
                    setOf(CONNECT, SELECT),
                ),
                PartType(Type.MONITOR, emptyList(), false, setOf(SELECT)),
                PartType(Type.POWER, emptyList(), false, setOf(PRESS, SELECT)),
                PartType(Type.PANEL, listOf(PcPin.MOUNT), false, setOf(PLACE, SELECT)),
            )
            .associateBy { it.id }

    override fun socketExists(workspace: String, socket: String): Boolean = socket in Case.SOCKETS

    override fun allSockets(workspace: String): List<String> = Case.SOCKETS.keys.toList()

    override fun socketPos(workspace: String, socket: String): PointMm? = Case.SOCKETS[socket]?.pos

    override fun socketGroup(socket: String): String = socket

    /**
     * The one pin of a whole part (a CPU's socket, a card's slot). Cables are placed end by end and
     * the monitor and power button are fixed, so they have none.
     */
    fun anchorPin(type: String): String? = partTypes[type]?.pins?.singleOrNull()

    override fun pinsFor(
        part: Part,
        anchor: String,
        workspace: String,
    ): Map<String, String>? {
        val pin = anchorPin(part.type) ?: return null
        return if (Case.kindOf(anchor) == part.type) mapOf(pin to anchor) else null
    }

    /** The graphics card's power socket takes either the 8-pin PCIe or the 16-pin cable. */
    override fun pinAllowed(
        part: Part,
        pin: String,
        socket: String,
    ): Boolean =
        part.type == Type.CABLE &&
            Case.kindOf(socket) ==
                when (val kind = part.texts[PcKey.KIND]) {
                    CableKind.GPU16 -> CableKind.PCIE8
                    else -> kind
                }

    /** Every socket takes one kind of part or plug; any other kind is the wrong one. */
    override fun wrongKind(
        part: Part,
        pin: String?,
        socket: String,
    ): Boolean {
        val kind = Case.kindOf(socket) ?: return false
        return if (pin == null) anchorPin(part.type) != null && kind != part.type
        else part.type == Type.CABLE && !pinAllowed(part, pin, socket)
    }

    /**
     * A graphics card's power and display sockets are on the card, so they are there only while a
     * card sits in that slot: a cable dropped near the empty slot below can't go into nothing.
     * While the side panel is on, nothing inside the case can be reached: only the sockets outside
     * it (the monitor's, the rear ports and the panel's own place) are open.
     */
    override fun socketOpen(scene: Scene, socket: String): Boolean {
        if (socket !in Case.OUTSIDE && panelOn(scene)) return false
        val slot = Case.slotOwning(socket) ?: return true
        return scene.parts.any {
            it.type == Type.GPU && !it.inTray && it.pins[PcPin.SLOT] == slot.socket
        }
    }

    override fun newPart(
        id: String,
        type: String,
        spec: JsonElement,
    ): Part =
        buildPart(id, type, spec, Case.TYPE) {
            when (type) {
                Type.CPU -> {
                    numbers[PcKey.ROTATED] = 0.0
                    numbers[PcKey.WATTS] = DEFAULT_CPU_WATTS
                }
                Type.PSU -> {
                    numbers[PcKey.ON] = 0.0
                    numbers[PcKey.WATTS] = DEFAULT_PSU_WATTS
                }
                Type.GPU -> {
                    numbers[PcKey.WATTS] = DEFAULT_GPU_WATTS
                    numbers[PcKey.FPS] = DEFAULT_GPU_FPS
                    texts[PcKey.NAME] = DEFAULT_GPU_NAME
                }
                Type.RAM -> numbers[PcKey.GB] = DEFAULT_RAM_GB
                Type.SSD -> numbers[PcKey.GB] = DEFAULT_SSD_GB
                Type.CABLE -> texts[PcKey.KIND] = CableKind.ATX24
                Type.POWER -> {
                    numbers[PcKey.ON] = 0.0
                    numbers[PcKey.PRESSES] = 0.0
                }
                Type.MONITOR -> fixed = true
            }
        }

    override fun act(
        part: Part,
        action: ActionKind,
        value: Double,
    ): Boolean {
        when (part.type to action) {
            Type.CPU to FLIP -> part.toggle(PcKey.ROTATED)
            Type.PSU to TOGGLE -> part.toggle(PcKey.ON)
            Type.POWER to PRESS ->
                if (value != 0.0) {
                    part.numbers[PcKey.PRESSES] = (part.numbers[PcKey.PRESSES] ?: 0.0) + 1
                    part.toggle(PcKey.ON)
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
    override fun tick(
        scene: Scene,
        result: SimResult,
        elapsed: Duration,
    ): List<String> {
        val status = result.facts[PcFacts.STATUS]
        val cpuTemp = result.facts.numberFact(PcFacts.CPU_TEMP)
        // A real board cuts power when a CPU reaches its protection limit. Keep the last observed
        // temperature on the CPU so the monitor does not misleadingly jump back to room
        // temperature the instant it switches off. Once cooling works, the latest measurement
        // replaces the old shutdown reading.
        val lastTemp =
            when (status) {
                PcStatus.OVERHEAT.name -> cpuTemp ?: PcSim.NO_COOLER_C
                PcStatus.BOOTS.name -> cpuTemp ?: PcSim.COOL_C
                else -> null
            }
        if (lastTemp != null)
            scene.parts.firstOrNull { it.type == Type.CPU }?.numbers?.set(PcKey.LAST_TEMP, lastTemp)

        // Paste spread on a cooler comes away with it when the cooler is lifted off.
        if (result.facts[PcFacts.COOLER_STATUS] == CoolerStatus.NONE.name)
            for (part in scene.parts) if (part.flag(PcKey.ON_COOLER) && !part.inTray) {
                part.unplug()
                part.restingAt.clear()
                part.inTray = true
            }

        // How long the PC has run, so an overloaded power supply trips a moment after it starts.
        val running = result.facts[PcFacts.RUNNING] == true
        for (part in scene.parts) if (part.type == Type.POWER) {
            if (running)
                part.numbers[PcKey.UPTIME] =
                    (part.numbers[PcKey.UPTIME] ?: 0.0) + elapsed.inWholeMilliseconds / 1000.0
            else part.numbers.remove(PcKey.UPTIME)
        }

        val standby = result.facts[PcFacts.BOARD_POWER] == BoardPower.GOOD.name
        val frontPanel = result.facts[PcFacts.FRONT_PANEL] == true
        val shutdown = status == PcStatus.SHUTDOWN.name || status == PcStatus.OVERHEAT.name
        if (!standby || !frontPanel || shutdown) {
            for (part in scene.parts) if (part.type == Type.POWER && part.flag(PcKey.ON))
                part.numbers[PcKey.ON] = 0.0
        }
        return emptyList()
    }

    /** Whether the case's side panel is on it, hiding the inside. */
    fun panelOn(scene: Scene): Boolean =
        scene.parts.any {
            it.type == Type.PANEL && !it.inTray && it.pins[PcPin.MOUNT] == Case.SIDE_PANEL
        }

    /**
     * Paste dropped while a cooler is fitted lands on the cooler, not the CPU; it stays marked so
     * until it is put on again.
     */
    override fun onPlaced(scene: Scene, part: Part) {
        if (part.type == Type.GPU) replug(scene, part)
        if (part.type != Type.PASTE) return
        val cooled =
            scene.parts.any {
                it.type == Type.COOLER && !it.inTray && Case.COOLER in it.pins.values
            }
        if (cooled) part.numbers[PcKey.ON_COOLER] = 1.0 else part.numbers.remove(PcKey.ON_COOLER)
    }

    /**
     * A card lifted out of its slot leaves its cables' plugs lying where its sockets were. Put back
     * in that slot, the plugs lying there go into it again, so none is drawn on its socket
     * unplugged.
     */
    private fun replug(scene: Scene, card: Part) {
        val slot = Case.expansionSlot(card.pins[PcPin.SLOT]) ?: return
        for (socket in listOf(slot.power, slot.display)) {
            if (scene.parts.any { socket in it.pins.values }) continue
            val at = Case.at(socket)
            for (cable in scene.parts) {
                if (cable.type != Type.CABLE || cable.inTray) continue
                val end =
                    cable.restingAt.entries
                        .firstOrNull { (pin, spot) ->
                            spot == at && cable.pins[pin] == null && pinAllowed(cable, pin, socket)
                        }
                        ?.key ?: continue
                cable.pins[end] = socket
                cable.restingAt.remove(end)
                break
            }
        }
    }

    override fun joined(
        scene: Scene,
        from: String,
        to: String,
    ): Boolean = from == to || scene.parts.any { joins(it, from, to) }

    /** No socket in a PC case is live to the touch. */
    override fun isLive(scene: Scene, socket: String): Boolean = false

    /** A socket by the name printed beside it on the board or the case. */
    override fun holeName(socket: String): String =
        Case.expansionSlot(socket)?.let { "PCIe x${it.lanes}" }
            ?: Case.DIMMS.firstOrNull { it.socket == socket }?.label
            ?: when (socket) {
                Case.M2 -> "M.2"
                Case.MB_24 -> "24-PIN"
                Case.MB_EPS -> "CPU 8-PIN"
                Case.PSU_BAY -> "PSU BAY"
                Case.SIDE_PANEL -> "side panel"
                else -> socket
            }

    override fun label(part: Part): String =
        when (part.type) {
            Type.CPU -> "CPU"
            Type.PASTE -> "thermal paste"
            Type.COOLER -> "CPU cooler"
            Type.RAM -> "${(part.numbers[PcKey.GB] ?: DEFAULT_RAM_GB).roundToInt()} GB RAM stick"
            Type.GPU -> "${part.texts[PcKey.NAME] ?: "graphics"} graphics card"
            Type.SSD -> "M.2 SSD"
            Type.PSU ->
                "${(part.numbers[PcKey.WATTS] ?: DEFAULT_PSU_WATTS).roundToInt()} W power supply"
            Type.MONITOR -> "monitor"
            Type.POWER -> "power button"
            Type.PANEL -> "side panel"
            Type.CABLE ->
                when (part.texts[PcKey.KIND]) {
                    CableKind.ATX24 -> "24-pin power cable"
                    CableKind.EPS8 -> "8-pin CPU power cable"
                    CableKind.PCIE8 -> "PCIe power cable"
                    CableKind.GPU16 -> "16-pin GPU power cable"
                    CableKind.FAN -> "fan cable"
                    CableKind.HDMI -> "display cable"
                    CableKind.FRONT_PANEL -> "front-panel cable"
                    else -> "cable"
                }
            else -> part.type
        }
}
