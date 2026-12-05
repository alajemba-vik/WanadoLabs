package com.wanadolabs.core.lab

import com.wanadolabs.core.field.Field
import com.wanadolabs.core.json.boolean
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.items
import com.wanadolabs.core.json.num
import com.wanadolabs.core.json.number
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.string
import com.wanadolabs.core.json.strings
import com.wanadolabs.core.scene.Scene
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

/**
 * A test over facts and the scene. Lab files build these from JSON; nothing here knows any field.
 */
sealed class Cond {
    abstract val key: Int

    class Fact(
        override val key: Int,
        val name: String,
        val isValue: String?,
        val min: Double?,
        val max: Double?,
    ) : Cond()

    class Placed(override val key: Int, val what: String, val at: List<String>) : Cond()

    class Removed(override val key: Int, val id: String) : Cond()

    class Joined(override val key: Int, val a: String, val b: String) : Cond()

    class Event(override val key: Int, val name: String) : Cond()

    class ProbesOn(override val key: Int, val part: String, val sockets: List<String>) : Cond()

    class All(override val key: Int, val list: List<Cond>) : Cond()

    class AnyOf(override val key: Int, val list: List<Cond>) : Cond()

    class Not(override val key: Int, val cond: Cond) : Cond()

    /** True once each condition has been true in order. Remembers its progress. */
    class Seq(override val key: Int, val list: List<Cond>) : Cond()

    /** True once the inner condition has stayed true for [ms] milliseconds. */
    class Hold(override val key: Int, val cond: Cond, val ms: Double) : Cond()
}

class CondContext(
    val facts: Map<String, Any>,
    val scene: Scene,
    val field: Field,
    val events: Set<String>,
    val state: MutableMap<Int, Double>,
    val dtMs: Double,
)

class CondParser {
    companion object {
        /** The keyword that starts each kind of condition in a lab file. */
        val KEYWORDS =
            listOf(
                "all",
                "any",
                "not",
                "seq",
                "hold",
                "fact",
                "placed",
                "removed",
                "joined",
                "event",
                "probesOn",
            )
    }

    private var next = 0
    val factNames = LinkedHashSet<String>()

    fun parse(j: JsonElement?): Cond? {
        if (j == null || j is JsonNull) return null
        val k = next++
        j["all"]?.let { a ->
            return Cond.All(k, a.items.mapNotNull { parse(it) })
        }
        j["any"]?.let { a ->
            return Cond.AnyOf(k, a.items.mapNotNull { parse(it) })
        }
        j["not"]?.let { n ->
            return Cond.Not(k, parse(n) ?: throw LabFormatException("Empty 'not' condition"))
        }
        j["seq"]?.let { a ->
            return Cond.Seq(k, a.items.mapNotNull { parse(it) })
        }
        j["hold"]?.let { h ->
            return Cond.Hold(
                k,
                parse(h) ?: throw LabFormatException("Empty 'hold' condition"),
                j["ms"].num(1000.0),
            )
        }
        j["fact"]?.let { f ->
            val name = f.str()
            factNames.add(name)
            val isJ = j["is"]
            val isValue = isJ.string ?: isJ.boolean?.toString()
            return Cond.Fact(k, name, isValue, j["min"]?.number, j["max"]?.number)
        }
        j["placed"]?.let { p ->
            return Cond.Placed(k, p.str(), j["at"].strings())
        }
        j["removed"]?.let { r ->
            return Cond.Removed(k, r.str())
        }
        j["joined"]?.let { a ->
            val l = a.strings()
            if (l.size != 2) throw LabFormatException("'joined' needs two sockets")
            return Cond.Joined(k, l[0], l[1])
        }
        j["event"]?.let { e ->
            return Cond.Event(k, e.str())
        }
        j["probesOn"]?.let { a ->
            return Cond.ProbesOn(k, j["part"].str("meter"), a.strings())
        }
        throw LabFormatException("Unknown condition: $j")
    }
}

fun Cond.eval(c: CondContext): Boolean =
    when (this) {
        is Cond.Fact -> {
            val v = c.facts[name]
            when {
                v == null -> false
                isValue != null -> v.toString() == isValue
                v is Number ->
                    (min == null || v.toDouble() >= min) && (max == null || v.toDouble() <= max)
                else -> false
            }
        }
        is Cond.Placed ->
            c.scene.parts.any { p ->
                (p.id == what || p.type == what) &&
                    p.placed() &&
                    (at.isEmpty() || p.pins.values.filterNotNull().toSet() == at.toSet())
            }
        // Off the board counts as removed, whether it went back to the tray or is lying on the
        // bench.
        is Cond.Removed ->
            c.scene.part(id)?.let { it.inTray || it.pins.values.all { pin -> pin == null } } ?: true
        is Cond.Joined -> c.field.joined(c.scene, a, b)
        is Cond.Event -> name in c.events
        is Cond.ProbesOn -> {
            val p = c.scene.part(part)
            val have = p?.pins?.values?.filterNotNull()?.map { c.field.socketGroup(it) }?.sorted()
            val want = sockets.map { c.field.socketGroup(it) }.sorted()
            p != null &&
                p.allPinsSet() &&
                have == want &&
                (want.distinct().size > 1 || p.pins.values.filterNotNull().distinct().size > 1)
        }
        is Cond.All -> list.all { it.eval(c) }
        is Cond.AnyOf -> list.any { it.eval(c) }
        is Cond.Not -> !cond.eval(c)
        is Cond.Seq -> {
            var i = (c.state[key] ?: 0.0).toInt()
            if (i < list.size && list[i].eval(c)) {
                i++
                c.state[key] = i.toDouble()
            }
            i >= list.size
        }
        is Cond.Hold -> {
            val t = if (cond.eval(c)) (c.state[key] ?: 0.0) + c.dtMs else 0.0
            c.state[key] = t
            t >= ms
        }
    }

class LabFormatException(message: String) : Exception(message)
