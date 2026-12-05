package com.wanadolabs.fields.electronics.sim

import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.core.sim.Simulator
import com.wanadolabs.fields.electronics.DEFAULT_LED_COLOR
import com.wanadolabs.fields.electronics.DEFAULT_OHMS
import com.wanadolabs.fields.electronics.DEFAULT_POT_OHMS
import com.wanadolabs.fields.electronics.DEFAULT_POT_POSITION
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.METER_OFF
import com.wanadolabs.utils.fixed
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/**
 * A DC nodal solver for breadboard circuits: resistors, a battery, LEDs (as a forward drop that
 * conducts one way), and a multimeter. See SPEC.md section 9.4.
 */
class CircuitSolver : Simulator {

    private class Res(
        val a: String,
        val b: String,
        val ohms: Double,
        val part: Part?,
        val tag: String,
    )

    private class Led(
        val key: String,
        val a: String,
        val k: String,
        val vf: Double,
        val dead: Boolean,
    ) {
        var on = true
        var amps = 0.0
        var va = 0.0
        var vk = 0.0
    }

    override fun solve(scene: Scene): SimResult {
        val nets = Nets.build(scene)
        val facts = LinkedHashMap<String, Any>()
        val ground = nets.find("BAT-")
        val plus = nets.find("BAT+")
        val shorted = ground == plus
        fun root(p: Part, pin: String): String = nets.find(Breadboard.group(p.pins[pin]!!))

        val resistors = ArrayList<Res>()
        val leds = ArrayList<Led>()
        var meter: Part? = null
        for (p in scene.parts) {
            if (p.inTray || !p.allPinsSet()) {
                // Parts that are not fully placed still report, so labs can refer to them from the
                // start.
                when (p.type) {
                    "meter" -> meter = p
                    "led" -> idle(facts, p.id, p.flag("dead"))
                    "rgb" -> for (ch in CHANNELS) idle(facts, p.id + "." + ch, p.flag("dead.$ch"))
                    "resistor" -> {
                        facts[p.id + ".watts"] = 0.0
                        facts[p.id + ".overheating"] = false
                    }
                    "pot" ->
                        facts[p.id + ".ohms"] =
                            maxOf(
                                1.0,
                                (p.num["p"] ?: DEFAULT_POT_POSITION) *
                                    (p.num["ohms"] ?: DEFAULT_POT_OHMS),
                            )
                }
                continue
            }
            when (p.type) {
                "resistor" ->
                    resistors.add(
                        Res(root(p, "a"), root(p, "b"), p.num["ohms"] ?: DEFAULT_OHMS, p, "r")
                    )
                "pot" -> {
                    val total = p.num["ohms"] ?: DEFAULT_POT_OHMS
                    val pos = (p.num["p"] ?: DEFAULT_POT_POSITION).coerceIn(0.0, 1.0)
                    resistors.add(
                        Res(root(p, "p1"), root(p, "p2"), maxOf(1.0, pos * total), null, "pot")
                    )
                    resistors.add(
                        Res(
                            root(p, "p2"),
                            root(p, "p3"),
                            maxOf(1.0, (1 - pos) * total),
                            null,
                            "pot",
                        )
                    )
                    facts[p.id + ".ohms"] = maxOf(1.0, pos * total)
                }
                "led" ->
                    leds.add(
                        Led(
                            p.id,
                            root(p, "anode"),
                            root(p, "cathode"),
                            VF[p.str["color"] ?: DEFAULT_LED_COLOR] ?: 2.0,
                            p.flag("dead"),
                        )
                    )
                "rgb" ->
                    for (ch in CHANNELS) leds.add(
                        Led(
                            p.id + "." + ch,
                            root(p, ch),
                            root(p, "cathode"),
                            RGB_VF.getValue(ch),
                            p.flag("dead.$ch"),
                        )
                    )
                "meter" -> {
                    meter = p
                    when (p.str["mode"]) {
                        "V" ->
                            resistors.add(
                                Res(root(p, "red"), root(p, "black"), 1.0e7, null, "meter")
                            )
                        "mA" ->
                            if (!p.flag("deadFuse"))
                                resistors.add(
                                    Res(root(p, "red"), root(p, "black"), 0.1, null, "meter")
                                )
                    }
                }
            }
        }

        val index = HashMap<String, Int>()
        fun node(r: String): Int = if (r == ground) -1 else index.getOrPut(r) { index.size }
        node(plus)
        for (r in resistors) {
            node(r.a)
            node(r.b)
        }
        for (l in leds) {
            node(l.a)
            node(l.k)
        }
        meter?.let { m ->
            if (m.allPinsSet() && !m.inTray) {
                node(root(m, "red"))
                node(root(m, "black"))
            }
        }
        val n = index.size
        var v = DoubleArray(n)
        fun volt(r: String): Double {
            val i = node(r)
            return if (i < 0) 0.0 else v[i]
        }

        if (!shorted) {
            for (l in leds) l.on = !l.dead && l.a != l.k
            var round = 0
            while (round++ < 20) {
                val g = Array(n) { DoubleArray(n) }
                val rhs = DoubleArray(n)
                fun stamp(a: Int, b: Int, c: Double) {
                    if (a >= 0) g[a][a] += c
                    if (b >= 0) g[b][b] += c
                    if (a >= 0 && b >= 0) {
                        g[a][b] -= c
                        g[b][a] -= c
                    }
                }
                for (i in 0 until n) g[i][i] += LEAK
                for (r in resistors) if (r.a != r.b) stamp(node(r.a), node(r.b), 1.0 / r.ohms)
                val ip = node(plus)
                stamp(ip, -1, SOURCE_G)
                if (ip >= 0) rhs[ip] += BATTERY_V * SOURCE_G
                for (l in leds) if (l.on) {
                    val a = node(l.a)
                    val k = node(l.k)
                    stamp(a, k, SOURCE_G)
                    if (a >= 0) rhs[a] += l.vf * SOURCE_G
                    if (k >= 0) rhs[k] -= l.vf * SOURCE_G
                }
                v = gauss(g, rhs)
                var changed = false
                for (l in leds) {
                    if (l.dead || l.a == l.k) {
                        l.amps = 0.0
                        continue
                    }
                    l.va = volt(l.a)
                    l.vk = volt(l.k)
                    if (l.on) {
                        l.amps = SOURCE_G * (l.va - l.vk - l.vf)
                        if (l.amps < 0) {
                            l.on = false
                            l.amps = 0.0
                            changed = true
                        }
                    } else if (l.va - l.vk > l.vf + 1e-6) {
                        l.on = true
                        changed = true
                    }
                }
                if (!changed) break
            }
        }

        // ---- Facts ----
        for (l in leds) {
            val mA = if (shorted) 0.0 else clean(l.amps * 1000)
            val status =
                when {
                    l.dead -> "BURNED"
                    mA > MAX_MA -> "BURNING"
                    mA > RATED_MA -> "OVER"
                    mA >= 10 -> "GOOD"
                    mA >= 2 -> "DIM"
                    mA > 0.05 -> "FAINT"
                    !shorted && l.vk - l.va > 0.5 -> "REVERSED"
                    else -> "OFF"
                }
            facts[l.key + ".mA"] = mA
            facts[l.key + ".status"] = status
            facts[l.key + ".brightness"] = if (l.dead) 0.0 else min(1.5, (mA / RATED_MA).pow(0.6))
        }
        for (r in resistors) {
            val p = r.part ?: continue
            val amps = if (shorted || r.a == r.b) 0.0 else (volt(r.a) - volt(r.b)) / r.ohms
            val watts = clean(amps * amps * r.ohms)
            facts[p.id + ".watts"] = watts
            facts[p.id + ".overheating"] = watts > RESISTOR_RATING_W
        }
        val batterymA = if (shorted) 0.0 else clean((BATTERY_V - volt(plus)) * SOURCE_G * 1000)
        facts["battery.mA"] = batterymA
        facts["circuit.status"] = if (shorted) "SHORT" else if (batterymA > 0.05) "OK" else "OPEN"

        meter?.let { m ->
            val mode = m.str["mode"] ?: METER_OFF
            val ready = !m.inTray && m.allPinsSet()
            var value = 0.0
            var raw = 0.0
            var beep = false
            val text: String
            when {
                mode == METER_OFF -> text = ""
                mode == "mA" && m.flag("deadFuse") -> text = "FUSE"
                !ready -> text = if (mode == "CONT") "OL" else "0.00"
                mode == "V" -> {
                    value =
                        if (shorted) 0.0 else clean(volt(root(m, "red")) - volt(root(m, "black")))
                    text = fixed(value, 2)
                }
                mode == "mA" -> {
                    raw =
                        if (shorted) 0.0
                        else (volt(root(m, "red")) - volt(root(m, "black"))) / 0.1 * 1000
                    value = clean(raw)
                    text = if (abs(value) > ElectronicsField.FUSE_MA) "OVER" else fixed(value, 1)
                }
                else -> {
                    val powered = Nets.connectorOn(scene)
                    val resistance =
                        if (powered) null
                        else resistanceBetween(root(m, "red"), root(m, "black"), resistors)
                    text =
                        when {
                            powered -> "PWR"
                            resistance != null && resistance < CONTINUITY_OHMS -> {
                                beep = true
                                fixed(resistance, 1)
                            }
                            else -> "OL"
                        }
                }
            }
            facts[m.id + ".status"] =
                when {
                    mode == METER_OFF -> "OFF"
                    text == "FUSE" || text == "PWR" -> text
                    mode == "V" && value < -0.05 -> "NEG"
                    beep -> "BEEP"
                    else -> "OK"
                }
            facts[m.id + ".mode"] = mode
            facts[m.id + ".value"] = value
            facts[m.id + ".rawmA"] = raw
            facts[m.id + ".text"] = text
            facts[m.id + ".beep"] = beep
        }
        return SimResult(facts)
    }

