package com.wanadolabs.core.lab

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.json.boolean
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.items
import com.wanadolabs.core.json.number
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.string
import com.wanadolabs.core.json.strings
import com.wanadolabs.core.scene.Scene
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

/**
 * A test over facts and the scene. Lab files build these from JSON; nothing here knows any field.
 * [slot] is the condition's own place in the runner's state map, used by the conditions that
 * remember progress ([Seq] and [Hold]).
 */
sealed class Condition {
    abstract val slot: Int

    /**
     * The fact [name] equals [expected] (written "is"), or, without one, is a number between [min]
     * and [max] (each optional).
     */
    class Fact(
        override val slot: Int,
        val name: String,
        val expected: String?,
        val min: Double?,
        val max: Double?,
    ) : Condition()

    /** A part, by id or type, plugged in fully, optionally into exactly the sockets [at]. */
    class Placed(override val slot: Int, val partOrType: String, val at: List<String>) : Condition()

    class Removed(override val slot: Int, val id: String) : Condition()

    class Joined(override val slot: Int, val from: String, val to: String) : Condition()

    class Event(override val slot: Int, val name: String) : Condition()

    class ProbesOn(override val slot: Int, val part: String, val sockets: List<String>) :
        Condition()

    class All(override val slot: Int, val conditions: List<Condition>) : Condition()

    class AnyOf(override val slot: Int, val conditions: List<Condition>) : Condition()

    class Not(override val slot: Int, val condition: Condition) : Condition()

    /** True once each condition has been true in order. Remembers its progress. */
    class Seq(override val slot: Int, val conditions: List<Condition>) : Condition()

    /** True once the inner condition has stayed true for [duration] ("ms" in a lab file). */
    class Hold(override val slot: Int, val condition: Condition, val duration: Duration) :
        Condition()
}

/** The keyword that starts each kind of condition in a lab file, in the order they are tried. */
enum class ConditionKeyword(val json: String) {
    ALL("all"),
    ANY("any"),
    NOT("not"),
    SEQ("seq"),
    HOLD("hold"),
    FACT("fact"),
    PLACED("placed"),
    REMOVED("removed"),
    JOINED("joined"),
    EVENT("event"),
    PROBES_ON("probesOn");

    companion object {
        /** The keyword [json] starts with, or null when it is not a condition. */
        fun of(json: JsonElement?): ConditionKeyword? = entries.firstOrNull {
            json[it.json] != null
        }
    }
}

/**
 * What a condition is evaluated against: the bench now, and [elapsed], the time since the last
 * check.
 */
class ConditionContext(
    val facts: Map<String, Any>,
    val scene: Scene,
    val field: Field,
    val events: Set<String>,
    val state: MutableMap<Int, Double>,
    val elapsed: Duration,
)

/**
 * Builds conditions from a lab file. One parser is used for a whole lab, so every condition gets
 * its own state slot, and it collects the fact names the lab refers to for the lab checker.
 */
class ConditionParser {
    private var nextSlot = 0
    val factNames = LinkedHashSet<String>()

    fun parse(json: JsonElement?): Condition? {
        if (json == null || json is JsonNull) return null
        val slot = nextSlot++
        val keyword =
            ConditionKeyword.of(json) ?: throw LabFormatException("Unknown condition: $json")
        val value = json[keyword.json]
        return when (keyword) {
            ConditionKeyword.ALL -> Condition.All(slot, parseList(value))
            ConditionKeyword.ANY -> Condition.AnyOf(slot, parseList(value))
            ConditionKeyword.NOT ->
                Condition.Not(
                    slot,
                    parse(value) ?: throw LabFormatException("Empty 'not' condition"),
                )
            ConditionKeyword.SEQ -> Condition.Seq(slot, parseList(value))
            ConditionKeyword.HOLD ->
                Condition.Hold(
                    slot,
                    parse(value) ?: throw LabFormatException("Empty 'hold' condition"),
                    json["ms"].number?.milliseconds ?: DEFAULT_HOLD,
                )
            ConditionKeyword.FACT -> {
                val name = value.str()
                factNames.add(name)
                val expected = json["is"]
                Condition.Fact(
                    slot,
                    name,
                    expected.string ?: expected.boolean?.toString(),
                    json["min"]?.number,
                    json["max"]?.number,
                )
            }
            ConditionKeyword.PLACED -> Condition.Placed(slot, value.str(), json["at"].strings())
            ConditionKeyword.REMOVED -> Condition.Removed(slot, value.str())
            ConditionKeyword.JOINED -> {
                val sockets = value.strings()
                if (sockets.size != 2) throw LabFormatException("'joined' needs two sockets")
                Condition.Joined(slot, sockets[0], sockets[1])
            }
            ConditionKeyword.EVENT -> Condition.Event(slot, value.str())
            ConditionKeyword.PROBES_ON ->
                Condition.ProbesOn(slot, json["part"].str(DEFAULT_PROBE_PART), value.strings())
        }
    }

