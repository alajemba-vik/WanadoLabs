package com.wanadolabs.core.scene

/** One part on the bench or in the tray. Knows nothing about any particular field. */
class Part(val id: String, val type: String) {
    /** Numeric state and properties: ohms, switch position, dial position, flags as 0/1. */
    val numbers: MutableMap<String, Double> = LinkedHashMap()
    /** Text properties: colour, mode. */
    val texts: MutableMap<String, String> = LinkedHashMap()
    /** Connector name to the socket it sits in, or null when that connector is free. */
    val pins: MutableMap<String, String?> = LinkedHashMap()
    var inTray: Boolean = true
    /**
     * Where connectors that are in no socket lie on the bench, in millimetres. A part put down on
     * the mat (not in a socket and not in the tray) keeps its place here, like a part left lying on
     * a real bench.
     */
    val restingAt: MutableMap<String, PointMm> = LinkedHashMap()
    /** Fixed parts cannot be moved by the learner (the battery). */
    var fixed: Boolean = false

    fun flag(key: String): Boolean = (numbers[key] ?: 0.0) != 0.0

    /** Flips an on/off property: a switch, a power supply's rocker. */
    fun toggle(key: String) {
        numbers[key] = if (flag(key)) 0.0 else 1.0
    }

    /** Takes every connector out of its socket. */
    fun unplug() {
        for (pin in pins.keys.toList()) pins[pin] = null
    }

    fun allPinsSet(): Boolean = pins.values.all { it != null }

    fun placed(): Boolean = !inTray && allPinsSet()

    /** Out of the tray but in no socket at all: lying on the bench. */
    fun isLying(): Boolean = !inTray && pins.isNotEmpty() && pins.values.all { it == null }

    fun copy(): Part =
        Part(id, type).also {
            it.numbers.putAll(numbers)
            it.texts.putAll(texts)
            it.pins.putAll(pins)
            it.inTray = inTray
            it.fixed = fixed
            it.restingAt.putAll(restingAt)
        }
}

class Scene(val workspace: String) {
    val parts: MutableList<Part> = ArrayList()

    /** A field may model its external supply independently of internal controls. */
    var externalPowerConnected: Boolean = true

    fun part(id: String): Part? = parts.firstOrNull { it.id == id }

    /** Socket to "partId.pin" for every occupied socket, ignoring parts that may share sockets. */
    fun occupancy(sharing: (Part) -> Boolean): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (part in parts) {
            if (sharing(part)) continue
            for ((pin, socket) in part.pins) if (socket != null) out[socket] = part.id + "." + pin
        }
        return out
    }
}

data class RectMm(val x: Double, val y: Double, val w: Double, val h: Double)

data class PointMm(val x: Double, val y: Double)
