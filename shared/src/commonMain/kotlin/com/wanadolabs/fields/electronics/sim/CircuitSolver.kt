package com.wanadolabs.fields.electronics.sim

import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.core.sim.Simulator
import com.wanadolabs.fields.electronics.CircuitStatus
import com.wanadolabs.fields.electronics.DEFAULT_LED_COLOR
import com.wanadolabs.fields.electronics.DEFAULT_OHMS
import com.wanadolabs.fields.electronics.DEFAULT_POT_OHMS
import com.wanadolabs.fields.electronics.DEFAULT_POT_POSITION
import com.wanadolabs.fields.electronics.ElectronicsFacts as Facts
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.ElectronicsPart as Type
import com.wanadolabs.fields.electronics.LedStatus
import com.wanadolabs.fields.electronics.MeterMode
import com.wanadolabs.fields.electronics.MeterStatus
import com.wanadolabs.fields.electronics.MeterText
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.utils.fixed
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/**
 * A DC nodal solver for breadboard circuits: resistors, a battery, LEDs (as a forward drop that
 * conducts one way), and a multimeter.
 */
class CircuitSolver : Simulator {

    /** A resistance between two nets. [part] is set for a real resistor, whose heat is reported. */
    private class Resistance(val from: String, val to: String, val ohms: Double, val part: Part?)

    /** An LED (or one RGB channel): a fixed forward drop that only conducts anode to cathode. */
    private class Diode(
        val key: String,
        val anode: String,
        val cathode: String,
        val forwardVolts: Double,
        val dead: Boolean,
    ) {
        var conducting = true
        var amps = 0.0
        var anodeVolts = 0.0
        var cathodeVolts = 0.0

        /** Both legs in one strip: no voltage can ever reach across it. */
        val bridged: Boolean
            get() = anode == cathode
    }

    /** One solve: the nets, what was found on the board, and the voltage at each node. */
    private class Circuit(val nets: UnionFind) {
        val ground = nets.find(Breadboard.BATTERY_MINUS)
        val plus = nets.find(Breadboard.BATTERY_PLUS)
        val shorted = ground == plus
        val resistances = ArrayList<Resistance>()
        val diodes = ArrayList<Diode>()
        var meter: Part? = null
        var volts = DoubleArray(0)
        private val nodes = HashMap<String, Int>()

        val nodeCount: Int
            get() = nodes.size

        fun net(part: Part, pin: String): String =
            nets.find(Breadboard.group(checkNotNull(part.pins[pin]) { "$pin is not placed" }))

        /** The matrix row of [net]. Ground is the reference and has none (-1). */
        fun node(net: String): Int = if (net == ground) -1 else nodes.getOrPut(net) { nodes.size }

        fun voltage(net: String): Double {
            val row = node(net)
            return if (row < 0) 0.0 else volts[row]
        }
    }

    override fun solve(scene: Scene): SimResult {
        val facts = LinkedHashMap<String, Any>()
        val circuit = Circuit(Nets.build(scene))
        collect(scene, circuit, facts)
        numberNodes(circuit)
        if (!circuit.shorted) settleDiodes(circuit)
        reportDiodes(circuit, facts)
        reportResistors(circuit, facts)
        val batteryMilliamps =
            if (circuit.shorted) 0.0
            else clean((BATTERY_V - circuit.voltage(circuit.plus)) * SOURCE_G * 1000)
        facts[Facts.BATTERY_MA] = batteryMilliamps
        facts[Facts.CIRCUIT_STATUS] =
            when {
                circuit.shorted -> CircuitStatus.SHORT
                batteryMilliamps > TRACE_MA -> CircuitStatus.OK
                else -> CircuitStatus.OPEN
            }.name
        circuit.meter?.let { reportMeter(scene, circuit, it, facts) }
        return SimResult(facts)
    }

