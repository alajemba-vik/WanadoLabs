package com.wanadolabs

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.string
import com.wanadolabs.core.scene.Scene
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.sim.Breadboard
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

class CircuitSolverTest {
    private val field = ElectronicsField
    private var nextId = 0

    private fun scene(vararg parts: String): Scene {
        val circuit = Scene(Breadboard.TYPE)
        for (json in parts) {
            val spec = parseJson(json)
            val part =
                field.newPart(spec["id"]?.string ?: "p${nextId++}", spec["type"]!!.string!!, spec)
            part.inTray = false
            circuit.parts.add(part)
        }
        return circuit
    }

    private val power = """{"id":"conn","type":"connector","on":true,"red":"T+:2","black":"B-:2"}"""
    private val feed = """{"id":"feed","type":"jumper","a":"T+:8","b":"A:7"}"""
    private val led = """{"id":"led1","type":"led","at":"C:12"}"""
    private val ret = """{"id":"ret","type":"jumper","a":"B:13","b":"B-:14"}"""

    private fun res(ohms: Int, at: String = "D:7", id: String = "r1") =
        """{"id":"$id","type":"resistor","ohms":$ohms,"at":"$at"}"""

    private fun facts(scene: Scene) = field.simulator.solve(scene).facts

    private fun near(expected: Double, actual: Any?, tol: Double = 0.005) {
        val value = actual as Double
        assertTrue(
            abs(value - expected) <= abs(expected) * tol + 1e-9,
            "expected $expected but was $value",
        )
    }

    @Test
    fun burnsWith100Ohms() {
        val x = facts(scene(power, feed, res(100), led, ret))
        near(70.0, x["led1.mA"])
        assertEquals("BURNING", x["led1.status"])
        near(0.49, x["r1.watts"])
        assertEquals(true, x["r1.overheating"])
    }

    @Test
    fun goodWith470Ohms() {
        val x = facts(scene(power, feed, res(470), led, ret))
        near(14.89, x["led1.mA"])
        assertEquals("GOOD", x["led1.status"])
        assertEquals("OK", x["circuit.status"])
    }

    @Test
    fun dimAndFaint() {
        val dim = facts(scene(power, feed, res(2200), led, ret))
        near(3.18, dim["led1.mA"])
        assertEquals("DIM", dim["led1.status"])
        val faint = facts(scene(power, feed, res(10000), led, ret))
        near(0.70, faint["led1.mA"])
        assertEquals("FAINT", faint["led1.status"])
    }

    @Test
    fun reversedLedIsDark() {
        val x =
            facts(
                scene(
                    power,
                    feed,
                    res(470),
                    """{"id":"led1","type":"led","at":"C:12","flip":true}""",
                    ret,
                )
            )
        assertEquals(0.0, x["led1.mA"])
        assertEquals("REVERSED", x["led1.status"])
        assertEquals("OPEN", x["circuit.status"])
    }

    @Test
    fun flipActionSwapsLegs() {
        val circuit = scene(power, feed, res(470), led, ret)
        field.act(circuit.part("led1")!!, ActionKind.FLIP, 1.0)
        assertEquals("REVERSED", facts(circuit)["led1.status"])
        field.act(circuit.part("led1")!!, ActionKind.FLIP, 1.0)
        assertEquals("GOOD", facts(circuit)["led1.status"])
    }

    @Test
    fun switchOpensAndCloses() {
        val circuit =
            scene(
                power,
                """{"id":"feed","type":"jumper","a":"T+:6","b":"A:6"}""",
                """{"id":"sw","type":"switch","at":"C:5"}""",
                res(470),
                led,
                ret,
            )
        assertEquals("OPEN", facts(circuit)["circuit.status"])
        field.act(circuit.part("sw")!!, ActionKind.TOGGLE, 1.0)
        assertEquals("GOOD", facts(circuit)["led1.status"])
    }

    @Test
    fun twoLedsInSeries() {
        val x =
            facts(
                scene(
                    power,
                    feed,
                    res(470),
                    led,
                    """{"id":"led2","type":"led","at":"C:13"}""",
                    """{"id":"ret","type":"jumper","a":"B:14","b":"B-:14"}""",
                )
            )
        near(10.64, x["led1.mA"])
        near(10.64, x["led2.mA"])
        assertEquals("GOOD", x["led2.status"])
    }

