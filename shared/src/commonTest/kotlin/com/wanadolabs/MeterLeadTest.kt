package com.wanadolabs

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.BenchChange
import com.wanadolabs.core.field.SafetyProblem
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.string
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.MeterJack
import com.wanadolabs.fields.electronics.MeterMode
import com.wanadolabs.fields.electronics.PartKey
import com.wanadolabs.fields.electronics.sim.Breadboard
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration

/**
 * The multimeter's red lead stays in its socket until the learner moves it, and the socket, not the
 * dial, decides what joins the probes, as on a real meter. Also the 2 V range.
 */
class MeterLeadTest {
    private val field = ElectronicsField

    private fun scene(vararg parts: String): Scene {
        val circuit = Scene(Breadboard.TYPE)
        for (json in parts) {
            val spec = parseJson(json)
            val part = field.newPart(spec["id"]!!.string!!, spec["type"]!!.string!!, spec)
            part.inTray = false
            circuit.parts.add(part)
        }
        return circuit
    }

    private val power = """{"id":"conn","type":"connector","on":true,"red":"T+:2","black":"B-:2"}"""
    private val unclipped = """{"id":"conn","type":"connector","red":"T+:2","black":"B-:2"}"""
    private val feed = """{"id":"feed","type":"jumper","a":"T+:8","b":"A:7"}"""
    private val resistor = """{"id":"r1","type":"resistor","ohms":470,"at":"D:7"}"""
    private val led = """{"id":"led1","type":"led","at":"C:12"}"""
    private val returnWire = """{"id":"ret","type":"jumper","a":"B:13","b":"B-:14"}"""

    private fun meter(mode: String, red: String, black: String, jack: String? = null) =
        """{"id":"meter","type":"meter","mode":"$mode",""" +
            (jack?.let { """"jack":"$it",""" } ?: "") +
            """"red":"$red","black":"$black"}"""

    /** The LED loop with the meter in place of the feed jumper, as Lab 13 builds it. */
    private fun inSeries(jack: String? = null, battery: String = power) =
        scene(battery, resistor, led, returnWire, meter("mA", "T+:3", "A:7", jack))

    private fun facts(scene: Scene) = field.simulator.solve(scene).facts

    private fun near(expected: Double, actual: Any?, tolerance: Double = 0.01) {
        val value = actual as Double
        assertTrue(abs(value - expected) <= abs(expected) * tolerance + 1e-9, "was $value")
    }

    @Test
    fun turningTheDialToMilliampsLeavesTheRedLeadInVoltsOhms() {
        val circuit = scene(meter("V", "T+:3", "A:7"))
        val part = circuit.part("meter")!!
        field.act(part, ActionKind.TURN, MeterMode.MILLIAMPS.ordinal.toDouble())
        assertEquals(MeterJack.VOLTS_OHMS, MeterJack.of(part.texts[PartKey.JACK]))
        assertEquals("VΩ", facts(circuit)["meter.jack"])
    }

    @Test
    fun milliampsWithTheRedLeadInVoltsOhmsReadsZero() {
        val solved = facts(inSeries())
        assertEquals("0.0", solved["meter.text"])
        assertEquals(0.0, solved["meter.value"])
        assertEquals("LEAD", solved["meter.status"])
        // Nothing joins the probes through VΩ on mA, so the loop is open and the LED dark.
        assertEquals("OFF", solved["led1.status"])
    }

    @Test
    fun movingTheRedLeadToMilliampsReadsTheCurrent() {
        val circuit = inSeries()
        assertTrue(field.act(circuit.part("meter")!!, ActionKind.CONNECT, 1.0))
        val solved = facts(circuit)
        assertEquals("mA", solved["meter.jack"])
        near(14.89, solved["meter.value"])
        assertEquals("OK", solved["meter.status"])
        assertEquals("GOOD", solved["led1.status"])
    }

    @Test
    fun theTenAmpSocketDoesNotReadOnTheMilliampRange() {
        val solved = facts(inSeries(jack = "10A"))
        assertEquals(0.0, solved["meter.value"])
        assertEquals("LEAD", solved["meter.status"])
        // The 10A shunt still carries the loop's current.
        assertEquals("GOOD", solved["led1.status"])
    }

    @Test
    fun voltsWithTheRedLeadInMilliampsShortsTheBatteryThroughTheMeter() {
        val circuit = scene(power, meter("V", "T+:3", "B-:3", jack = "mA"))
        val result = field.simulator.solve(circuit)
        assertEquals("0.00", result.facts["meter.text"])
        assertEquals(listOf("fuse.blown"), field.tick(circuit, result, Duration.ZERO))
        // Back in VΩ the dial's volts read again; the blown mA fuse doesn't matter there.
        field.act(circuit.part("meter")!!, ActionKind.CONNECT, 0.0)
        near(9.0, facts(circuit)["meter.value"])
    }

    @Test
    fun voltsInVoltsOhmsNeverBlowTheFuse() {
        val circuit = scene(power, meter("V", "T+:3", "B-:3"))
        assertEquals(
            emptyList(),
            field.tick(circuit, field.simulator.solve(circuit), Duration.ZERO),
        )
    }

    @Test
    fun continuityFromACurrentSocketFindsNothing() {
        val circuit = scene(unclipped, feed, meter("CONT", "T+:3", "A:7", jack = "mA"))
        assertEquals(false, facts(circuit)["meter.beep"])
        assertEquals("OL", facts(circuit)["meter.text"])
    }

    @Test
    fun theRedLeadMovesOnALiveCircuitOnlyWithItsProbesOff() {
        val live = inSeries()
        val part = live.part("meter")!!
        val toMilliamps = BenchChange.Control(ActionKind.CONNECT, 1.0)
        assertEquals(SafetyProblem.METER_POWER_OFF, field.safety.check(live, part, toMilliamps))
        // Battery unclipped: free to move.
        val off = inSeries(battery = unclipped)
        assertNull(field.safety.check(off, off.part("meter")!!, toMilliamps))
        // Probes off the circuit: free to move.
        val lifted = scene(power, """{"id":"meter","type":"meter","mode":"mA"}""")
        assertNull(field.safety.check(lifted, lifted.part("meter")!!, toMilliamps))
    }

    @Test
    fun theTwoVoltRangeReadsFinelyAndOverflowsAboveTwoVolts() {
        fun read(red: String, black: String) =
            facts(scene(power, feed, resistor, led, returnWire, meter("2V", red, black)))
        // Both ends of the feed jumper: nothing across them, read to the millivolt.
        assertEquals("0.000", read("T+:3", "A:7")["meter.text"])
        val acrossBattery = read("T+:3", "B-:3")
        assertEquals("OVER", acrossBattery["meter.text"])
        assertEquals(0.0, acrossBattery["meter.value"])
    }

    @Test
    fun theTwoVoltRangeIsTheLastDialPositionSoLabIndicesKeep() {
        assertEquals(MeterMode.VOLTS_2, MeterMode.at(4.0))
        assertEquals(MeterMode.VOLTS, MeterMode.after(MeterMode.OFF.label))
        assertEquals(MeterMode.OFF, MeterMode.after(MeterMode.VOLTS_2.label))
    }
}