    /** Turns every placed part into resistances and diodes. */
    private fun collect(scene: Scene, circuit: Circuit, facts: MutableMap<String, Any>) {
        for (part in scene.parts) {
            if (part.inTray || !part.allPinsSet()) {
                reportUnplaced(part, circuit, facts)
                continue
            }
            when (part.type) {
                Type.RESISTOR ->
                    circuit.resistances.add(
                        Resistance(
                            circuit.net(part, Pin.A),
                            circuit.net(part, Pin.B),
                            part.num[PartKey.OHMS] ?: DEFAULT_OHMS,
                            part,
                        )
                    )
                Type.POT -> {
                    val total = part.num[PartKey.OHMS] ?: DEFAULT_POT_OHMS
                    val wiper =
                        (part.num[PartKey.POSITION] ?: DEFAULT_POT_POSITION).coerceIn(0.0, 1.0)
                    val (p1, p2, p3) = Pin.THREE.map { circuit.net(part, it) }
                    circuit.resistances.add(Resistance(p1, p2, maxOf(1.0, wiper * total), null))
                    circuit.resistances.add(
                        Resistance(p2, p3, maxOf(1.0, (1 - wiper) * total), null)
                    )
                    facts[Facts.ohms(part.id)] = maxOf(1.0, wiper * total)
                }
                Type.LED ->
                    circuit.diodes.add(
                        Diode(
                            part.id,
                            circuit.net(part, Pin.ANODE),
                            circuit.net(part, Pin.CATHODE),
                            FORWARD_VOLTS[part.str[PartKey.COLOR] ?: DEFAULT_LED_COLOR] ?: 2.0,
                            part.flag(PartKey.DEAD),
                        )
                    )
                Type.RGB ->
                    for (channel in Pin.RGB_CHANNELS) circuit.diodes.add(
                        Diode(
                            Facts.channel(part.id, channel),
                            circuit.net(part, channel),
                            circuit.net(part, Pin.CATHODE),
                            RGB_FORWARD_VOLTS.getValue(channel),
                            part.flag(PartKey.dead(channel)),
                        )
                    )
                Type.METER -> {
                    circuit.meter = part
                    val probes = { ohms: Double ->
                        Resistance(
                            circuit.net(part, Pin.RED),
                            circuit.net(part, Pin.BLACK),
                            ohms,
                            null,
                        )
                    }
                    when (MeterMode.of(part.str[PartKey.MODE])) {
                        MeterMode.VOLTS -> circuit.resistances.add(probes(METER_VOLTS_OHMS))
                        MeterMode.MILLIAMPS ->
                            if (!part.flag(PartKey.DEAD_FUSE))
                                circuit.resistances.add(probes(METER_SHUNT_OHMS))
                        else -> {}
                    }
                }
            }
        }
    }

    /** Parts not fully placed still report, so labs can refer to them from the start. */
    private fun reportUnplaced(part: Part, circuit: Circuit, facts: MutableMap<String, Any>) {
        when (part.type) {
            Type.METER -> circuit.meter = part
            Type.LED -> idle(facts, part.id, part.flag(PartKey.DEAD))
            Type.RGB ->
                for (channel in Pin.RGB_CHANNELS) idle(
                    facts,
                    Facts.channel(part.id, channel),
                    part.flag(PartKey.dead(channel)),
                )
            Type.RESISTOR -> {
                facts[Facts.watts(part.id)] = 0.0
                facts[Facts.overheating(part.id)] = false
            }
            Type.POT ->
                facts[Facts.ohms(part.id)] =
                    maxOf(
                        1.0,
                        (part.num[PartKey.POSITION] ?: DEFAULT_POT_POSITION) *
                            (part.num[PartKey.OHMS] ?: DEFAULT_POT_OHMS),
                    )
        }
    }

    /** Gives every net a matrix row, in a fixed order so results are repeatable. */
    private fun numberNodes(circuit: Circuit) {
        circuit.node(circuit.plus)
        for (resistance in circuit.resistances) {
            circuit.node(resistance.from)
            circuit.node(resistance.to)
        }
        for (diode in circuit.diodes) {
            circuit.node(diode.anode)
            circuit.node(diode.cathode)
        }
        circuit.meter?.let { meter ->
            if (meter.allPinsSet() && !meter.inTray) {
                circuit.node(circuit.net(meter, Pin.RED))
                circuit.node(circuit.net(meter, Pin.BLACK))
            }
        }
        circuit.volts = DoubleArray(circuit.nodeCount)
    }

