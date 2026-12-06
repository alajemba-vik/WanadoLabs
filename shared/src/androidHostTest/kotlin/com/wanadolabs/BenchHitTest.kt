package com.wanadolabs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.fields.electronics.BenchCalibration
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.ElectronicsPart
import com.wanadolabs.fields.electronics.Pin
import com.wanadolabs.fields.electronics.render.ElectronicsRenderer
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.fields.hardware.render.HardwareRenderer
import com.wanadolabs.ui.bench.Grab
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The mouse problems found in testing, replayed on the real labs: a press takes the part drawn on
 * top, never one hidden under it.
 */
class BenchHitTest {
    private fun reactions(field: String): Map<String, String> =
        parseJson(TestPacks.current("core", "fields/$field/reactions.json")).members.mapValues {
            it.value.str()
        }

    private fun electronics(pack: String, file: String): Pair<BenchHand, List<*>> {
        val lab = parseLab(TestPacks.current(pack, file))
        val version = lab.versions.first()
        val hand =
            BenchHand(
                lab,
                ElectronicsField,
                ElectronicsRenderer,
                reactions("electronics"),
                version,
                dp = 2f,
                screen = Size(2560f, 1600f),
            )
        return hand to version.solution
    }

    /**
     * T035: in "Check the connections" the black probe lies across the jumper, the resistor and the
     * LED. A press anywhere on its handle takes the probe, not what lies under it.
     */
    @Test
    fun aProbeLyingOverTheCircuitIsTakenByItsHandle() {
        val lab = parseLab(TestPacks.current("electronics-p3", "labs/14.json"))
        val version = lab.versions.first()
        val hand =
            BenchHand(
                lab,
                ElectronicsField,
                ElectronicsRenderer,
                reactions("electronics"),
                version,
                dp = 2f,
                screen = Size(2560f, 1600f),
            )
        assertNull(hand.play(version.solution, version.solution.size - 1))
        val views = hand.views()
        val meter = views.single { it.part.type == ElectronicsPart.METER }
        val tip = meter.pins.getValue(Pin.BLACK)
        val handleEnd =
            checkNotNull(
                ElectronicsRenderer.leadHandleEnd(
                    meter.part,
                    Pin.BLACK,
                    tip,
                    meter.pxPerMm,
                    hand.session.camera,
                )
            )
        var overOthers = 0
        for (i in 1..9) {
            val at = tip + (handleEnd - tip) * (i / 10f)
            val under = views.filter {
                it !== meter &&
                    ElectronicsRenderer.touches(
                        it.part,
                        it.pins,
                        it.pxPerMm,
                        hand.session.camera,
                        false,
                        at,
                        0f,
                    )
            }
            if (under.isNotEmpty()) overOthers++
            val grab = hand.grabAt(at)
            assertTrue(
                grab is Grab.Pin && grab.part === meter.part && grab.pin == Pin.BLACK,
                "a press on the black probe at ${i * 10}% of its handle took $grab",
            )
        }
        assertTrue(overOthers > 0, "the probe should lie over another part in this lab")
    }

    /**
     * T043: in "Match the colour" each dial sits on resistor legs and jumper ends. A press on a
     * dial's rotor turns the dial.
     */
    @Test
    fun aDialIsTurnedWhereItShowsEvenOverOtherParts() {
        val (hand, solution) = electronics("electronics-p4", "labs/20.json")
        @Suppress("UNCHECKED_CAST")
        assertNull(hand.play(solution as List<kotlinx.serialization.json.JsonElement>, 1))
        val pots = hand.views().filter { it.part.type == ElectronicsPart.POT }
        assertEquals(3, pots.size)
        for (pot in pots) {
            val wiper = pot.pins.getValue(Pin.P2)
            val rotor = wiper - Offset(0f, BenchCalibration.POT_LIFT.toFloat() * pot.pxPerMm)
            for (dx in listOf(-2f, 0f, 2f)) {
                val grab = hand.grabAt(rotor + Offset(dx * pot.pxPerMm, 0f))
                assertTrue(
                    grab is Grab.Turn && grab.part === pot.part,
                    "a press on ${pot.part.id}'s rotor took $grab",
                )
            }
        }
    }

    /**
     * T028: in "Dimmer" the yellow jumper's end lies just above the dial. A press on the dial's
     * rotor turns the dial, and a drag turns it smoothly from where it is, not by a jump.
     */
    @Test
    fun theDimmersDialIsTurnedWhereItShows() {
        val (hand, solution) = electronics("electronics-p2", "labs/09.json")
        @Suppress("UNCHECKED_CAST")
        val steps = solution as List<kotlinx.serialization.json.JsonElement>
        assertNull(hand.play(steps, steps.indexOfFirst { it.toString().contains("turn") }))
        val pot = hand.views().single { it.part.type == ElectronicsPart.POT }
        val wiper = pot.pins.getValue(Pin.P2)
        val rotor = wiper - Offset(0f, BenchCalibration.POT_LIFT.toFloat() * pot.pxPerMm)
        for (dy in listOf(-2f, -1f, 0f, 1f)) for (dx in listOf(-2f, 0f, 2f)) {
            val grab = hand.grabAt(rotor + Offset(dx * pot.pxPerMm, dy * pot.pxPerMm))
            assertTrue(
                grab is Grab.Turn && grab.part === pot.part,
                "a press on the rotor took $grab",
            )
        }
        val before = ElectronicsField.dialPosition(pot.part)
        // Just past what tells a drag from a tap: the dial barely moves.
        hand.dragBetween(rotor, rotor + Offset(12f * 2f, 0f))
        val after = ElectronicsField.dialPosition(pot.part)
        assertTrue(after - before in 0.0..0.02, "a small drag turned the dial $before -> $after")
    }