    private fun idle(facts: MutableMap<String, Any>, key: String, dead: Boolean) {
        facts["$key.mA"] = 0.0
        facts["$key.status"] = if (dead) "BURNED" else "OFF"
        facts["$key.brightness"] = 0.0
    }

    private fun clean(x: Double): Double = if (abs(x) < 1e-6) 0.0 else x

    /**
     * Inject a unit test current through the unpowered resistive network and read the equivalent
     * resistance.
     */
    private fun resistanceBetween(a: String, b: String, resistors: List<Res>): Double? {
        if (a == b) return 0.0
        val connected = linkedSetOf(a)
        do {
            val before = connected.size
            for (r in resistors) if (r.a in connected || r.b in connected) {
                connected.add(r.a)
                connected.add(r.b)
            }
        } while (connected.size > before)
        if (b !in connected) return null

        val index = (connected - b).withIndex().associate { it.value to it.index }
        val g = Array(index.size) { DoubleArray(index.size) }
        for (r in resistors) {
            if (r.a == r.b || r.a !in connected) continue
            val i = index[r.a]
            val j = index[r.b]
            val conductance = 1.0 / r.ohms
            if (i != null) g[i][i] += conductance
            if (j != null) g[j][j] += conductance
            if (i != null && j != null) {
                g[i][j] -= conductance
                g[j][i] -= conductance
            }
        }
        val terminal = index.getValue(a)
        val current = DoubleArray(index.size)
        current[terminal] = 1.0
        return gauss(g, current)[terminal]
    }

