package com.wanadolabs

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.PowerCommand
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.num
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.render.ElectronicsRenderer
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.fields.hardware.PcFacts
import com.wanadolabs.fields.hardware.PcStatus
import com.wanadolabs.ui.screens.lab.endTurn
import com.wanadolabs.ui.screens.lab.turning
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

/** Lab runs that went wrong in testing, replayed through the session the lab screen uses. */
class LabFlowTest {
    private fun reactions(field: String): Map<String, String> =
        parseJson(TestPacks.current("core", "fields/$field/reactions.json")).members.mapValues {
            it.value.str()
        }

    /**
     * T037: "Mystery fault" (return one hole off). The learner fixes the circuit and clips the
     * battery on before pressing the intro's Continue; Continue must then finish the lab.
     */
    @Test
    fun aMysteryFixedBeforeContinuingFinishesOnContinue() {
        val lab = parseLab(TestPacks.current("electronics-p3", "labs/16.json"))
        val version = lab.versions.first { it.name == "Return one hole off" }
        val session =
            BenchHand(lab, ElectronicsField, ElectronicsRenderer, reactions("electronics"), version)
                .session
        // Clipped on with the fault in place: the LED stays dark.
        assertTrue(session.setPin("conn", "cap", "BAT"))
        session.tick(500.milliseconds)
        // Unclipped, fixed, clipped on again: the LED lights.
        assertTrue(session.setPin("conn", "cap", null))
        assertTrue(session.setPin("ret", "a", "D:13"))
        assertTrue(session.setPin("ret", "a", "B:13"))
        assertTrue(session.setPin("conn", "cap", "BAT"))
        session.toggleHint()
        repeat(30) { session.tick(16.milliseconds) }
        session.continueStep(session.ui.step)
        repeat(30) { session.tick(16.milliseconds) }
        assertTrue(
            session.runner.completed,
            "step ${session.runner.stepIndex}, ${session.ui.facts}",
        )
    }

    /**
     * Fix 13: Lab 9 completed mid-drag on a reading the dial only passed through. While the dial is
     * held no step finishes; letting go where the reading is right does.
     */
    @Test
    fun aDialPassingThroughTheTargetFinishesNothingUntilLetGo() {
        val lab = parseLab(TestPacks.current("electronics-p2", "labs/09.json"))
        val version = lab.versions.first()
        val hand =
            BenchHand(lab, ElectronicsField, ElectronicsRenderer, reactions("electronics"), version)
        val session = hand.session
        val turn = version.solution.indexOfFirst { it["turn"] != null }
        val target = version.solution[turn]["to"].num()
        assertNull(hand.play(version.solution, turn))
        session.turning("pot", target)
        repeat(150) { session.tick(16.milliseconds) }
        assertFalse(session.runner.completed, "a held dial finishes nothing")
        session.endTurn()
        repeat(150) { session.tick(16.milliseconds) }
        assertTrue(session.runner.completed, "step ${session.runner.stepIndex}")
    }

    /**
     * Fix 40: with the 450 W supply under a 495 W build, the PC boots and then its overload
     * protection trips, instead of the power button doing nothing.
     */
    @Test
    fun anUndersizedPowerSupplyBootsThenTrips() {
        val lab = parseLab(TestPacks.current("hardware-p3", "labs/12.json"))
        val run = LabRunner(lab, HardwareField).also { it.start() }
        assertTrue(run.place("psu450", "PSU_BAY"))
        assertTrue(run.power(PowerCommand.CONNECT))
        assertTrue(run.act("pwr", ActionKind.PRESS))
        run.tick(100.milliseconds)
        assertEquals(PcStatus.BOOTS.name, run.facts[PcFacts.STATUS])
        val seen = HashSet<Any?>()
        repeat(40) {
            run.tick(100.milliseconds)
            seen.add(run.facts[PcFacts.STATUS])
        }
        assertTrue(PcStatus.SHUTDOWN.name in seen, "statuses: $seen")
        assertEquals(false, run.facts[PcFacts.RUNNING])
    }
}
