package com.wanadolabs

import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.hardware.HardwareField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

/**
 * Parts that only work in the right order or the right place, and hints that skip what is built.
 */
class LabOrderTest {
    private fun pc(): LabRunner {
        val lab =
            parseLab(
                """
            {"id":"hardware/p1/03","field":"hardware","project":"p1","order":3,"title":"T",
             "workspace":{"type":"pc-case"},
             "preplaced":[{"id":"cpu","type":"cpu","at":"CPU"}],
             "tray":[{"id":"paste","type":"paste"},{"id":"cooler","type":"cooler"}],
             "steps":[{"id":"paste","kind":"do","say":"Paste.",
                       "doneWhen":{"fact":"paste.status","is":"GOOD"}}],
             "goal":{"label":"Cooled"},"solution":[]}
            """
            )
        return LabRunner(lab, HardwareField).also { it.start() }
    }

    @Test
    fun pasteOnAFittedCoolerNeverReachesTheCpu() {
        val run = pc()
        assertTrue(run.place("cooler", "COOLER"))
        assertEquals("BARE", run.facts["cooler.status"])
        assertTrue(run.place("paste", "PASTE"))
        assertEquals("ON_COOLER", run.facts["paste.status"])
        assertEquals(0, run.stepIndex)
        assertTrue(run.toTray("cooler"))
        run.tick(16.milliseconds)
        assertEquals(true, run.scene.part("paste")?.inTray, "the paste came off with the cooler")
        assertTrue(run.place("paste", "PASTE"))
        assertTrue(run.place("cooler", "COOLER"))
        assertEquals("GOOD", run.facts["cooler.status"])
        assertTrue(run.completed)
    }

    @Test
    fun aJumperAcrossAResistorBypassesIt() {
        val lab =
            parseLab(
                """
            {"id":"electronics/p1/06","field":"electronics","project":"p1","order":6,"title":"T",
             "workspace":{"type":"breadboard-half"},
             "preplaced":[{"id":"r1","type":"resistor","ohms":470,"at":"D:7"}],
             "tray":[{"id":"j1","type":"jumper","color":"white"}],
             "steps":[],"goal":{"label":"G"},
             "hints":["Power.","Bridge.","Last."],
             "hintsDone":[{"placed":"r1"},null,null],
             "solution":[]}
            """
            )
        val run = LabRunner(lab, ElectronicsField).also { it.start() }
        assertEquals("IN_CIRCUIT", run.facts["r1.status"])
        assertTrue(run.setPin("j1", "a", "C:7"))
        assertTrue(run.setPin("j1", "b", "C:12"))
        assertEquals("BYPASSED", run.facts["r1.status"])
        assertEquals(
            "Bridge.",
            (run.takeHint() as? com.wanadolabs.core.lab.CoachMessage.Text)?.text,
        )
        assertEquals(2, run.hintsUsedForCurrentStep())
        assertTrue(run.hasAnotherHint())
    }
}
