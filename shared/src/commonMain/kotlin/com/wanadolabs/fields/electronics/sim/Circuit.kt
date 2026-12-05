package com.wanadolabs.fields.electronics.sim

import com.wanadolabs.core.scene.Part
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.fields.electronics.sim.CircuitSolver.Companion.BATTERY_V
import com.wanadolabs.fields.electronics.sim.CircuitSolver.Companion.LEAK
import com.wanadolabs.fields.electronics.sim.CircuitSolver.Companion.SOURCE_G

/*
 * The circuit as the solver sees it: resistances and diodes between nets, and the nodal equations
 * that give each net its voltage.
 */

/** A resistance between two nets. [part] is set for a real resistor, whose heat is reported. */
internal class Resistance(val from: String, val to: String, val ohms: Double, val part: Part?)

/** An LED (or one RGB channel): a fixed forward drop that only conducts anode to cathode. */
internal class Diode(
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
internal class Circuit(val nets: UnionFind) {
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

/** Gives every net a matrix row, in a fixed order so results are repeatable. */
internal fun numberNodes(circuit: Circuit) {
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
internal fun settleDiodes(circuit: Circuit) {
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
 * The nodal equations G·v = i: every resistance's conductance, the battery and each conducting LED
 * as a voltage source behind [SOURCE_G], and a tiny leak to ground so no node floats.
 */
internal fun nodalSystem(circuit: Circuit): Pair<Array<DoubleArray>, DoubleArray> {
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

/**
 * Injects a unit test current through the unpowered resistive network and reads the equivalent
 * resistance, or null if nothing joins [from] to [to].
 */
internal fun resistanceBetween(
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

/** LED on/off guesses settle in a few rounds; this caps a circuit that never settles. */
private const val MAX_DIODE_ROUNDS = 20
