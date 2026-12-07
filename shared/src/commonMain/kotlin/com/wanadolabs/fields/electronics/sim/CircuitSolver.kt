package com.wanadolabs.fields.electronics.sim

import com.wanadolabs.core.scene.Part
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.core.sim.SimResult
import com.wanadolabs.core.sim.Simulator
import com.wanadolabs.fields.electronics.CircuitStatus
import com.wanadolabs.fields.electronics.DEFAULT_OHMS
import com.wanadolabs.fields.electronics.DEFAULT_POT_OHMS
import com.wanadolabs.fields.electronics.DEFAULT_POT_POSITION
import com.wanadolabs.fields.electronics.ElectronicsFacts as Facts
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.ElectronicsPart as Type
import com.wanadolabs.fields.electronics.LedColor
import com.wanadolabs.fields.electronics.LedStatus
import com.wanadolabs.fields.electronics.MeterJack
import com.wanadolabs.fields.electronics.MeterMode
import com.wanadolabs.fields.electronics.MeterStatus
import com.wanadolabs.fields.electronics.MeterText
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.fields.electronics.ResistorStatus
import com.wanadolabs.utils.fixed
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow

/**
 * A DC nodal solver for breadboard circuits: resistors, a battery, LEDs (as a forward drop that
 * conducts one way), and a multimeter.
 */
object CircuitSolver : Simulator {
    const val BATTERY_V = 9.0
    /** LED currents: rated, the most it survives, fully bright, dim, and barely glowing. */
    const val RATED_MA = 20.0
    const val MAX_MA = 30.0
    private const val GOOD_MA = 10.0
    private const val DIM_MA = 2.0
    /** Below this a current is noise: an LED stays dark and the battery reads an open circuit. */
    const val TRACE_MA = 0.05
    const val RESISTOR_RATING_W = 0.25
    /** 0.01 ohm in series with every source. A numerical guard, not a teaching value. */
    const val SOURCE_G = 100.0
    /** A tiny conductance from every node to ground, so no node floats. */
    const val LEAK = 1.0e-12
    /** The most resistance the meter's continuity mode still beeps at. */
    const val CONTINUITY_OHMS = 100.0
    /** The meter's input resistance on volts, and its current shunt on mA. */
    private const val METER_VOLTS_OHMS = 1.0e7
    private const val METER_SHUNT_OHMS = 0.1
    /** The 2 V range shows OVER from here up (a real one shows 1.999 at most). */
    private const val VOLTS_2_TOP = 2.0
    /** An RGB LED's channels differ from single LEDs of the same colour. */
    val RGB_FORWARD_VOLTS = mapOf(Pin.RED to 2.0, Pin.GREEN to 3.0, Pin.BLUE to 3.0)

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
    private fun collect(
        scene: Scene,
        circuit: Circuit,
        facts: MutableMap<String, Any>,
    ) {
        for (part in scene.parts) {
            if (!part.placed()) {
                reportUnplaced(part, circuit, facts)
                continue
            }
            when (part.type) {
                Type.RESISTOR ->
                    circuit.resistances.add(
                        Resistance(
                            circuit.net(part, Pin.A),
                            circuit.net(part, Pin.B),
                            part.numbers[PartKey.OHMS] ?: DEFAULT_OHMS,
                            part,
                        )
                    )
                Type.POT -> {
                    val (p1, p2, p3) = Pin.THREE_LEGS.map { circuit.net(part, it) }
                    val (toWiper, fromWiper) = potHalves(part)
                    circuit.resistances.add(Resistance(p1, p2, toWiper, null))
                    circuit.resistances.add(Resistance(p2, p3, fromWiper, null))
                    facts[Facts.ohms(part.id)] = toWiper
                }
                Type.LED ->
                    circuit.diodes.add(
                        Diode(
                            part.id,
                            circuit.net(part, Pin.ANODE),
                            circuit.net(part, Pin.CATHODE),
                            LedColor.of(part.texts[PartKey.COLOR]).forwardVolts,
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
                    // The red lead's socket decides what joins the probes: a current socket's shunt
                    // (until its fuse blows) whatever the dial says, or VΩ's input on volts.
                    when {
                        MeterJack.of(part).current ->
                            if (!part.flag(PartKey.deadFuse(MeterJack.of(part))))
                                circuit.resistances.add(probes(METER_SHUNT_OHMS))
                        MeterMode.of(part.texts[PartKey.MODE]).volts ->
                            circuit.resistances.add(probes(METER_VOLTS_OHMS))
                    }
                }
            }
        }
    }

    /** Parts not fully placed still report, so labs can refer to them from the start. */
    private fun reportUnplaced(
        part: Part,
        circuit: Circuit,
        facts: MutableMap<String, Any>,
    ) {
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
            Type.POT -> facts[Facts.ohms(part.id)] = potHalves(part).first
        }
    }

    /**
     * A potentiometer's resistance from p1 to the wiper and from the wiper to p3. Neither is ever
     * quite 0, so the wiper at an end does not short the equations.
     */
    private fun potHalves(part: Part): Pair<Double, Double> {
        val total = part.numbers[PartKey.OHMS] ?: DEFAULT_POT_OHMS
        val wiper = (part.numbers[PartKey.POSITION] ?: DEFAULT_POT_POSITION).coerceIn(0.0, 1.0)
        return maxOf(1.0, wiper * total) to maxOf(1.0, (1 - wiper) * total)
    }

