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

    /** The power rails along the top and bottom edges. */
    const val TOP_PLUS = "T+"
    const val TOP_MINUS = "T-"
    const val BOTTOM_PLUS = "B+"
    const val BOTTOM_MINUS = "B-"
    val RAILS = listOf(TOP_PLUS, TOP_MINUS, BOTTOM_PLUS, BOTTOM_MINUS)
    val PLUS_RAILS = setOf(TOP_PLUS, BOTTOM_PLUS)

    /** The terminal-strip rows above and below the centre channel. */
    val UPPER = listOf("A", "B", "C", "D", "E")
    val LOWER = listOf("F", "G", "H", "I", "J")

    /** Every row, top to bottom, with its distance from the board's top edge. */
    val ROW_Y: Map<String, Double> =
        linkedMapOf(
            TOP_PLUS to 4.53,
            TOP_MINUS to 7.07,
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
            BOTTOM_PLUS to 47.93,
            BOTTOM_MINUS to 50.47,
        )

    /** The battery's sockets: the snap's cap, and the + and − terminals the leads hang from. */
    const val BATTERY = "BAT"
    const val BATTERY_PLUS = "BAT+"
    const val BATTERY_MINUS = "BAT-"

    // The battery sits to the left of the board; its terminals are where the snap's studs land.
    const val BATTERY_X = -38.0
    const val BATTERY_Y = 3.0
    const val BATTERY_W = 26.5
    const val BATTERY_H = 48.5
    val BATTERY_PLUS_AT = PointMm(BATTERY_X + 0.21 * BATTERY_W, BATTERY_Y + 1.7)
    val BATTERY_MINUS_AT = PointMm(BATTERY_X + 0.72 * BATTERY_W, BATTERY_Y + 1.7)
    val BATTERY_CAP_AT = PointMm(BATTERY_X + 0.465 * BATTERY_W, BATTERY_Y + 1.7)

    /** Lab files may write the minus sign as "−"; sockets use "-". */
    fun normalise(socket: String): String = socket.replace('−', '-').trim()

    /** Row name and column, or null if the text is not a board socket. */
    fun parse(socket: String): Pair<String, Int>? {
        val name = normalise(socket)
        val colon = name.lastIndexOf(':')
        if (colon <= 0) return null
        val row = name.substring(0, colon)
        val col = name.substring(colon + 1).toIntOrNull() ?: return null
        return if (row in ROW_Y) row to col else null
    }

    fun name(row: String, col: Int): String = "$row:$col"

    fun exists(socket: String): Boolean {
        val (row, col) = parse(socket) ?: return false
        if (col < 1 || col > COLUMNS) return false
        // Rails start at column 2 and skip every sixth hole, as printed on a real half-size board.
        return if (row in RAILS) col >= 2 && (col - 2) % 6 != 5 else true
    }

    fun colX(col: Int): Double = FIRST_X + (col - 1) * PITCH

    fun pos(socket: String): PointMm? =
        when (normalise(socket)) {
            BATTERY -> BATTERY_CAP_AT
            BATTERY_PLUS -> BATTERY_PLUS_AT
            BATTERY_MINUS -> BATTERY_MINUS_AT
            else -> parse(socket)?.let { (row, col) -> PointMm(colX(col), ROW_Y.getValue(row)) }
        }

    /** Holes joined by one metal strip share a group. */
    fun group(socket: String): String {
        val name = normalise(socket)
        val (row, col) = parse(name) ?: return name
        return when (row) {
            in RAILS -> row
            in UPPER -> "U$col"
            else -> "L$col"
        }
    }

    fun all(): List<String> =
        ROW_Y.keys.flatMap { row -> (1..COLUMNS).map { col -> name(row, col) } }.filter(::exists)

    /** The socket [columns] to the right in the same row, if it is a terminal-strip hole. */
    fun shift(socket: String, columns: Int): String? {
        val (row, col) = parse(socket) ?: return null
        if (row in RAILS) return null
        return name(row, col + columns).takeIf(::exists)
    }
}
