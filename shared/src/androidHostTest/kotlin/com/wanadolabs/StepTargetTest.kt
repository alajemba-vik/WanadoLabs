package com.wanadolabs

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.core.lab.targetsOf
import com.wanadolabs.fields.electronics.ElectronicsField
import kotlin.test.Test
import kotlin.test.assertEquals

/** Every place a step still needs a probe glows at once, and each goes out as a probe lands. */
class StepTargetTest {
    @Test
    fun bothProbeTargetsGlowUntilEachProbeLands() {
        val lab = parseLab(TestPacks.current("electronics-p3", "labs/12.json"))
        val run = LabRunner(lab, ElectronicsField).also { it.start() }
        run.act("meter", ActionKind.TURN, 1.0)
        val step = checkNotNull(run.currentStep)
        val targets = { ElectronicsField.targetsOf(step, run.scene) }
        assertEquals(listOf("T+:3", "B-:3"), targets())
        run.setPin("meter", "red", "T+:3")
        assertEquals(listOf("B-:3"), targets())
    }

    @Test
    fun aGuessLightsBothPlacesItAsksAbout() {
        val lab = parseLab(TestPacks.current("electronics-p3", "labs/14.json"))
        val guess = lab.steps.first { it.id == "g1" }
        val run = LabRunner(lab, ElectronicsField).also { it.start() }
        assertEquals(listOf("T+:2", "A:7"), ElectronicsField.targetsOf(guess, run.scene))
    }
}
