package com.wanadolabs.core.lab

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult

// What a field's scene allows (where a part fits, where a lead end may go), the learner's moves
// that follow those rules, and what the scene shows (the facts a lab tests). The lab runner calls
// these; each move returns false, changing nothing, when it is not allowed.

/** Facts about the learner's probe taps start with this: "probe.live", "probe.dead". */
internal const val PROBE_FACTS = "probe."

/**
 * What a probe tap found: a live hole or a dead one. The same words name the tap counts in the
 * facts and in a probe step's "need" in the lab file.
 */
internal const val LIVE_TAP = "live"
internal const val DEAD_TAP = "dead"

/**
 * Where a one-piece part's connectors would land at [anchor], or null if it does not fit there:
 * every socket must exist, be open ([Field.socketOpen]) and be free of other parts.
 */
internal fun Field.fit(scene: Scene, partId: String, anchor: String): Map<String, String>? {
    val part = scene.part(partId) ?: return null
    if (part.fixed) return null
    val pins = pinsFor(part, anchor, scene.workspace) ?: return null
    val taken = occupiedSockets(scene)
    for (socket in pins.values) {
        if (!socketExists(scene.workspace, socket) || !socketOpen(scene, socket)) return null
        val owner = taken[socket]
        if (owner != null && !owner.startsWith("$partId.")) return null
    }
    return pins
}

/** Whether one free connector (a wire end, a probe) may go into [socket]. */
internal fun Field.canSetPin(scene: Scene, partId: String, pin: String, socket: String): Boolean {
    val part = scene.part(partId) ?: return false
    val type = partTypes[part.type] ?: return false
    if (part.fixed || !type.freePins || pin !in part.pins) return false
    if (!socketExists(scene.workspace, socket) || !pinAllowed(part, pin, socket)) return false
    if (!socketOpen(scene, socket)) return false
    if (!type.sharesSockets) {
        val owner = occupiedSockets(scene)[socket]
        if (owner != null && owner != "$partId.$pin") return false
    }
    return true
}

/** Plugs a one-piece part in at [anchor], when it fits there. */
internal fun Field.place(scene: Scene, partId: String, anchor: String): Boolean {
    val pins = fit(scene, partId, anchor) ?: return false
    val part = scene.part(partId) ?: return false
    for ((pin, socket) in pins) part.pins[pin] = socket
    part.inTray = false
    part.restingAt.clear()
    onPlaced(scene, part)
    return true
}

/** Moves one free connector into [socket], or lifts it out with null. */
internal fun Field.setPin(scene: Scene, partId: String, pin: String, socket: String?): Boolean {
    val part = scene.part(partId) ?: return false
    if (socket != null && !canSetPin(scene, partId, pin, socket)) return false
    if (socket == null && (part.fixed || pin !in part.pins)) return false
    part.pins[pin] = socket
    if (socket != null) part.restingAt.remove(pin)
    part.inTray = false
    return true
}

/** Lays a movable part's connectors on the bench at the spots in [at], out of their sockets. */
internal fun Scene.rest(partId: String, at: Map<String, PointMm>): Boolean {
    val part = part(partId) ?: return false
    if (part.fixed) return false
    for ((pin, spot) in at) if (pin in part.pins) {
        part.pins[pin] = null
        part.restingAt[pin] = spot
    }
    part.inTray = false
    return true
}

/** Puts a movable part back in the parts tray, out of every socket. */
internal fun Scene.toTray(partId: String): Boolean {
    val part = part(partId) ?: return false
    if (part.fixed) return false
    part.unplug()
    part.restingAt.clear()
    part.inTray = true
    return true
}

/** Occupied sockets, ignoring parts whose connectors may share them (instrument probes). */
private fun Field.occupiedSockets(scene: Scene): Map<String, String> = scene.occupancy {
    partTypes[it.type]?.sharesSockets == true
}

/**
 * Everything a lab may test, as facts: the simulator's own, then for each part whether it is
 * placed, its numbers ("led1.dead") and which strip each connector is in ("led1.at.anode"), then
 * how many probe taps found live and dead holes.
 */
internal fun Field.factsOf(
    scene: Scene,
    result: SimResult,
    liveTaps: Int,
    deadTaps: Int,
): Map<String, Any> {
    val facts = LinkedHashMap<String, Any>(result.facts)
    for (part in scene.parts) {
        facts[part.id + ".placed"] = part.placed()
        for ((key, value) in part.numbers) facts[part.id + "." + key] = value
        for ((pin, socket) in part.pins) facts[part.id + ".at." + pin] =
            if (socket == null) "" else socketGroup(socket)
    }
    facts[PROBE_FACTS + LIVE_TAP] = liveTaps.toDouble()
    facts[PROBE_FACTS + DEAD_TAP] = deadTaps.toDouble()
    return facts
}
