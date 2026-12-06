package com.wanadolabs

import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.field.PowerCommand
import com.wanadolabs.core.field.SafetyProblem
import com.wanadolabs.core.field.SupplyState
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.hardware.HardwareField
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Action-level safety rules must protect the same engine used by all learning contexts. */
class BenchSafetyTest {
    @Test
    fun pcOffIsNotMainsIsolated() {
        val lab = parseLab(TestPacks.current("hardware-p0", "labs/00.json"))
        val run = LabRunner(lab, HardwareField).also { it.start() }
        assertEquals(SupplyState.RUNNING, run.benchPower?.state)
        assertFalse(run.toTray("ram2"))
        assertEquals(SafetyProblem.SHUT_DOWN_PC, run.safetyProblem)
        assertFalse(run.power(PowerCommand.DISCONNECT))
        assertTrue(run.power(PowerCommand.SHUT_DOWN))
        assertEquals(SupplyState.CONNECTED, run.benchPower?.state)
        assertFalse(run.toTray("ram2"))
        assertEquals(SafetyProblem.DISCONNECT_MAINS, run.safetyProblem)
        assertTrue(run.power(PowerCommand.DISCONNECT))
        assertTrue(run.toTray("ram2"))
        assertTrue(run.place("ram2", "DIMM_B2"))
        assertTrue(run.power(PowerCommand.CONNECT))
        assertTrue(run.act("pwr", ActionKind.PRESS))
        assertEquals(SupplyState.RUNNING, run.benchPower?.state)
    }

    @Test
    fun aCpuSeatedTheWrongWayIsAMistakeThatCostsAStar() {
        val lab = parseLab(TestPacks.current("hardware-p1", "labs/02.json"))
        val run = LabRunner(lab, HardwareField).also { it.start() }
        assertTrue(run.next())
        run.answer(0)
        assertTrue(run.power(PowerCommand.SHUT_DOWN))
        assertTrue(run.power(PowerCommand.DISCONNECT))
        assertEquals(0, run.mistakes)
        // Not turned first: the triangles don't line up.
        assertTrue(run.place("cpu", "CPU"))
        assertEquals(1, run.mistakes)
        assertTrue(run.toTray("cpu"))
        assertTrue(run.act("cpu", ActionKind.FLIP))
        assertTrue(run.place("cpu", "CPU"))
        assertTrue(run.completed)
        assertEquals(1, run.mistakes)
        assertEquals(2, run.stars)
    }

    @Test
    fun batteryConnectionDoesNotMeanAllModificationsAreAllowed() {
        val lab = parseLab(TestPacks.current("electronics-p0", "labs/00.json"))
        val run = LabRunner(lab, ElectronicsField).also { it.start() }
        assertFalse(run.toTray("r1"))
        assertEquals(SafetyProblem.DISCONNECT_BATTERY, run.safetyProblem)
        assertTrue(run.setPin("conn", "cap", null))
        assertTrue(run.toTray("r1"))
        assertTrue(run.place("safe470", "D:7"))
        assertTrue(run.setPin("conn", "cap", "BAT"))
        assertEquals(SupplyState.CONNECTED, run.benchPower?.state)
    }
}