    private fun parseList(json: JsonElement?): List<Condition> = json.items.mapNotNull { parse(it) }

    private companion object {
        /** How long a "hold" lasts when the lab gives no "ms". */
        val DEFAULT_HOLD = 1.seconds
        /** The instrument whose probes a "probesOn" condition watches when the lab names none. */
        const val DEFAULT_PROBE_PART = "meter"
    }
}

fun Condition.eval(context: ConditionContext): Boolean =
    when (this) {
        is Condition.Fact -> {
            val value = context.facts[name]
            when {
                value == null -> false
                expected != null -> value.toString() == expected
                value is Number ->
                    (min == null || value.toDouble() >= min) &&
                        (max == null || value.toDouble() <= max)
                else -> false
            }
        }
        is Condition.Placed ->
            context.scene.parts.any { part ->
                (part.id == partOrType || part.type == partOrType) &&
                    part.placed() &&
                    (at.isEmpty() || part.pins.values.filterNotNull().toSet() == at.toSet())
            }
        // Off the board counts as removed, whether it went back to the tray or lies on the bench.
        is Condition.Removed ->
            context.scene.part(id)?.let { it.inTray || it.pins.values.all { pin -> pin == null } }
                ?: true
        is Condition.Joined -> context.field.joined(context.scene, from, to)
        is Condition.Event -> name in context.events
        is Condition.ProbesOn -> probesOn(context)
        is Condition.All -> conditions.all { it.eval(context) }
        is Condition.AnyOf -> conditions.any { it.eval(context) }
        is Condition.Not -> !condition.eval(context)
        is Condition.Seq -> {
            var reached = (context.state[slot] ?: 0.0).toInt()
            if (reached < conditions.size && conditions[reached].eval(context)) {
                reached++
                context.state[slot] = reached.toDouble()
            }
            reached >= conditions.size
        }
        // The state holds how long the condition has held so far, in milliseconds.
        is Condition.Hold -> {
            val held =
                if (condition.eval(context))
                    (context.state[slot] ?: 0.0).milliseconds + context.elapsed
                else Duration.ZERO
            context.state[slot] = held.toDouble(DurationUnit.MILLISECONDS)
            held >= duration
        }
    }

/**
 * Whether this condition waits on where parts sit (placed, removed, joined, probes in holes) rather
 * than only on facts and events. A step waiting on such a condition asks the learner to act on one
 * spot of the bench, so Lab Studio's checker wants that spot named as the step's target.
 */
fun Condition.dependsOnPlacement(): Boolean =
    when (this) {
        is Condition.Placed,
        is Condition.Removed,
        is Condition.Joined,
        is Condition.ProbesOn -> true
        is Condition.Fact,
        is Condition.Event -> false
        is Condition.All -> conditions.any { it.dependsOnPlacement() }
        is Condition.AnyOf -> conditions.any { it.dependsOnPlacement() }
        is Condition.Seq -> conditions.any { it.dependsOnPlacement() }
        is Condition.Not -> condition.dependsOnPlacement()
        is Condition.Hold -> condition.dependsOnPlacement()
    }

/**
 * Every probe of the part sits in the wanted strips. When the wanted sockets are all in one strip,
 * the probes must still be in different holes.
 */
private fun Condition.ProbesOn.probesOn(context: ConditionContext): Boolean {
    val probe = context.scene.part(part) ?: return false
    val sockets = probe.pins.values.filterNotNull()
    val have = sockets.map { context.field.socketGroup(it) }.sorted()
    val want = this.sockets.map { context.field.socketGroup(it) }.sorted()
    return probe.allPinsSet() &&
        have == want &&
        (want.distinct().size > 1 || sockets.distinct().size > 1)
}

class LabFormatException(message: String) : Exception(message)
