package com.wanadolabs.fields.electronics

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.ActionKind.*
import com.wanadolabs.core.field.Field
import com.wanadolabs.core.field.PartType
import com.wanadolabs.core.json.boolean
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.number
import com.wanadolabs.core.json.string
import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.core.sim.Simulator
import com.wanadolabs.fields.electronics.sim.Breadboard
import com.wanadolabs.fields.electronics.sim.CircuitSolver
import com.wanadolabs.fields.electronics.sim.Nets
import com.wanadolabs.utils.ohmsLabel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonElement

/** The Electronics field: breadboard circuits. Registers its parts and its solver with the core. */
object ElectronicsField : Field {
    override val id = "electronics"
    override val simulator: Simulator = CircuitSolver()

    val METER_MODES = listOf("OFF", "V", "mA", "CONT")
    const val BURN_MS = 550.0
    const val FUSE_MA = 400.0

    override val partTypes: Map<String, PartType> =
        listOf(
                PartType("battery", emptyList(), false, setOf(SELECT)),
                PartType("connector", listOf("cap", "red", "black"), true, setOf(CONNECT, SELECT)),
                PartType("jumper", listOf("a", "b"), true, setOf(CONNECT, SELECT)),
                PartType("resistor", listOf("a", "b"), false, setOf(PLACE, SELECT)),
                PartType("led", listOf("anode", "cathode"), false, setOf(PLACE, FLIP, SELECT)),
                PartType("switch", listOf("p1", "p2", "p3"), false, setOf(PLACE, TOGGLE, SELECT)),
                PartType(
                    "button",
                    listOf("a1", "a2", "b1", "b2"),
                    false,
                    setOf(PLACE, PRESS, SELECT),
                ),
                PartType("pot", listOf("p1", "p2", "p3"), false, setOf(PLACE, TURN, SELECT)),
                PartType(
                    "rgb",
                    listOf("red", "cathode", "green", "blue"),
                    false,
                    setOf(PLACE, SELECT),
                ),
                PartType(
                    "meter",
                    listOf("red", "black"),
                    true,
                    setOf(PROBE, TURN, SELECT),
                    sharesSockets = true,
                ),
            )
            .associateBy { it.id }

    override fun socketExists(workspace: String, socket: String): Boolean {
        val s = Breadboard.normalise(socket)
        return s == "BAT" || Breadboard.exists(s)
    }

    override fun allSockets(workspace: String): List<String> = Breadboard.all()

    override fun socketPos(workspace: String, socket: String): PointMm? = Breadboard.pos(socket)

    override fun socketGroup(socket: String): String = Breadboard.group(socket)

    override fun pinAllowed(part: Part, pin: String, socket: String): Boolean {
        val s = Breadboard.normalise(socket)
        return if (part.type == "connector" && pin == "cap") s == "BAT" else s != "BAT"
    }

    override fun pinsFor(part: Part, anchor: String, workspace: String): Map<String, String>? {
        val a = Breadboard.normalise(anchor)
        fun at(d: Int): String? =
            if (d == 0)
                (if (Breadboard.exists(a) && Breadboard.parse(a)!!.first !in Breadboard.RAILS) a
                else null)
            else Breadboard.shift(a, d)
        fun run(names: List<String>, step: Int = 1): Map<String, String>? {
            val out = LinkedHashMap<String, String>()
            for ((i, n) in names.withIndex()) out[n] = at(i * step) ?: return null
            return out
        }
        return when (part.type) {
            "resistor" -> run(listOf("a", "b"), 5)
            "led" ->
                run(
                    if (part.flag("flip")) listOf("cathode", "anode")
                    else listOf("anode", "cathode")
                )
            "switch",
            "pot" -> run(listOf("p1", "p2", "p3"))
            "rgb" -> run(listOf("red", "cathode", "green", "blue"))
            "button" -> {
                val (row, col) = Breadboard.parse(a) ?: return null
                if (row != "E" || col + 2 > Breadboard.COLUMNS) return null
                linkedMapOf(
                    "a1" to "E:$col",
                    "a2" to "F:$col",
                    "b1" to "E:${col + 2}",
                    "b2" to "F:${col + 2}",
                )
            }
            else -> null
        }
    }

