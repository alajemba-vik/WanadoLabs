package com.wanadolabs.fields.hardware

import com.wanadolabs.core.field.ActionKind.*
import com.wanadolabs.core.json.get
import com.wanadolabs.core.scene.PointMm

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
