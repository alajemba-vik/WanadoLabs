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
import kotlin.test.assertNull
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
        // The case is closed until its side panel comes off.
        assertTrue(run.toTray("panel"))
        assertTrue(run.toTray("ram2"))
        assertTrue(run.place("ram2", "DIMM_B2"))
        assertTrue(run.power(PowerCommand.CONNECT))
        assertTrue(run.act("pwr", ActionKind.PRESS))
        assertEquals(SupplyState.RUNNING, run.benchPower?.state)
    }

    /**
     * In "Prepare your PC bench" the case starts closed: until the side panel is off, nothing goes
     * into a socket inside it, from the tray or on a cable. Sockets outside the case (the rear
     * ports) still take a plug.
     */
    @Test
    fun nothingGoesInsideTheCaseWhileItsSidePanelIsOn() {
        val lab = parseLab(TestPacks.current("hardware-p0", "labs/00.json"))
        val run = LabRunner(lab, HardwareField).also { it.start() }
        assertTrue(run.power(PowerCommand.SHUT_DOWN))
        assertTrue(run.power(PowerCommand.DISCONNECT))
        assertTrue(run.toTray("ram2"))
        assertFalse(run.place("ram2", "DIMM_B2"), "a stick through the closed panel")
        assertFalse(run.canSetPin("fp", "b", "F_PANEL"), "a header under the closed panel")
        assertFalse(run.canSetPin("c24", "b", "MB_24"), "a header under the closed panel")
        assertTrue(run.canSetPin("hdmi", "b", "MB_HDMI"), "the rear port is outside the case")
        assertTrue(run.toTray("panel"))
        assertTrue(run.place("ram2", "DIMM_B2"))
        assertTrue(run.canSetPin("fp", "b", "F_PANEL"))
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

    /** Lab 12 starts live (the snap is on the battery) with the meter OFF. */
    private fun liveMeterLab(): LabRunner {
        val lab = parseLab(TestPacks.current("electronics-p3", "labs/12.json"))
        return LabRunner(lab, ElectronicsField).also { it.start() }
    }

    @Test
    fun aMeterThatIsOffOrOnVoltsMovesFreelyOnALiveCircuit() {
        val run = liveMeterLab()
        assertEquals(SupplyState.CONNECTED, run.benchPower?.state)
        assertTrue(run.setPin("meter", "red", "T+:3"), "an OFF meter's probe moves")
        assertTrue(run.act("meter", ActionKind.TURN, 1.0))
        assertTrue(run.setPin("meter", "black", "B-:3"), "a voltmeter's probe moves")
        assertNull(run.safetyProblem)
    }

    @Test
    fun aLiveMeterAlwaysTurnsBackToOff() {
        val run = liveMeterLab()
        assertTrue(run.act("meter", ActionKind.TURN, 1.0))
        assertTrue(run.setPin("meter", "red", "T+:3"))
        // The next click round is mA, which needs the battery off while a probe touches the
        // circuit.
        assertFalse(run.act("meter", ActionKind.TOGGLE))
        assertEquals(SafetyProblem.METER_POWER_OFF, run.safetyProblem)
        assertTrue(run.act("meter", ActionKind.TURN, 0.0), "OFF is always reachable")
        assertEquals("OFF", run.scene.part("meter")?.texts?.get("mode"))
    }

    @Test
    fun currentAndContinuityNeedTheBatteryOffOnlyWhileAProbeTouchesTheCircuit() {
        val run = liveMeterLab()
        // Both probes at the meter: the dial turns anywhere.
        assertTrue(run.act("meter", ActionKind.TURN, 2.0))
        assertTrue(run.act("meter", ActionKind.TURN, 3.0))
        assertTrue(run.act("meter", ActionKind.TURN, 1.0))
        // A probe on the live circuit: not to mA, and an mA meter's probes stay put.
        assertTrue(run.setPin("meter", "red", "T+:3"))
        assertFalse(run.act("meter", ActionKind.TURN, 2.0))
        assertTrue(run.setPin("meter", "red", null))
        assertTrue(run.act("meter", ActionKind.TURN, 2.0))
        assertFalse(run.setPin("meter", "red", "T+:3"))
        assertEquals(SafetyProblem.METER_POWER_OFF, run.safetyProblem)
    }

    @Test
    fun aDialWithAnUnknownLabelClicksToOff() {
        val run = liveMeterLab()
        val meter = checkNotNull(run.scene.part("meter"))
        assertTrue(run.setPin("meter", "red", "T+:3"))
        meter.texts["mode"] = "?"
        // The safety check and the dial agree: the click goes to OFF, which is always allowed.
        assertTrue(run.act("meter", ActionKind.TOGGLE))
        assertEquals("OFF", meter.texts["mode"])
    }

    @Test
    fun theBatteryGoesOnOnlyAfterBothLeads() {
        val lab = parseLab(TestPacks.current("electronics-p3", "labs/13.json"))
        val run = LabRunner(lab, ElectronicsField).also { it.start() }
        assertTrue(run.setPin("conn", "red", null))
        assertFalse(run.setPin("conn", "cap", "BAT"))
        assertEquals(SafetyProblem.WIRE_BEFORE_BATTERY, run.safetyProblem)
        assertTrue(run.setPin("conn", "red", "T+:2"))
        assertTrue(run.setPin("conn", "cap", "BAT"))
    }

    @Test
    fun theBatteryStaysOffWhileContinuityProbesTouchTheCircuit() {
        val lab = parseLab(TestPacks.current("electronics-p3", "labs/13.json"))
        val run = LabRunner(lab, ElectronicsField).also { it.start() }
        assertTrue(run.act("meter", ActionKind.TURN, 3.0))
        assertTrue(run.setPin("meter", "red", "T+:3"))
        assertFalse(run.setPin("conn", "cap", "BAT"))
        assertEquals(SafetyProblem.METER_POWER_OFF, run.safetyProblem)
        assertTrue(run.setPin("meter", "red", null))
        assertTrue(run.setPin("conn", "cap", "BAT"))
    }

    @Test
    fun mainsReconnectsOnlyWithAPowerSupplyFitted() {
        val lab = parseLab(TestPacks.current("hardware-p4", "labs/14.json"))
        val run = LabRunner(lab, HardwareField).also { it.start() }
        assertEquals(SupplyState.ISOLATED, run.benchPower?.state)
        assertFalse(run.power(PowerCommand.CONNECT))
        assertEquals(SafetyProblem.INSTALL_PSU, run.safetyProblem)
        assertTrue(run.place("psu", "PSU_BAY"))
        assertTrue(run.power(PowerCommand.CONNECT))
        assertEquals(SupplyState.CONNECTED, run.benchPower?.state)
    }
}