    override fun newPart(id: String, type: String, spec: JsonElement): Part {
        val t = partTypes.getValue(type)
        val p = Part(id, type)
        for (pin in t.pins) p.pins[pin] = null
        when (type) {
            "resistor" -> p.num["ohms"] = 470.0
            "led" -> p.str["color"] = "red"
            "pot" -> {
                p.num["ohms"] = 5000.0
                p.num["p"] = 0.5
            }
            "switch" -> p.num["pos"] = 0.0
            "button" -> p.num["pressed"] = 0.0
            "meter" -> p.str["mode"] = "OFF"
            "battery" -> p.fixed = true
            "jumper" -> p.str["color"] = "yellow"
        }
        var anchor: String? = null
        for ((k, v) in spec.members) {
            when {
                k == "id" || k == "type" || k == "tray" -> {}
                k == "at" -> anchor = v.string
                k in t.pins -> p.pins[k] = v.string?.let { Breadboard.normalise(it) }
                k == "on" && type == "connector" -> if (v.boolean == true) p.pins["cap"] = "BAT"
                v.number != null -> p.num[k] = v.number!!
                v.boolean != null -> p.num[k] = if (v.boolean!!) 1.0 else 0.0
                v.string != null -> p.str[k] = v.string!!
            }
        }
        if (anchor != null)
            pinsFor(p, anchor, Breadboard.TYPE)?.let { p.pins.putAll(it) }
                ?: throw IllegalArgumentException("Part '$id' does not fit at '$anchor'")
        return p
    }

    override fun act(part: Part, action: ActionKind, value: Double): Boolean {
        when (part.type to action) {
            "switch" to TOGGLE -> part.num["pos"] = if (part.flag("pos")) 0.0 else 1.0
            "button" to PRESS -> part.num["pressed"] = if (value != 0.0) 1.0 else 0.0
            "pot" to TURN -> part.num["p"] = value.coerceIn(0.0, 1.0)
            "led" to FLIP -> {
                part.num["flip"] = if (part.flag("flip")) 0.0 else 1.0
                val a = part.pins["anode"]
                part.pins["anode"] = part.pins["cathode"]
                part.pins["cathode"] = a
            }
            "meter" to TURN ->
                part.str["mode"] =
                    METER_MODES[value.roundToInt().coerceIn(0, METER_MODES.lastIndex)]
            "meter" to TOGGLE ->
                part.str["mode"] =
                    METER_MODES[
                        (METER_MODES.indexOf(part.str["mode"] ?: "OFF") + 1) % METER_MODES.size]
            else -> return false
        }
        return true
    }

    override fun tick(scene: Scene, result: SimResult, dtMs: Double): List<String> {
        val events = ArrayList<String>()
        fun burn(p: Part, factKey: String, suffix: String) {
            val dot = if (suffix.isEmpty()) "" else "$suffix."
            val status = result.facts["$factKey.status"]
            if (status == "BURNING") {
                val mA = (result.facts["$factKey.mA"] as? Double) ?: 0.0
                p.num[dot + "peakmA"] = max(p.num[dot + "peakmA"] ?: 0.0, mA)
                p.num[dot + "peakTimes"] = (p.num[dot + "peakmA"] ?: 0.0) / CircuitSolver.RATED_MA
                val t = (p.num[dot + "burnMs"] ?: 0.0) + dtMs
                p.num[dot + "burnMs"] = t
                if (t >= BURN_MS) {
                    p.num[if (suffix.isEmpty()) "dead" else "dead.$suffix"] = 1.0
                    p.num[dot + "burnMs"] = 0.0
                    events.add("$factKey.burned")
                }
            } else if ((p.num[dot + "burnMs"] ?: 0.0) != 0.0) p.num[dot + "burnMs"] = 0.0
        }
        for (p in scene.parts) {
            when (p.type) {
                "led" -> burn(p, p.id, "")
                "rgb" -> for (ch in CircuitSolver.CHANNELS) burn(p, p.id + "." + ch, ch)
                "meter" -> {
                    val raw = (result.facts[p.id + ".rawmA"] as? Double) ?: 0.0
                    if (p.str["mode"] == "mA" && !p.flag("deadFuse") && abs(raw) > FUSE_MA) {
                        p.num["deadFuse"] = 1.0
                        events.add("fuse.blown")
                    }
                }
            }
        }
        return events
    }

    override fun joined(scene: Scene, a: String, b: String): Boolean {
        val nets = Nets.build(scene)
        return nets.find(Breadboard.group(a)) == nets.find(Breadboard.group(b))
    }

    override fun probe(scene: Scene, socket: String): Map<String, Any> =
        mapOf("live" to joined(scene, socket, "BAT+"))

    override fun label(part: Part): String =
        when (part.type) {
            "resistor" -> ohmsLabel(part.num["ohms"] ?: 0.0) + " resistor"
            "led" -> "LED"
            "rgb" -> "RGB LED"
            "pot" -> "potentiometer"
            "connector" -> "snap connector"
            "jumper" -> "jumper wire"
            "meter" -> "multimeter"
            "battery" -> "9 V battery"
            "button" -> "push button"
            else -> part.type
        }
}
