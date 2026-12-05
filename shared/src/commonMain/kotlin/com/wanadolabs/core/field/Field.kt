package com.wanadolabs.core.field

import com.wanadolabs.core.json.get
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.core.sim.Simulator
import kotlinx.serialization.json.JsonElement

/** The gestures every field can use. Implemented once by the bench UI. */
enum class ActionKind {
    PLACE,
    CONNECT,
    TOGGLE,
    PRESS,
    TURN,
    HOLD,
    PROBE,
    FLIP,
    SELECT,
}

/** One kind of part a field offers: its connectors and what the learner can do with it. */
class PartType(
    val id: String,
    val pins: List<String>,
    /**
     * True when each connector is placed on its own (wires, probes). False when the part moves as
     * one piece.
     */
    val freePins: Boolean,
    val actions: Set<ActionKind>,
    /** True when its connectors may touch sockets that are already occupied (instrument probes). */
    val sharesSockets: Boolean = false,
)

/**
 * Everything the app needs from one area of practice (electronics, later plumbing, cooking,
 * construction). core never imports anything from a field package; fields register themselves in
 * FieldRegistry.
 */
interface Field {
    val id: String
    val partTypes: Map<String, PartType>
    val simulator: Simulator

    fun socketExists(workspace: String, socket: String): Boolean

    fun allSockets(workspace: String): List<String>

    fun socketPos(workspace: String, socket: String): PointMm?

    /** Sockets that are permanently joined share a group (one breadboard strip). */
    fun socketGroup(socket: String): String

    /**
     * For a part that moves as one piece: where each connector lands if its first connector goes to
     * [anchor].
     */
    fun pinsFor(part: Part, anchor: String, workspace: String): Map<String, String>?

    /**
     * Whether one free connector of a part may go into a socket (a battery cap only fits the
     * battery).
     */
    fun pinAllowed(part: Part, pin: String, socket: String): Boolean

    fun newPart(id: String, type: String, spec: JsonElement): Part

    /**
     * Applies TOGGLE, PRESS, TURN or FLIP to a part. Returns false if the part does not support it.
     */
    fun act(part: Part, action: ActionKind, value: Double): Boolean

    /**
     * Advances time-dependent state (overheating, fuses) by [dtMs], the milliseconds since the last
     * tick, kept a Double because the heating maths works in it. May change the scene. Returns
     * event names.
     */
    fun tick(scene: Scene, result: SimResult, dtMs: Double): List<String>

    /** True when two sockets are connected through conductors in the current scene. */
    fun joined(scene: Scene, a: String, b: String): Boolean

    /** What a learner finds out by tapping a socket, e.g. "live" to true. */
    fun probe(scene: Scene, socket: String): Map<String, Any>

    /** A short name for a part as the learner would say it, e.g. "470 Ω resistor". */
    fun label(part: Part): String
}

/** Every field, registered by the field at start-up and looked up by a lab's "field". */
object FieldRegistry {
    private val fields = LinkedHashMap<String, Field>()

    fun register(field: Field) {
        fields[field.id] = field
    }

    fun get(id: String): Field? = fields[id]
}
