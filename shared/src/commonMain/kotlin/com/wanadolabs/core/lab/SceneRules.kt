package com.wanadolabs.core.lab

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult

// What a field's scene allows (where a part fits, where a lead end may go) and what it shows (the
// facts a lab tests). The lab runner asks these; they change nothing.

/** Facts about the learner's probe taps start with this: "probe.live", "probe.dead". */
internal const val PROBE_FACTS = "probe."

/**
 * Where a one-piece part's connectors would land at [anchor], or null if it does not fit there:
 * every socket must exist and be free of other parts.
 */
internal fun Field.fit(scene: Scene, partId: String, anchor: String): Map<String, String>? {
    val part = scene.part(partId) ?: return null
    if (part.fixed) return null
    val pins = pinsFor(part, anchor, scene.workspace) ?: return null
    val taken = occupiedSockets(scene)
    for (socket in pins.values) {
        if (!socketExists(scene.workspace, socket)) return null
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
    if (!type.sharesSockets) {
        val owner = occupiedSockets(scene)[socket]
        if (owner != null && owner != "$partId.$pin") return false
    }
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
    facts[PROBE_FACTS + "live"] = liveTaps.toDouble()
    facts[PROBE_FACTS + "dead"] = deadTaps.toDouble()
    return facts
}