    private fun reportDiodes(circuit: Circuit, facts: MutableMap<String, Any>) {
        for (diode in circuit.diodes) {
            val milliamps = if (circuit.shorted) 0.0 else clean(diode.amps * 1000)
            val status =
                when {
                    diode.dead -> LedStatus.BURNED
                    diode.bridged -> LedStatus.BRIDGED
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
            facts[Facts.status(part.id)] =
                (if (resistance.from == resistance.to) ResistorStatus.BYPASSED
                    else ResistorStatus.IN_CIRCUIT)
                    .name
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
        val mode = MeterMode.of(meter.texts[PartKey.MODE])
        val jack = MeterJack.of(meter)
        val reading = read(scene, circuit, meter, mode)
        val status =
            when {
                mode == MeterMode.OFF -> MeterStatus.OFF
                reading.text == MeterText.FUSE -> MeterStatus.FUSE
                reading.text == MeterText.POWERED -> MeterStatus.PWR
                mode.volts && reading.value < -0.05 -> MeterStatus.NEG
                reading.beep -> MeterStatus.BEEP
                mode == MeterMode.MILLIAMPS && jack != MeterJack.MILLIAMPS && meter.placed() ->
                    MeterStatus.LEAD
                else -> MeterStatus.OK
            }
        facts[Facts.status(meter.id)] = status.name
        facts[Facts.meterMode(meter.id)] = mode.label
        facts[Facts.meterJack(meter.id)] = jack.label
        facts[Facts.meterValue(meter.id)] = reading.value
        facts[Facts.meterRawMilliamps(meter.id)] = reading.rawMilliamps
        facts[Facts.meterText(meter.id)] = reading.text
        facts[Facts.meterBeep(meter.id)] = reading.beep
    }

    private fun read(
        scene: Scene,
        circuit: Circuit,
        meter: Part,
        mode: MeterMode,
    ): Reading {
        val ready = meter.placed()
        val jack = MeterJack.of(meter)
        fun across() =
            circuit.voltage(circuit.net(meter, Pin.RED)) -
                circuit.voltage(circuit.net(meter, Pin.BLACK))
        // The current through a current socket's shunt flows (and can blow its fuse) whatever the
        // dial says, even with the meter off.
        val raw =
            if (!ready || !jack.current || meter.flag(PartKey.deadFuse(jack)) || circuit.shorted)
                0.0
            else across() / METER_SHUNT_OHMS * 1000
        return when {
            mode == MeterMode.OFF -> Reading("", rawMilliamps = raw)
            // A blown fuse in the socket the red lead is in leaves the reading range nothing to
            // read: the display says so rather than a plausible 0.
            meter.flag(PartKey.deadFuse(jack)) &&
                jack.current &&
                (mode.volts || (mode == MeterMode.MILLIAMPS && jack == MeterJack.MILLIAMPS)) ->
                Reading(MeterText.FUSE)
            !ready -> Reading(if (mode == MeterMode.CONTINUITY) MeterText.OPEN else MeterText.IDLE)
            // The mA range reads only the mA socket: with the red lead anywhere else it shows 0.
            mode == MeterMode.MILLIAMPS && jack != MeterJack.MILLIAMPS ->
                Reading(fixed(0.0, 1), rawMilliamps = raw)
            // Volts read through VΩ; with the red lead in a current socket the shunt joins the
            // probes, so there is nothing across them to read.
            mode.volts && jack.current -> Reading(volts(mode, 0.0), rawMilliamps = raw)
            mode == MeterMode.VOLTS_2 -> {
                val volts = if (circuit.shorted) 0.0 else clean(across())
                if (abs(volts) >= VOLTS_2_TOP) Reading(MeterText.OVER)
                else Reading(volts(mode, volts), value = volts)
            }
            mode == MeterMode.VOLTS -> {
                val volts = if (circuit.shorted) 0.0 else clean(across())
                Reading(volts(mode, volts), value = volts)
            }
            mode == MeterMode.MILLIAMPS -> {
                val milliamps = clean(raw)
                val text =
                    if (abs(milliamps) > ElectronicsField.FUSE_MA) MeterText.OVER
                    else fixed(milliamps, 1)
                Reading(text, value = milliamps, rawMilliamps = raw)
            }
            // Continuity: a real meter refuses to measure resistance in a powered circuit.
            Nets.connectorOn(scene) -> Reading(MeterText.POWERED)
            // Continuity reads through VΩ: from a current socket it finds nothing.
            jack.current -> Reading(MeterText.OPEN)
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

    private fun idle(
        facts: MutableMap<String, Any>,
        key: String,
        dead: Boolean,
    ) {
        facts[Facts.milliamps(key)] = 0.0
        facts[Facts.status(key)] = (if (dead) LedStatus.BURNED else LedStatus.OFF).name
        facts[Facts.brightness(key)] = 0.0
    }

    /** [volts] as the display shows it: to the millivolt on the 2 V range, else to 10 mV. */
    private fun volts(mode: MeterMode, volts: Double): String =
        fixed(volts, if (mode == MeterMode.VOLTS_2) 3 else 2)

    /** Rounds numerical noise to zero, so an open circuit reads exactly 0. */
    private fun clean(x: Double): Double = if (abs(x) < 1e-6) 0.0 else x
}
