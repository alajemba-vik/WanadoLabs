package com.wanadolabs.fields.electronics.sim

import com.wanadolabs.core.scene.PointMm

/**
 * A half-size solderless breadboard, in millimetres from its top-left corner. Sockets are named
 * "<row>:<column>", for example "A:7" or "T+:8".
 */
object Breadboard {
    const val TYPE = "breadboard-half"
    const val WIDTH = 82.0
    const val HEIGHT = 55.0
    const val PITCH = 2.54
    const val FIRST_X = 4.17
    const val COLUMNS = 30

    val RAILS = listOf("T+", "T-", "B+", "B-")
    val UPPER = listOf("A", "B", "C", "D", "E")
    val LOWER = listOf("F", "G", "H", "I", "J")
    val ROW_Y: Map<String, Double> =
        linkedMapOf(
            "T+" to 4.53,
            "T-" to 7.07,
            "A" to 13.53,
            "B" to 16.07,
            "C" to 18.61,
            "D" to 21.15,
            "E" to 23.69,
            "F" to 31.31,
            "G" to 33.85,
            "H" to 36.39,
            "I" to 38.93,
            "J" to 41.47,
            "B+" to 47.93,
            "B-" to 50.47,
        )

    // The battery sits to the left of the board.
    const val BAT_X = -38.0
    const val BAT_Y = 3.0
    const val BAT_W = 26.5
    const val BAT_H = 48.5
    val BAT_PLUS = PointMm(BAT_X + 0.21 * BAT_W, BAT_Y + 1.7)
    val BAT_MINUS = PointMm(BAT_X + 0.72 * BAT_W, BAT_Y + 1.7)
    val BAT_CAP = PointMm(BAT_X + 0.465 * BAT_W, BAT_Y + 1.7)

    fun normalise(socket: String): String = socket.replace('−', '-').trim()

    /** Row name and column, or null if the text is not a board socket. */
    fun parse(socket: String): Pair<String, Int>? {
        val s = normalise(socket)
        val i = s.lastIndexOf(':')
        if (i <= 0) return null
        val row = s.substring(0, i)
        val col = s.substring(i + 1).toIntOrNull() ?: return null
        return if (row in ROW_Y) row to col else null
    }

    fun name(row: String, col: Int): String = "$row:$col"

    fun exists(socket: String): Boolean {
        val (row, col) = parse(socket) ?: return false
        if (col < 1 || col > COLUMNS) return false
        return if (row in RAILS) col >= 2 && (col - 2) % 6 != 5 else true
    }

    fun colX(col: Int): Double = FIRST_X + (col - 1) * PITCH

    fun pos(socket: String): PointMm? =
        when (normalise(socket)) {
            "BAT" -> BAT_CAP
            "BAT+" -> BAT_PLUS
            "BAT-" -> BAT_MINUS
            else -> parse(socket)?.let { (row, col) -> PointMm(colX(col), ROW_Y.getValue(row)) }
        }

    /** Holes joined by one metal strip share a group. */
    fun group(socket: String): String {
        val s = normalise(socket)
        val (row, col) = parse(s) ?: return s
        return when (row) {
            in RAILS -> row
            in UPPER -> "U$col"
            else -> "L$col"
        }
    }

    fun all(): List<String> {
        val out = ArrayList<String>()
        for (row in ROW_Y.keys) for (col in 1..COLUMNS) {
            val n = name(row, col)
            if (exists(n)) out.add(n)
        }
        return out
    }

    /** The socket [dCol] columns to the right in the same row, if it is a terminal-strip hole. */
    fun shift(socket: String, dCol: Int): String? {
        val (row, col) = parse(socket) ?: return null
        if (row in RAILS) return null
        val n = name(row, col + dCol)
        return if (exists(n)) n else null
    }
}