    @Test
    fun twoLedsInParallelWithOwnResistors() {
        val x =
            facts(
                scene(
                    power,
                    feed,
                    res(470),
                    led,
                    ret,
                    """{"type":"jumper","a":"E:7","b":"F:7"}""",
                    res(470, "H:7", "r2"),
                    """{"id":"led2","type":"led","at":"G:12"}""",
                    """{"type":"jumper","a":"J:13","b":"B-:15"}""",
                )
            )
        near(14.89, x["led1.mA"])
        near(14.89, x["led2.mA"])
        near(29.79, x["battery.mA"])
    }

    @Test
    fun twoLedsSharingOneResistor() {
        val x =
            facts(
                scene(
                    power,
                    feed,
                    res(470),
                    led,
                    ret,
                    """{"id":"led2","type":"led","anode":"A:12","cathode":"A:13"}""",
                )
            )
        near(7.45, x["led1.mA"])
        near(7.45, x["led2.mA"])
        assertEquals("DIM", x["led1.status"])
        near(14.89, x["battery.mA"])
    }

    @Test
    fun potentiometerDimsAndBurns() {
        val parts =
            arrayOf(
                power,
                feed,
                """{"id":"pot","type":"pot","at":"C:7","p":0.186}""",
                """{"type":"jumper","a":"E:8","b":"E:10"}""",
                res(470, "D:10"),
                """{"id":"led1","type":"led","at":"C:15"}""",
                """{"type":"jumper","a":"B:16","b":"B-:16"}""",
            )
        near(5.0, facts(scene(*parts))["led1.mA"])
        val circuit =
            scene(
                power,
                feed,
                """{"id":"pot","type":"pot","at":"C:7","p":0}""",
                """{"type":"jumper","a":"E:8","b":"E:10"}""",
                """{"type":"jumper","a":"D:10","b":"D:15"}""",
                """{"id":"led1","type":"led","at":"C:15"}""",
                """{"type":"jumper","a":"B:16","b":"B-:16"}""",
            )
        assertEquals("BURNING", facts(circuit)["led1.status"])
    }

    @Test
    fun rgbChannels() {
        val x =
            facts(
                scene(
                    power,
                    """{"id":"rgb1","type":"rgb","at":"C:12"}""",
                    """{"type":"jumper","a":"A:13","b":"B-:14"}""",
                    """{"type":"jumper","a":"T+:5","b":"A:5"}""",
                    """{"type":"jumper","a":"T+:6","b":"A:6"}""",
                    """{"type":"jumper","a":"T+:8","b":"A:7"}""",
                    res(470, "B:7", "rr"),
                    """{"id":"rg","type":"resistor","ohms":470,"a":"D:6","b":"D:14"}""",
                    """{"id":"rb","type":"resistor","ohms":470,"a":"E:5","b":"E:15"}""",
                )
            )
        near(14.89, x["rgb1.red.mA"])
        near(12.77, x["rgb1.green.mA"])
        near(12.77, x["rgb1.blue.mA"])
    }

    @Test
    fun voltmeterReadings() {
        fun v(red: String, black: String) =
            facts(
                scene(
                    power,
                    feed,
                    res(470),
                    led,
                    ret,
                    """{"id":"meter","type":"meter","mode":"V","red":"$red","black":"$black"}""",
                )
            )["meter.value"]
        near(9.0, v("T+:3", "B-:3"))
        near(7.0, v("A:7", "A:12"))
        near(2.0, v("A:12", "A:13"))
        near(-2.0, v("A:13", "A:12"))
    }

    @Test
    fun ammeterInSeries() {
        val x =
            facts(
                scene(
                    power,
                    res(470),
                    led,
                    ret,
                    """{"id":"meter","type":"meter","mode":"mA","red":"T+:3","black":"A:7"}""",
                )
            )
        near(14.89, x["meter.value"], 0.01)
        assertEquals("GOOD", x["led1.status"])
    }