    private fun gauss(a: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val n = b.size
        for (col in 0 until n) {
            var pivot = col
            for (r in col + 1 until n) if (abs(a[r][col]) > abs(a[pivot][col])) pivot = r
            if (pivot != col) {
                val t = a[pivot]
                a[pivot] = a[col]
                a[col] = t
                val tb = b[pivot]
                b[pivot] = b[col]
                b[col] = tb
            }
            val d = a[col][col]
            if (abs(d) < 1e-300) continue
            for (r in col + 1 until n) {
                val f = a[r][col] / d
                if (f == 0.0) continue
                for (c in col until n) a[r][c] -= f * a[col][c]
                b[r] -= f * b[col]
            }
        }
        val x = DoubleArray(n)
        for (r in n - 1 downTo 0) {
            var s = b[r]
            for (c in r + 1 until n) s -= a[r][c] * x[c]
            x[r] = if (abs(a[r][r]) < 1e-300) 0.0 else s / a[r][r]
        }
        return x
    }

    companion object {
        const val BATTERY_V = 9.0
        const val RATED_MA = 20.0
        const val MAX_MA = 30.0
        const val RESISTOR_RATING_W = 0.25
        /** 0.01 ohm in series with every source. A numerical guard, not a teaching value. */
        const val SOURCE_G = 100.0
        const val LEAK = 1.0e-12
        const val CONTINUITY_OHMS = 100.0
        val CHANNELS = listOf("red", "green", "blue")
        val VF = mapOf("red" to 2.0, "yellow" to 2.1, "green" to 2.1, "blue" to 3.0, "white" to 3.0)
        val RGB_VF = mapOf("red" to 2.0, "green" to 3.0, "blue" to 3.0)
    }
}