    /**
     * Guesses which LEDs conduct, solves, and corrects the guess until it holds: an LED driven
     * backwards turns off, one with more than its forward drop across it turns on.
     */
    private fun settleDiodes(circuit: Circuit) {
        for (diode in circuit.diodes) diode.conducting = !diode.dead && !diode.bridged
        for (round in 0 until MAX_DIODE_ROUNDS) {
            val (conductance, injected) = nodalSystem(circuit)
            circuit.volts = gauss(conductance, injected)
            var changed = false
            for (diode in circuit.diodes) {
                if (diode.dead || diode.bridged) {
                    diode.amps = 0.0
                    continue
                }
                diode.anodeVolts = circuit.voltage(diode.anode)
                diode.cathodeVolts = circuit.voltage(diode.cathode)
                val across = diode.anodeVolts - diode.cathodeVolts
                if (diode.conducting) {
                    diode.amps = SOURCE_G * (across - diode.forwardVolts)
                    if (diode.amps < 0) {
                        diode.conducting = false
                        diode.amps = 0.0
                        changed = true
                    }
                } else if (across > diode.forwardVolts + 1e-6) {
                    diode.conducting = true
                    changed = true
                }
            }
            if (!changed) break
        }
    }

    /**
     * The nodal equations G·v = i: every resistance's conductance, the battery and each conducting
     * LED as a voltage source behind [SOURCE_G], and a tiny leak to ground so no node floats.
     */
    private fun nodalSystem(circuit: Circuit): Pair<Array<DoubleArray>, DoubleArray> {
        val size = circuit.nodeCount
        val conductance = Array(size) { DoubleArray(size) }
        val injected = DoubleArray(size)
        fun stamp(from: Int, to: Int, siemens: Double) {
            if (from >= 0) conductance[from][from] += siemens
            if (to >= 0) conductance[to][to] += siemens
            if (from >= 0 && to >= 0) {
                conductance[from][to] -= siemens
                conductance[to][from] -= siemens
            }
        }
        for (i in 0 until size) conductance[i][i] += LEAK
        for (resistance in circuit.resistances) if (resistance.from != resistance.to)
            stamp(circuit.node(resistance.from), circuit.node(resistance.to), 1.0 / resistance.ohms)
        val plus = circuit.node(circuit.plus)
        stamp(plus, -1, SOURCE_G)
        if (plus >= 0) injected[plus] += BATTERY_V * SOURCE_G
        for (diode in circuit.diodes) if (diode.conducting) {
            val anode = circuit.node(diode.anode)
            val cathode = circuit.node(diode.cathode)
            stamp(anode, cathode, SOURCE_G)
            if (anode >= 0) injected[anode] += diode.forwardVolts * SOURCE_G
            if (cathode >= 0) injected[cathode] -= diode.forwardVolts * SOURCE_G
        }
        return conductance to injected
    }

    private fun reportDiodes(circuit: Circuit, facts: MutableMap<String, Any>) {
        for (diode in circuit.diodes) {
            val milliamps = if (circuit.shorted) 0.0 else clean(diode.amps * 1000)
            val status =
                when {
                    diode.dead -> LedStatus.BURNED
                    milliamps > MAX_MA -> LedStatus.BURNING
                    milliamps > RATED_MA -> LedStatus.OVER
                    milliamps >= GOOD_MA -> LedStatus.GOOD
                    milliamps >= DIM_MA -> LedStatus.DIM
                    milliamps > TRACE_MA -> LedStatus.FAINT
                    !circuit.shorted && diode.cathodeVolts - diode.anodeVolts > 0.5 ->
                        LedStatus.REVERSED
                    else -> LedStatus.OFF
                }
            facts[Facts.milliamps(diode.key)] = milliamps
            facts[Facts.status(diode.key)] = status.name
            facts[Facts.brightness(diode.key)] =
                if (diode.dead) 0.0 else min(1.5, (milliamps / RATED_MA).pow(0.6))
        }
    }

