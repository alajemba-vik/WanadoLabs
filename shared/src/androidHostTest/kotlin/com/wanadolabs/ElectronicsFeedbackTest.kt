package com.wanadolabs

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.LoopGap
import com.wanadolabs.core.json.items
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.Pin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/** What Puff-Puff says about moves the circuit itself has no news for, on the real labs. */
class ElectronicsFeedbackTest {
    private val reactions: Map<String, String> =
        parseJson(TestPacks.current("core", "fields/electronics/reactions.json"))
            .members
            .mapValues {
                it.value.str()
            }

    /** Lab 15's faulty bench, with only its introduction, to test feedback at the goal. */
    private fun findTheFault(): LabRunner {
        val source = parseJson(TestPacks.current("electronics-p3", "labs/15.json")).members
        val steps = source["steps"].items
        val lab = parseLab(JsonObject(source + ("steps" to JsonArray(steps.take(1)))).toString())
        return LabRunner(lab, ElectronicsField, reactions).also { it.start() }
    }

    private fun LabRunner.unclip() = assertTrue(setPin("conn", Pin.CAP, null))

    private fun LabRunner.clip() = assertTrue(setPin("conn", Pin.CAP, "BAT"))

    /**
     * T036: a change that leaves the fault says, once the battery is back on, where the loop is
     * still open, at no cost.
     */
    @Test
    fun aMoveThatLeavesTheLoopOpenSaysWhere() {
        val run = findTheFault()
        assertTrue(run.next())
        run.unclip()
        assertTrue(run.setPin("ret", Pin.A, "B:15"))
        run.clip()
        assertEquals(CoachMessage.LoopOpen("LED", null), run.coachMessage)
        assertEquals(0, run.mistakes)
        run.unclip()
        assertTrue(run.setPin("ret", Pin.A, "B:13"))
        run.clip()
        assertTrue(run.completed)
        assertEquals(0, run.mistakes)
    }

    /**
     * With the return fixed but the feed wire out, the gap is between the + rail and the resistor.
     */
    @Test
    fun theGapIsNamedFromBothSides() {
        val run = findTheFault()
        assertTrue(run.next())
        run.unclip()
        assertTrue(run.setPin("ret", Pin.A, "B:13"))
        assertTrue(run.toTray("feed"))
        run.clip()
        assertEquals(CoachMessage.LoopOpen(null, "470 Ω resistor"), run.coachMessage)
        assertEquals(LoopGap(null, "470 Ω resistor"), ElectronicsField.openLoop(run.scene))
    }

    /** T135: a wire with both ends in one strip joins nothing; it is said once, as one mistake. */
    @Test
    fun aWireWithBothEndsInOneStripIsPointedOutOnce() {
        val run = findTheFault()
        assertTrue(run.next())
        run.unclip()
        // Both ends in the bottom − rail.
        assertTrue(run.setPin("ret", Pin.A, "B-:20"))
        assertEquals(CoachMessage.ConnectsNothing, run.coachMessage)
        assertEquals(1, run.mistakes)
        // Still in one strip: not said again, and no further cost.
        val said = run.messageSeq
        assertTrue(run.setPin("ret", Pin.A, "B-:21"))
        assertEquals(said, run.messageSeq)
        assertEquals(1, run.mistakes)
    }

    /** Both ends in one five-hole column count the same as both in a rail. */
    @Test
    fun aWireWithinOneColumnJoinsNothing() {
        val run = findTheFault()
        assertTrue(run.next())
        run.unclip()
        assertTrue(run.setPin("ret", Pin.B, "A:14"))
        assertEquals(CoachMessage.ConnectsNothing, run.coachMessage)
    }

    /** T132: an LED on the bench turns round where it sits, swapping its legs. */
    @Test
    fun anLedOnTheBenchTurnsRound() {
        val run = findTheFault()
        val led = checkNotNull(run.scene.part("led1"))
        val anode = led.pins[Pin.ANODE]
        val cathode = led.pins[Pin.CATHODE]
        assertTrue(run.next())
        // The battery is clipped on, so the safety gate refuses until it is unclipped.
        assertFalse(run.act("led1", ActionKind.FLIP))
        assertTrue(run.setPin("conn", Pin.CAP, null))
        assertTrue(run.act("led1", ActionKind.FLIP))
        assertEquals(cathode, led.pins[Pin.ANODE])
        assertEquals(anode, led.pins[Pin.CATHODE])
    }
}
