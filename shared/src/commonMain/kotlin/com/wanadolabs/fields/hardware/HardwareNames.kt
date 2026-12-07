package com.wanadolabs.fields.hardware

/*
 * The names the PC Hardware field shares with its lab files: part types, cable kinds, the keys of a
 * part's values, and the facts the simulation reports. Socket names live in [Case].
 */

/** The part types, as lab files name them. */
object PcPart {
    const val CPU = "cpu"
    const val PASTE = "paste"
    const val COOLER = "cooler"
    const val RAM = "ram"
    const val GPU = "gpu"
    const val SSD = "ssd"
    const val PSU = "psu"
    const val CABLE = "cable"
    const val MONITOR = "monitor"
    const val POWER = "power"
    /**
     * The case's side panel: on, it hides the inside; the first lab has the learner take it off.
     */
    const val PANEL = "panel"
}

/** What a cable is, stored as its "kind". Sockets name the kind they take. */
object CableKind {
    const val ATX24 = "atx24"
    const val EPS8 = "eps8"
    const val PCIE8 = "pcie8"
    /** The 16-pin GPU cable fits the same socket as the 8-pin PCIe one. */
    const val GPU16 = "gpu16"
    const val FAN = "fan"
    const val HDMI = "hdmi"
    const val FRONT_PANEL = "fp"
}

/** Pin names: a cable's two ends, and the one pin of each whole part. */
object PcPin {
    const val END_A = "a"
    const val END_B = "b"
    const val SOCKET = "socket"
    const val DOT = "dot"
    const val MOUNT = "mount"
    const val SLOT = "slot"
    const val BAY = "bay"
}

/** Keys of a part's values (`numbers` and `texts`). */
object PcKey {
    const val WATTS = "watts"
    const val ON = "on"
    /** A CPU turned the wrong way round in its socket. */
    const val ROTATED = "rot"
    const val GB = "gb"
    const val FPS = "fps"
    const val NAME = "name"
    const val KIND = "kind"
    const val PRESSES = "presses"
    /** The CPU temperature when the PC last stopped, so a restart doesn't read cold. */
    const val LAST_TEMP = "lastTemp"
    /** Seconds the PC has been running since the power button last started it. */
    const val UPTIME = "uptime"
    /** Thermal paste dropped on a cooler that was already fitted: it never reached the CPU. */
    const val ON_COOLER = "onCooler"
}

/** The board's debug lights, in the order the POST reaches them. */
enum class DebugLight {
    CPU,
    DRAM,
    VGA,
    BOOT,
}

/**
 * Where the POST stopped, in the order a real board checks: each status names the first problem,
 * and [BOOTS] means there was none. [debugLight] is the light that stays lit, if any.
 */
enum class PcStatus(val debugLight: DebugLight? = null) {
    OFF,
    NO_CPU_POWER(DebugLight.CPU),
    NO_CPU(DebugLight.CPU),
    NO_RAM(DebugLight.DRAM),
    OVERHEAT(DebugLight.CPU),
    SHUTDOWN,
    NO_DISPLAY(DebugLight.VGA),
    FAN_ERROR,
    NO_BOOT(DebugLight.BOOT),
    BOOTS,
}

/*
 * The statuses the simulation reports for each part, by name. A part that works as intended is
 * always GOOD, which is what labs wait for.
 */

/** Whether the CPU is in its socket, and the right way round. */
enum class CpuStatus {
    NONE,
    ROTATED,
    SEATED,
}

/** How well the CPU is cooled: no cooler, one missing its paste or fan, or a working one. */
enum class CoolingStatus {
    NONE,
    POOR,
    GOOD,
}

/** Thermal paste: none on the CPU, spread on top of a fitted cooler, or on the CPU as it should. */
enum class PasteStatus {
    NONE,
    ON_COOLER,
    GOOD,
}

/** The CPU cooler: not fitted, fitted on a CPU with no paste, or fitted on paste. */
enum class CoolerStatus {
    NONE,
    BARE,
    GOOD,
}

/** How the memory is laid out: none, one channel, two, or two in the recommended slots. */
enum class RamStatus {
    NONE,
    SINGLE,
    DUAL_OK,
    GOOD,
}

/** The graphics card: missing, short of power, in a slow slot, or working. */
enum class GpuStatus {
    NONE,
    NO_POWER,
    SLOW,
    GOOD,
}

/**
 * Why a running PC shows no picture, so Puff-Puff can say where to look: no display cable at the
 * monitor, its far end not plugged in, plugged into the board's port while a card makes the
 * picture, plugged into a card with no power, or in some other port. [NONE] when the PC is off or
 * the picture works.
 */
enum class DisplayStatus {
    NONE,
    NO_CABLE,
    CABLE_LOOSE,
    ONBOARD_PORT,
    CARD_UNPOWERED,
    WRONG_PORT,
}

/** The power supply against what the parts draw. */
enum class PsuStatus {
    NONE,
    OVERLOAD,
    TIGHT,
    OVERSIZED,
    GOOD,
}

/** Whether the power supply feeds the board standby power. */
enum class BoardPower {
    NONE,
    GOOD,
}

/** Fact names the simulation reports and labs, the monitor and the HUD read. */
object PcFacts {
    const val STATUS = "pc.status"
    const val SCREEN = "pc.screen"
    const val FPS = "pc.fps"
    const val RUNNING = "pc.running"
    const val BOARD_POWER = "board.power"
    const val BOARD_LED = "board.led"
    const val FRONT_PANEL = "fp.connected"
    const val CPU_STATUS = "cpu.status"
    const val CPU_TEMP = "cpu.temp"
    const val CPU_LAST_TEMP = "cpu.lastTemp"
    const val CPU_COOLING = "cpu.cooling"
    const val PASTE_STATUS = "paste.status"
    const val COOLER_STATUS = "cooler.status"
    const val RAM_STATUS = "ram.status"
    const val RAM_SLOTS = "ram.slots"
    const val RAM_GB = "ram.gb"
    const val GPU_STATUS = "gpu.status"
    const val GPU_LANES = "gpu.lanes"
    const val GPU_POWERED = "gpu.powered"
    const val PSU_STATUS = "psu.status"
    const val PSU_DRAW = "psu.draw"
    const val PSU_WATTS = "psu.watts"
    const val PSU_LOAD = "psu.load"
    const val DISPLAY_OK = "display.ok"
    const val DISPLAY_STATUS = "display.status"
    const val SSD_PRESENT = "ssd.present"
}