    private fun reportResistors(circuit: Circuit, facts: MutableMap<String, Any>) {
        for (resistance in circuit.resistances) {
            val part = resistance.part ?: continue
            val amps =
                if (circuit.shorted || resistance.from == resistance.to) 0.0
                else
                    (circuit.voltage(resistance.from) - circuit.voltage(resistance.to)) /
                        resistance.ohms
            val watts = clean(amps * amps * resistance.ohms)
            facts[Facts.watts(part.id)] = watts
            facts[Facts.overheating(part.id)] = watts > RESISTOR_RATING_W
        }
    }

    /** What the multimeter's display shows, and the numbers behind it. */
    private class Reading(
        val text: String,
        val value: Double = 0.0,
        val rawMilliamps: Double = 0.0,
        val beep: Boolean = false,
    )

    private fun reportMeter(
        scene: Scene,
        circuit: Circuit,
        meter: Part,
        facts: MutableMap<String, Any>,
    ) {
        val mode = MeterMode.of(meter.str[PartKey.MODE])
        val reading = read(scene, circuit, meter, mode)
        val status =
            when {
                mode == MeterMode.OFF -> MeterStatus.OFF
                reading.text == MeterText.FUSE -> MeterStatus.FUSE
                reading.text == MeterText.POWERED -> MeterStatus.PWR
                mode == MeterMode.VOLTS && reading.value < -0.05 -> MeterStatus.NEG
                reading.beep -> MeterStatus.BEEP
                else -> MeterStatus.OK
            }
        facts[Facts.status(meter.id)] = status.name
        facts[Facts.meterMode(meter.id)] = mode.label
        facts[Facts.meterValue(meter.id)] = reading.value
        facts[Facts.meterRawMilliamps(meter.id)] = reading.rawMilliamps
        facts[Facts.meterText(meter.id)] = reading.text
        facts[Facts.meterBeep(meter.id)] = reading.beep
    }

    private fun read(scene: Scene, circuit: Circuit, meter: Part, mode: MeterMode): Reading {
        val ready = !meter.inTray && meter.allPinsSet()
        fun across() =
            circuit.voltage(circuit.net(meter, Pin.RED)) -
                circuit.voltage(circuit.net(meter, Pin.BLACK))
        return when {
            mode == MeterMode.OFF -> Reading("")
            mode == MeterMode.MILLIAMPS && meter.flag(PartKey.DEAD_FUSE) -> Reading(MeterText.FUSE)
            !ready -> Reading(if (mode == MeterMode.CONTINUITY) MeterText.OPEN else MeterText.IDLE)
            mode == MeterMode.VOLTS -> {
                val volts = if (circuit.shorted) 0.0 else clean(across())
                Reading(fixed(volts, 2), value = volts)
            }
            mode == MeterMode.MILLIAMPS -> {
                val raw = if (circuit.shorted) 0.0 else across() / METER_SHUNT_OHMS * 1000
                val milliamps = clean(raw)
                val text =
                    if (abs(milliamps) > ElectronicsField.FUSE_MA) MeterText.OVER
                    else fixed(milliamps, 1)
                Reading(text, value = milliamps, rawMilliamps = raw)
            }
            // Continuity: a real meter refuses to measure resistance in a powered circuit.
            Nets.connectorOn(scene) -> Reading(MeterText.POWERED)
            else -> {
                val ohms =
                    resistanceBetween(
                        circuit.net(meter, Pin.RED),
                        circuit.net(meter, Pin.BLACK),
                        circuit.resistances,
                    )
                if (ohms != null && ohms < CONTINUITY_OHMS) Reading(fixed(ohms, 1), beep = true)
                else Reading(MeterText.OPEN)
            }
        }
    }

    private fun idle(facts: MutableMap<String, Any>, key: String, dead: Boolean) {
        facts[Facts.milliamps(key)] = 0.0
        facts[Facts.status(key)] = (if (dead) LedStatus.BURNED else LedStatus.OFF).name
        facts[Facts.brightness(key)] = 0.0
    }

    /** Rounds numerical noise to zero, so an open circuit reads exactly 0. */
    private fun clean(x: Double): Double = if (abs(x) < 1e-6) 0.0 else x

