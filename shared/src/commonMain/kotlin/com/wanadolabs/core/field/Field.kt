package com.wanadolabs.core.field

import com.wanadolabs.core.json.get
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.core.sim.Simulator
import kotlin.time.Duration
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
    /**
     * True for a measuring instrument (a multimeter): it stays on the bench, is never put away in
     * the parts cabinet, and is held by its probes.
     */
    val instrument: Boolean = false,
)

/** The ending of a part's status fact ("led1.status" = "BURNING"), which the coach reacts to. */
const val STATUS_FACT_SUFFIX = ".status"

/**
 * How Puff-Puff weighs a change in a part's status (the facts ending [STATUS_FACT_SUFFIX]). When
 * several change at once the one earliest in [bySeverity] is spoken (unlisted statuses rank last).
 * A part entering one of [mistakes] counts against the learner; entering one of [good] is praise. A
 * part that was [good] and is moved into one of [regressions] counts too, when the lab has a word
 * for it: a working part disturbed into a setup the lab says is not the right one.
 */
class StatusScale(
    val bySeverity: List<String>,
    val mistakes: Set<String>,
    val good: Set<String>,
    val regressions: Set<String> = emptySet(),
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

    /** Optional equipment-specific safety rules, enforced by the runner. */
    val safety: BenchSafety?
        get() = null

    /** How the coach ranks the part statuses this field's simulator reports. */
    val statusScale: StatusScale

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

    /**
     * Whether [socket] is there to plug into now. A socket on a part that is not fitted (a graphics
     * card's power socket with no card in its slot) is not, so nothing can be plugged into it.
     * Always, by default.
     */
    fun socketOpen(scene: Scene, socket: String): Boolean = true

    /**
     * Whether [socket] is a real socket made for another kind of part or plug than [part] (its free
     * connector [pin], or the whole part when null), so letting go there is a wrong move, not a
     * near miss: an SSD on a PCIe slot, a keyed plug on another header. Never, by default.
     */
    fun wrongKind(part: Part, pin: String?, socket: String): Boolean = false

    fun newPart(id: String, type: String, spec: JsonElement): Part

    /**
     * Applies TOGGLE, PRESS, TURN or FLIP to a part. Returns false if the part does not support it.
     */
    fun act(part: Part, action: ActionKind, value: Double): Boolean

    /**
     * Advances time-dependent state (overheating, fuses) by [elapsed], the time since the last
     * tick. May change the scene. Returns the names of the events it caused, each something that
     * broke ("led1.burned").
     */
    fun tick(scene: Scene, result: SimResult, elapsed: Duration): List<String>

    /**
     * Sockets outside [allSockets] that one free connector may also go to (a battery clip goes on
     * the battery). None by default.
     */
    fun extraSockets(part: Part, pin: String): List<String> = emptyList()

    /** Where a turnable part's dial sits, from 0 to 1. */
    fun dialPosition(part: Part): Double = MIDDLE

    /** True when two sockets are connected through conductors in the current scene. */
    fun joined(scene: Scene, from: String, to: String): Boolean

    /** Whether tapping [socket] finds it live: joined to the supply. */
    fun isLive(scene: Scene, socket: String): Boolean

    /** A short name for a part as the learner would say it, e.g. "470 Ω resistor". */
    fun label(part: Part): String

    /**
     * Called after [part] went into its sockets, for a field whose parts remember how they were
     * fitted (thermal paste spread on a cooler instead of the CPU). Nothing by default.
     */
    fun onPlaced(scene: Scene, part: Part) {}

    /** A socket as the bench prints it for the learner; "C:12" is hole C12. */
    fun holeName(socket: String): String = socket.replace(":", "")

    /**
     * Whether [socket] mirrors [other] across a divide that nothing crosses on its own, such as a
     * breadboard's centre gap. Never, by default.
     */
    fun acrossGap(socket: String, other: String): Boolean = false

    /**
     * Whether [part] is broken (an LED burned out), so a lab's repair is offered. By default a part
     * is broken when it carries a value whose name starts with [DAMAGE_MARK].
     */
    fun isDamaged(part: Part): Boolean = part.numbers.keys.any { it.startsWith(DAMAGE_MARK) }

    /**
     * Whether [part] is in place but joins nothing to anything else, such as a wire with both ends
     * in one strip. Never, by default.
     */
    fun connectsNothing(part: Part): Boolean = false

    /**
     * Where the supply's loop is still open, when it is: the parts either side of the gap. Null
     * when the loop is closed, the supply is off, or the field cannot tell.
     */
    fun openLoop(scene: Scene): LoopGap? = null
}

/**
 * Where a supply's loop is open: [fromPlus] is the last part reached from the + side and
 * [fromMinus] the last reached from the − side, each as [Field.label] names it, or null when that
 * side reaches no part beyond its own rail.
 */
data class LoopGap(val fromPlus: String?, val fromMinus: String?)

/** The start of the value a field sets on a broken part: "dead", or "dead.red" for one channel. */
const val DAMAGE_MARK = "dead"

/** Where a dial sits when a field does not say: in the middle. */
private const val MIDDLE = 0.5

/** Whether [part] is a measuring instrument; see [PartType.instrument]. */
fun Field.isInstrument(part: Part): Boolean = partTypes[part.type]?.instrument == true

/** Every field, registered by the field at start-up and looked up by a lab's "field". */
object FieldRegistry {
    private val fields = LinkedHashMap<String, Field>()

    fun register(field: Field) {
        fields[field.id] = field
    }

    fun get(id: String): Field? = fields[id]
}
