package com.wanadolabs.fields.hardware

import com.wanadolabs.core.scene.PointMm

/**
 * A tower case lying on its side on a desk with its side panel off, seen from above: the
 * motherboard with its sockets, slots and headers, the PSU bay under it, the rear wall on the left
 * (with the board's ports and the expansion brackets in it), the front panel on the right, and a
 * monitor standing on the desk to the left. Positions are in the drawing's millimetres, where the
 * board's 100 is a real ATX board's 305 mm (about 0.33 per mm); the renderer draws every slot,
 * header and plug from them.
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
    const val SIDE_PANEL = "SIDE_PANEL"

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

    /** The sockets outside the case, which the side panel doesn't cover. */
    val OUTSIDE = setOf(SIDE_PANEL, MON_HDMI, MB_HDMI, GPU1_HDMI, GPU2_HDMI)

    /** What can plug into a socket. Whole parts use their type; cables use their kind. */
    class Socket(
        val name: String,
        val kind: String,
        val pos: PointMm,
    )

    private fun socket(
        name: String,
        kind: String,
        x: Double,
        y: Double,
    ) = Socket(name, kind, PointMm(x, y))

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
                // The side panel covers the box from the rear wall to the front panel.
                socket(
                    SIDE_PANEL,
                    PcPart.PANEL,
                    (REAR_OUT + PANEL_RIGHT) / 2,
                    (TOP_OUT + BOTTOM_OUT) / 2,
                ),
                socket(PSU_24, CableKind.ATX24, 66.0, 131.0),
                socket(MB_24, CableKind.ATX24, 96.0, 34.0),
                socket(PSU_EPS, CableKind.EPS8, 53.0, 131.0),
                socket(MB_EPS, CableKind.EPS8, 12.0, 5.0),
                socket(PSU_PCIE, CableKind.PCIE8, 40.0, 131.0),
                socket(GPU1_PWR, CableKind.PCIE8, 86.0, 67.0),
                socket(GPU2_PWR, CableKind.PCIE8, 86.0, 95.0),
                socket(COOLER_FAN, CableKind.FAN, 50.0, 14.0),
                socket(CPU_FAN, CableKind.FAN, 60.0, 5.0),
                // The monitor's port faces down under the right-hand end of its panel.
                socket(
                    MON_HDMI,
                    CableKind.HDMI,
                    MONITOR_X + MONITOR_W / 2 - 12,
                    MONITOR_BOTTOM + 3,
                ),
                // Display ports come out through the rear wall: the board's in its I/O shield, a
                // graphics card's on its bracket.
                socket(MB_HDMI, CableKind.HDMI, REAR_PORTS_X, 42.0),
                socket(GPU1_HDMI, CableKind.HDMI, REAR_PORTS_X, 78.0),
                socket(GPU2_HDMI, CableKind.HDMI, REAR_PORTS_X, 106.0),
                socket(CASE_FP, CableKind.FRONT_PANEL, FRONT_X, 120.0),
                socket(F_PANEL, CableKind.FRONT_PANEL, 84.0, 113.0),
            )
            .associateBy { it.name }

    /**
     * A memory slot: its socket and the name printed beside it. The name's letter is its channel,
     * and [fillFirst] marks the two slots to fill first for dual channel, which the board colours.
     */
    class Dimm(
        val socket: String,
        val label: String,
        val fillFirst: Boolean,
    ) {
        val channel: Char
            get() = label.first()
    }

    /** The memory slots in board order. */
    val DIMMS =
        listOf(
            Dimm(DIMM_A1, "A1", fillFirst = false),
            Dimm(DIMM_A2, "A2", fillFirst = true),
            Dimm(DIMM_B1, "B1", fillFirst = false),
            Dimm(DIMM_B2, "B2", fillFirst = true),
        )

    /**
     * An expansion slot: its socket, the PCIe lanes it gives a graphics card, and the card's own
     * power and display sockets when it sits there.
     */
    class ExpansionSlot(
        val socket: String,
        val lanes: Int,
        val power: String,
        val display: String,
    )

    /** Every slot takes a full-size card, but only the first is wired for all 16 lanes. */
    const val FULL_LANES = 16

    val EXPANSION_SLOTS =
        listOf(
            ExpansionSlot(PCIE1, FULL_LANES, GPU1_PWR, GPU1_HDMI),
            ExpansionSlot(PCIE2, 4, GPU2_PWR, GPU2_HDMI),
        )

    /*
     * The case's walls. The rear wall (left) holds the board's I/O shield and the expansion
     * brackets; the front (right) is the plastic front panel with the power button. The top and
     * bottom walls are thinner steel.
     */
    const val REAR_OUT = -7.0
    const val REAR_IN = -2.0
    const val TOP_OUT = -7.0
    const val TOP_IN = -4.0
    const val BOTTOM_IN = 155.0
    const val BOTTOM_OUT = 158.0
    const val FRONT_IN = 104.0
    const val FRONT_OUT = 121.0
    /** The side panel's right-hand edge: it stops at the front panel, leaving the button free. */
    const val PANEL_RIGHT = FRONT_IN + 2
    /** The middle of the rear wall, where display cables plug in from outside. */
    const val REAR_PORTS_X = (REAR_OUT + REAR_IN) / 2
    /** The middle of the front panel. */
    const val FRONT_X = (FRONT_IN + 2 + FRONT_OUT) / 2

    /** The rear wall's I/O shield, round the board's own ports. */
    const val IO_TOP = 10.0
    const val IO_BOTTOM = 48.0

    /*
     * The monitor standing on the desk left of the case: a 24-inch panel (about 540 by 320 mm with
     * its bezel) at the board's scale, a clear gap from the case, its stand's foot level with the
     * case's lower half.
     */
    const val MONITOR_W = 178.0
    const val MONITOR_H = 106.0
    const val MONITOR_GAP = 30.0
    const val MONITOR_X = REAR_OUT - MONITOR_GAP - MONITOR_W / 2
    const val MONITOR_Y = 57.0
    const val MONITOR_BOTTOM = MONITOR_Y + MONITOR_H / 2
    /** Where the monitor's stand meets the desk. */
    const val MONITOR_FOOT_Y = 146.0

    /** Fixed things that are not in a socket. */
    val POWER_BUTTON = PointMm(FRONT_X, 62.0)
    /** The middle of the monitor's panel. */
    val MONITOR = PointMm(MONITOR_X, MONITOR_Y)

    /**
     * Where a cable of [kind] starts: the PSU, monitor, cooler or case connector its fixed end is
     * wired to on a real build. Null for an unknown kind.
     */
    fun sourceOf(kind: String?): String? =
        when (kind) {
            CableKind.ATX24 -> PSU_24
            CableKind.EPS8 -> PSU_EPS
            CableKind.PCIE8,
            CableKind.GPU16 -> PSU_PCIE
            CableKind.FAN -> COOLER_FAN
            CableKind.HDMI -> MON_HDMI
            CableKind.FRONT_PANEL -> CASE_FP
            else -> null
        }

    /** What plugs into [socket]: a part type or a cable kind. */
    fun kindOf(socket: String): String? = SOCKETS[socket]?.kind

    /** Where [socket] is. The drawing places slots, headers and plugs from these positions. */
    fun at(socket: String): PointMm = SOCKETS.getValue(socket).pos

    /** The expansion slot whose card owns [socket] (its power or display socket), or null. */
    fun slotOwning(socket: String): ExpansionSlot? = EXPANSION_SLOTS.firstOrNull {
        socket == it.power || socket == it.display
    }

    /** The expansion slot at [socket], or null if it is not one. */
    fun expansionSlot(socket: String?): ExpansionSlot? = EXPANSION_SLOTS.firstOrNull {
        it.socket == socket
    }
}