    @Test
    fun ammeterAcrossBatteryBlowsFuse() {
        val circuit =
            scene(
                power,
                """{"id":"meter","type":"meter","mode":"mA","red":"T+:3","black":"B-:3"}""",
            )
        val events = field.tick(circuit, field.simulator.solve(circuit), Duration.ZERO)
        assertEquals(listOf("fuse.blown"), events)
        assertEquals("FUSE", facts(circuit)["meter.text"])
        field.act(circuit.part("meter")!!, ActionKind.TURN, 1.0)
        assertEquals("OK", facts(circuit)["meter.status"])
        near(9.0, facts(circuit)["meter.value"])
    }

    @Test
    fun continuityNeedsPowerOff() {
        val off = """{"id":"conn","type":"connector","red":"T+:2","black":"B-:2"}"""
        fun beep(red: String, black: String) =
            facts(
                scene(
                    off,
                    feed,
                    """{"id":"meter","type":"meter","mode":"CONT","red":"$red","black":"$black"}""",
                )
            )["meter.beep"]
        assertEquals(true, beep("T+:2", "A:7"))
        assertEquals(true, beep("A:7", "E:7"))
        assertEquals(false, beep("E:7", "F:7"))
        assertEquals(
            false,
            facts(
                scene(
                    power,
                    feed,
                    """{"id":"meter","type":"meter","mode":"CONT","red":"T+:2","black":"A:7"}""",
                )
            )["meter.beep"],
        )
    }

    @Test
    fun continuityMeasuresTheResistanceOfTheWholePath() {
        val meter = """{"id":"meter","type":"meter","mode":"CONT","red":"A:7","black":"A:12"}"""
        val low = facts(scene(res(47), meter))
        assertEquals(true, low["meter.beep"])
        assertEquals("47.0", low["meter.text"])

        val high = facts(scene(res(470), meter))
        assertEquals(false, high["meter.beep"])
        assertEquals("OL", high["meter.text"])
    }

    @Test
    fun shortCircuit() {
        assertEquals(
            "SHORT",
            facts(scene(power, """{"type":"jumper","a":"T+:5","b":"B-:5"}"""))["circuit.status"],
        )
    }

    @Test
    fun bypassedResistorBurnsLed() {
        val x =
            facts(
                scene(
                    power,
                    feed,
                    """{"id":"r1","type":"resistor","ohms":470,"a":"B:7","b":"D:7"}""",
                    """{"type":"jumper","a":"E:7","b":"E:12"}""",
                    led,
                    ret,
                )
            )
        assertEquals("BURNING", x["led1.status"])
        assertEquals(0.0, x["r1.watts"])
    }

    @Test
    fun ledBurnsOutAfterDelay() {
        val circuit = scene(power, feed, res(100), led, ret)
        var events = emptyList<String>()
        repeat(12) {
            events = events + field.tick(circuit, field.simulator.solve(circuit), 50.milliseconds)
        }
        assertEquals(listOf("led1.burned"), events)
        val x = facts(circuit)
        assertEquals("BURNED", x["led1.status"])
        assertEquals("OPEN", x["circuit.status"])
        near(70.0, circuit.part("led1")!!.numbers["peakmA"])
        near(3.5, circuit.part("led1")!!.numbers["peakTimes"])
    }

    @Test
    fun pushButton() {
        val circuit =
            scene(
                power,
                """{"type":"jumper","a":"T+:5","b":"A:5"}""",
                """{"id":"btn","type":"button","at":"E:5"}""",
                res(470),
                led,
                ret,
            )
        assertEquals("OFF", facts(circuit)["led1.status"])
        field.act(circuit.part("btn")!!, ActionKind.PRESS, 1.0)
        assertEquals("GOOD", facts(circuit)["led1.status"])
        field.act(circuit.part("btn")!!, ActionKind.PRESS, 0.0)
        assertEquals("OFF", facts(circuit)["led1.status"])
    }

    @Test
    fun breadboardStrips() {
        assertEquals(Breadboard.group("A:7"), Breadboard.group("E:7"))
        assertFalse(Breadboard.group("E:7") == Breadboard.group("F:7"))
        assertFalse(Breadboard.exists("T+:7"))
        assertTrue(Breadboard.exists("T+:8"))
        assertFalse(Breadboard.exists("T+:1"))
        assertEquals(25, Breadboard.all().count { it.startsWith("T+:") })
        assertTrue(field.joined(scene(feed), "T+:20", "C:7"))
        assertFalse(field.joined(scene(feed), "T+:20", "G:7"))
    }
}
