package com.wanadolabs.fields.hardware

import com.wanadolabs.core.scene.PointMm

/**
 * The open PC case: a motherboard with its sockets, slots and headers, the PSU bay under it, the
 * case's front panel on the left and a monitor beside it. Positions are in millimetres of the
 * drawing, not of a real ATX board; the renderer draws every slot, header and plug from them.
 */
object Case {
    const val TYPE = "pc-case"
    const val BOARD_W = 100.0
    const val BOARD_H = 118.0

    // Sockets for whole parts.
    const val CPU = "CPU"
    const val PASTE = "PASTE"
    const val COOLER = "COOLER"
    const val DIMM_A1 = "DIMM_A1"
    const val DIMM_A2 = "DIMM_A2"
    const val DIMM_B1 = "DIMM_B1"
    const val DIMM_B2 = "DIMM_B2"
    const val M2 = "M2_1"
    const val PCIE1 = "PCIE1"
    const val PCIE2 = "PCIE2"
    const val PSU_BAY = "PSU_BAY"

    // Cable ends. Each cable kind has exactly one source on the PSU, monitor or case, and one or
    // more targets.
    const val PSU_24 = "PSU_24"
    const val MB_24 = "MB_24"
    const val PSU_EPS = "PSU_EPS"
    const val MB_EPS = "MB_EPS"
    const val PSU_PCIE = "PSU_PCIE"
    const val GPU1_PWR = "GPU1_PWR"
    const val GPU2_PWR = "GPU2_PWR"
    const val COOLER_FAN = "COOLER_FAN"
    const val CPU_FAN = "CPU_FAN"
    const val MON_HDMI = "MON_HDMI"
    const val MB_HDMI = "MB_HDMI"
    const val GPU1_HDMI = "GPU1_HDMI"
    const val GPU2_HDMI = "GPU2_HDMI"
    const val CASE_FP = "CASE_FP"
    const val F_PANEL = "F_PANEL"

    /** What can plug into a socket. Whole parts use their type; cables use their kind. */
    class Socket(val name: String, val kind: String, val pos: PointMm)

    private fun socket(name: String, kind: String, x: Double, y: Double) =
        Socket(name, kind, PointMm(x, y))

    val SOCKETS: Map<String, Socket> =
        listOf(
                socket(CPU, PcPart.CPU, 36.0, 28.0),
                socket(PASTE, PcPart.PASTE, 36.0, 28.0),
                socket(COOLER, PcPart.COOLER, 36.0, 28.0),
                socket(DIMM_A1, PcPart.RAM, 64.0, 30.0),
                socket(DIMM_A2, PcPart.RAM, 70.0, 30.0),
                socket(DIMM_B1, PcPart.RAM, 76.0, 30.0),
                socket(DIMM_B2, PcPart.RAM, 82.0, 30.0),
                socket(M2, PcPart.SSD, 40.0, 56.0),
                socket(PCIE1, PcPart.GPU, 46.0, 70.0),
                socket(PCIE2, PcPart.GPU, 46.0, 98.0),
                socket(PSU_BAY, PcPart.PSU, 50.0, 140.0),
                socket(PSU_24, CableKind.ATX24, 66.0, 131.0),
                socket(MB_24, CableKind.ATX24, 96.0, 34.0),
                socket(PSU_EPS, CableKind.EPS8, 53.0, 131.0),
                socket(MB_EPS, CableKind.EPS8, 12.0, 5.0),
                socket(PSU_PCIE, CableKind.PCIE8, 40.0, 131.0),
                socket(GPU1_PWR, CableKind.PCIE8, 86.0, 67.0),
                socket(GPU2_PWR, CableKind.PCIE8, 86.0, 95.0),
                socket(COOLER_FAN, CableKind.FAN, 50.0, 14.0),
                socket(CPU_FAN, CableKind.FAN, 60.0, 5.0),
                socket(MON_HDMI, CableKind.HDMI, -14.0, 40.0),
                socket(MB_HDMI, CableKind.HDMI, 4.0, 44.0),
                socket(GPU1_HDMI, CableKind.HDMI, 8.0, 78.0),
                socket(GPU2_HDMI, CableKind.HDMI, 8.0, 106.0),
                socket(CASE_FP, CableKind.FRONT_PANEL, -27.0, 120.0),
                socket(F_PANEL, CableKind.FRONT_PANEL, 14.0, 113.0),
            )
            .associateBy { it.name }

    /** The memory slots in board order, by their printed names. */
    val DIMMS = listOf("A1" to DIMM_A1, "A2" to DIMM_A2, "B1" to DIMM_B1, "B2" to DIMM_B2)

    /** The two memory slots to fill first for dual channel; the board colours them. */
    val FILL_FIRST = setOf("A2", "B2")

    /** Fixed things that are not in a socket. */
    val POWER_BUTTON = PointMm(-27.0, 62.0)
    val MONITOR = PointMm(-27.0, 19.0)

    /** What plugs into [socket]: a part type or a cable kind. */
    fun kindOf(socket: String): String? = SOCKETS[socket]?.kind

    /** Where [socket] is. The drawing places slots, headers and plugs from these positions. */
    fun at(socket: String): PointMm = SOCKETS.getValue(socket).pos

    /** Which expansion slot (1 or 2) a graphics card sits in, or 0 for none. */
    fun gpuSlot(socket: String?): Int =
        when (socket) {
            PCIE1 -> 1
            PCIE2 -> 2
            else -> 0
        }

    /** The graphics card's power and display sockets for expansion slot [slot]. */
    fun gpuPower(slot: Int) = "GPU${slot}_PWR"

    fun gpuHdmi(slot: Int) = "GPU${slot}_HDMI"
}