    /**
     * Injects a unit test current through the unpowered resistive network and reads the equivalent
     * resistance, or null if nothing joins [from] to [to].
     */
    private fun resistanceBetween(
        from: String,
        to: String,
        resistances: List<Resistance>,
    ): Double? {
        if (from == to) return 0.0
        val connected = linkedSetOf(from)
        do {
            val before = connected.size
            for (resistance in resistances) if (
                resistance.from in connected || resistance.to in connected
            ) {
                connected.add(resistance.from)
                connected.add(resistance.to)
            }
        } while (connected.size > before)
        if (to !in connected) return null

        val index = (connected - to).withIndex().associate { it.value to it.index }
        val conductance = Array(index.size) { DoubleArray(index.size) }
        for (resistance in resistances) {
            if (resistance.from == resistance.to || resistance.from !in connected) continue
            val row = index[resistance.from]
            val column = index[resistance.to]
            val siemens = 1.0 / resistance.ohms
            if (row != null) conductance[row][row] += siemens
            if (column != null) conductance[column][column] += siemens
            if (row != null && column != null) {
                conductance[row][column] -= siemens
                conductance[column][row] -= siemens
            }
        }
        val terminal = index.getValue(from)
        val current = DoubleArray(index.size)
        current[terminal] = 1.0
        return gauss(conductance, current)[terminal]
    }

    /** Solves [matrix]·x = [rhs] by Gaussian elimination with partial pivoting, in place. */
    private fun gauss(matrix: Array<DoubleArray>, rhs: DoubleArray): DoubleArray {
        val size = rhs.size
        for (col in 0 until size) {
            var pivot = col
            for (row in col + 1 until size) if (abs(matrix[row][col]) > abs(matrix[pivot][col]))
                pivot = row
            if (pivot != col) {
                val swapRow = matrix[pivot]
                matrix[pivot] = matrix[col]
                matrix[col] = swapRow
                val swapValue = rhs[pivot]
                rhs[pivot] = rhs[col]
                rhs[col] = swapValue
            }
            val diagonal = matrix[col][col]
            if (abs(diagonal) < 1e-300) continue
            for (row in col + 1 until size) {
                val factor = matrix[row][col] / diagonal
                if (factor == 0.0) continue
                for (c in col until size) matrix[row][c] -= factor * matrix[col][c]
                rhs[row] -= factor * rhs[col]
            }
        }
        val solution = DoubleArray(size)
        for (row in size - 1 downTo 0) {
            var sum = rhs[row]
            for (c in row + 1 until size) sum -= matrix[row][c] * solution[c]
            solution[row] = if (abs(matrix[row][row]) < 1e-300) 0.0 else sum / matrix[row][row]
        }
        return solution
    }

    companion object {
        const val BATTERY_V = 9.0
        /** LED currents: rated, the most it survives, fully bright, dim, and barely glowing. */
        const val RATED_MA = 20.0
        const val MAX_MA = 30.0
        private const val GOOD_MA = 10.0
        private const val DIM_MA = 2.0
        private const val TRACE_MA = 0.05
        const val RESISTOR_RATING_W = 0.25
        /** 0.01 ohm in series with every source. A numerical guard, not a teaching value. */
        const val SOURCE_G = 100.0
        const val LEAK = 1.0e-12
        const val CONTINUITY_OHMS = 100.0
        /** The meter's input resistance on volts, and its current shunt on mA. */
        private const val METER_VOLTS_OHMS = 1.0e7
        private const val METER_SHUNT_OHMS = 0.1
        /** LED on/off guesses settle in a few rounds; this caps a circuit that never settles. */
        private const val MAX_DIODE_ROUNDS = 20
        /** Forward voltage by LED colour. */
        val FORWARD_VOLTS =
            mapOf("red" to 2.0, "yellow" to 2.1, "green" to 2.1, "blue" to 3.0, "white" to 3.0)
        val RGB_FORWARD_VOLTS = mapOf(Pin.RED to 2.0, Pin.GREEN to 3.0, Pin.BLUE to 3.0)
    }
}
