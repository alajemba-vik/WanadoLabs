package com.wanadolabs

import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.render.ElectronicsRenderer
import kotlin.test.Test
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
}