    /**
     * T065: in "Build it yourself" the 16-pin cable went on the card first; carrying its free end
     * to the PSU pulled the card end off. The end in the hand is the only one that moves.
     */
    @Test
    fun carryingACablesFreeEndLeavesItsOtherEndPlugged() {
        val lab = parseLab(TestPacks.current("hardware-p4", "labs/14.json"))
        val version = lab.versions.first()
        val solution = version.solution
        val firstCable = solution.indexOfFirst { it.toString().contains("cpcie") }
        for ((dp, screen) in listOf(1f to Size(1440f, 900f), 2f to Size(2560f, 1600f))) {
            val hand =
                BenchHand(
                    lab,
                    HardwareField,
                    HardwareRenderer,
                    reactions("hardware"),
                    version,
                    dp,
                    screen,
                )
            assertNull(hand.play(solution, firstCable))
            assertNull(hand.plugEnd("cpcie", "b", "GPU1_PWR"))
            assertNull(hand.plugEnd("cpcie", "a", "PSU_PCIE"))
            val cable = checkNotNull(hand.session.runner.scene.part("cpcie"))
            assertEquals(mapOf("a" to "PSU_PCIE", "b" to "GPU1_PWR"), cable.pins.toMap())
        }
    }

    /** Fix 38a: a power cable comes out of the tray by its free end, its PSU end already in. */
    @Test
    fun aPowerCableComesOutOfTheTrayAnchoredAtThePsu() {
        val lab = parseLab(TestPacks.current("hardware-p4", "labs/14.json"))
        val version = lab.versions.first()
        val solution = version.solution
        val firstCable = solution.indexOfFirst { it.toString().contains("cpcie") }
        val hand = BenchHand(lab, HardwareField, HardwareRenderer, reactions("hardware"), version)
        assertNull(hand.play(solution, firstCable))
        val cable = checkNotNull(hand.session.runner.scene.part("cpcie"))
        assertTrue(cable.inTray)
        assertNull(hand.plugEnd("cpcie", "b", "GPU1_PWR"))
        assertEquals(mapOf("a" to "PSU_PCIE", "b" to "GPU1_PWR"), cable.pins.toMap())
    }

    /** Fix 39: cables plugged into a card go where the card goes. */
    @Test
    fun aCardMovedToAnotherSlotTakesItsCablesAlong() {
        val lab = parseLab(TestPacks.current("hardware-p4", "labs/14.json"))
        val version = lab.versions.first()
        val solution = version.solution
        val beforePower = solution.indexOfFirst { it.toString().contains("power") }
        val hand = BenchHand(lab, HardwareField, HardwareRenderer, reactions("hardware"), version)
        assertNull(hand.play(solution, beforePower))
        val session = hand.session
        val scene = session.runner.scene
        assertTrue(session.place("gpu", "PCIE2"))
        assertEquals("GPU2_PWR", scene.part("cpcie")?.pins?.get("b"))
        assertEquals("GPU2_HDMI", scene.part("hdmi")?.pins?.get("b"))
        assertTrue(session.toTray("gpu"))
        assertNull(scene.part("cpcie")?.pins?.get("b"))
        assertEquals("PSU_PCIE", scene.part("cpcie")?.pins?.get("a"))
    }

    /**
     * The safety lab's step 3: the snap clipped onto the battery is lifted by a press anywhere on
     * it as drawn, on a laptop screen as on the web (dpr 1.6), not panned past.
     */
    @Test
    fun aClippedSnapIsLiftedFromWhereItIsDrawn() {
        val lab = parseLab(TestPacks.current("electronics-p0", "labs/00.json"))
        for ((dp, screen) in
            listOf(1f to Size(1440f, 900f), 1.6f to Size(3456f, 2168f), 2f to Size(2560f, 1600f))) {
            val hand =
                BenchHand(
                    lab,
                    ElectronicsField,
                    ElectronicsRenderer,
                    reactions("electronics"),
                    lab.versions.first(),
                    dp,
                    screen,
                )
            val lift = lab.solution.indexOfFirst { it.toString().contains("conn") }
            assertNull(hand.play(lab.solution, lift))
            val snap = hand.views().first { it.part.id == "conn" }
            val cap = checkNotNull(snap.pins[Pin.CAP])
            val w = (BenchCalibration.SNAP_W * snap.pxPerMm).toFloat()
            val h = (BenchCalibration.SNAP_H * snap.pxPerMm).toFloat()
            for (at in
                listOf(cap, cap + Offset(-w * .4f, -h * .3f), cap + Offset(w * .4f, h * .3f))) {
                val grab = hand.grabAt(at)
                assertTrue(
                    grab is Grab.Pin && grab.part.id == "conn" && grab.pin == Pin.CAP,
                    "dp $dp: pressing the drawn snap at $at took $grab",
                )
            }
            hand.dragBetween(cap, hand.emptySpot())
            assertNull(snap.part.pins[Pin.CAP], "dp $dp: the snap stayed on the battery")
        }
    }
}
