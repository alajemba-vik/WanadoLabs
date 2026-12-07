package com.wanadolabs

import androidx.compose.ui.geometry.Size
import com.wanadolabs.core.field.PowerCommand
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.core.lab.LabSpec
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.fields.hardware.DebugLight
import com.wanadolabs.fields.hardware.DisplayStatus
import com.wanadolabs.fields.hardware.GpuStatus
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.fields.hardware.PcFacts
import com.wanadolabs.fields.hardware.PcStatus
import com.wanadolabs.fields.hardware.PsuStatus
import com.wanadolabs.fields.hardware.RamStatus
import com.wanadolabs.fields.hardware.render.HardwareRenderer
import com.wanadolabs.ui.bench.Grab
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.lab.components.Signal
import com.wanadolabs.ui.screens.lab.components.reading
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonElement
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.bench_plug_keyed
import wanadolabs.shared.generated.resources.bench_wrong_slot_ssd_pcie
import wanadolabs.shared.generated.resources.readout_psu_tight

/**
 * PC Hardware labs as a learner with a mouse plays them: where a cable dropped near a graphics card
 * goes, what the empty slot's sockets take, and what Puff-Puff says when the screen stays dark.
 */
class HardwareBenchTest {
    private val reactions =
        parseJson(TestPacks.current("core", "fields/hardware/reactions.json")).members.mapValues {
            it.value.str()
        }

    private val buildIt = parseLab(TestPacks.current("hardware-p4", "labs/14.json"))

    private fun hand(
        lab: LabSpec = buildIt,
        dp: Float = 1f,
        screen: Size = Size(1440f, 900f),
    ) = BenchHand(lab, HardwareField, HardwareRenderer, reactions, lab.versions.first(), dp, screen)

    private val solution: List<JsonElement>
        get() = buildIt.versions.first().solution

    /** Lab 14's solution up to its first power cable: the board, the card and the PSU are in. */
    private fun builtToCables(hand: BenchHand) {
        val firstCable = solution.indexOfFirst { it.toString().contains("c24") }
        assertNull(hand.play(solution, firstCable))
    }

    /** Lab 14's solution steps that don't touch [cables], from the first power cable on. */
    private fun restWithout(vararg cables: String): List<JsonElement> =
        solution.drop(solution.indexOfFirst { it.toString().contains("c24") }).filterNot { op ->
            cables.any { op.toString().contains("\"$it\"") }
        }

    /**
     * T065: the 16-pin cable let go on the card's top edge and the display cable on its bracket,
     * away from the drawn sockets, went down on the card unplugged, so the finished PC showed No
     * signal. Each now goes into the card's socket for it, and the build reaches its goal.
     */
    @Test
    fun cablesLetGoOnTheCardGoIntoItsSockets() {
        for ((dp, screen) in
            listOf(1f to Size(1440f, 900f), 2f to Size(2560f, 1600f), 1f to Size(800f, 700f))) {
            for ((dx, dy) in listOf(-30.0 to 0.0, -15.0 to 3.0, -60.0 to 6.0)) {
                val hand = hand(dp = dp, screen = screen)
                builtToCables(hand)
                hand.dropFromTray("cpcie", hand.onScreen("GPU1_PWR", dx, dy))
                hand.dropFromTray("hdmi", hand.onScreen("GPU1_HDMI", 0.0, dy - 12))
                val scene = hand.session.runner.scene
                val where = "dp $dp $screen, dropped ($dx, $dy) mm off"
                assertEquals("GPU1_PWR", scene.part("cpcie")?.pins?.get("b"), where)
                assertEquals("PSU_PCIE", scene.part("cpcie")?.pins?.get("a"), where)
                assertEquals("GPU1_HDMI", scene.part("hdmi")?.pins?.get("b"), where)
                assertEquals("MON_HDMI", scene.part("hdmi")?.pins?.get("a"), where)
                assertNull(hand.play(restWithout("cpcie", "hdmi")), where)
            }
        }
    }

    /**
     * T065: a graphics card's sockets are on the card. With the card in the top slot, a cable
     * dropped right on the empty lower slot's power or display socket does not go into it.
     */
    @Test
    fun theEmptySlotsSocketsTakeNothing() {
        val hand = hand()
        val runner = hand.session.runner
        val beforeCard = solution.indexOfFirst { it.toString().contains("\"gpu\"") }
        assertNull(hand.play(solution, beforeCard))
        for (socket in listOf("GPU1_PWR", "GPU2_PWR")) assertFalse(
            runner.canSetPin("cpcie", "b", socket),
            "$socket with no card",
        )
        val firstCable = solution.indexOfFirst { it.toString().contains("c24") }
        val wait = parseJson("""{"wait": 16}""")
        assertNull(
            hand.play(solution.subList(beforeCard, firstCable) + wait, firstCable - beforeCard)
        )
        assertTrue(runner.canSetPin("cpcie", "b", "GPU1_PWR"))
        assertFalse(runner.canSetPin("cpcie", "b", "GPU2_PWR"))
        assertFalse(runner.canSetPin("hdmi", "b", "GPU2_HDMI"))
        hand.dropFromTray("cpcie", hand.onScreen("GPU2_PWR"))
        hand.dropFromTray("hdmi", hand.onScreen("GPU2_HDMI"))
        val scene = runner.scene
        assertFalse("GPU2_PWR" in scene.part("cpcie")!!.pins.values)
        assertFalse("GPU2_HDMI" in scene.part("hdmi")!!.pins.values)
    }

    /** A card lifted out and put back in the same slot takes the plugs lying on its sockets. */
    @Test
    fun aCardPutBackTakesItsCablesAgain() {
        val hand = hand()
        val beforePower = solution.indexOfFirst { it.toString().contains("power") }
        assertNull(hand.play(solution, beforePower))
        val session = hand.session
        val scene = session.runner.scene
        assertTrue(session.toTray("gpu"))
        assertNull(scene.part("cpcie")?.pins?.get("b"))
        assertTrue(session.place("gpu", "PCIE1"))
        assertEquals("GPU1_PWR", scene.part("cpcie")?.pins?.get("b"))
        assertEquals("GPU1_HDMI", scene.part("hdmi")?.pins?.get("b"))
    }

    /**
     * T065: with the display cable's far end lying unplugged, the PC runs with No signal. Puff-Puff
     * says why: the cable's other end is not in, not only that there is no picture.
     */
    @Test
    fun noSignalSaysWhy() {
        val hand = hand()
        builtToCables(hand)
        hand.dropFromTray("hdmi", hand.emptySpot())
        val runner = hand.session.runner
        assertEquals("MON_HDMI", runner.scene.part("hdmi")?.pins?.get("a"))
        assertNull(runner.scene.part("hdmi")?.pins?.get("b"))
        // Played as part of a longer run, so the unfinished lab is not a failure.
        val rest = restWithout("hdmi")
        assertNull(hand.play(rest + parseJson("""{"wait": 16}"""), rest.size))
        val facts = hand.session.ui.facts
        assertEquals(PcStatus.NO_DISPLAY.name, facts[PcFacts.STATUS])
        assertEquals(DisplayStatus.CABLE_LOOSE.name, facts[PcFacts.DISPLAY_STATUS])
        val said = (runner.coachMessage as? CoachMessage.Text)?.text.orEmpty()
        assertTrue("other end is not plugged in" in said, "Puff-Puff said: $said")
    }

    /**
     * A fitted card's bracket reaches the case's rear wall: a press on it takes hold of the card.
     */
    @Test
    fun aPressOnTheBracketTakesHoldOfTheCard() {
        val hand = hand()
        builtToCables(hand)
        for (dy in listOf(-9.0, -6.0, 5.0)) assertEquals(
            "gpu",
            (hand.grabAt(hand.onScreen("GPU1_HDMI", 0.0, dy)) as? Grab.Whole)?.part?.id,
            "${dy} mm from the card's port",
        )
    }

    /**
     * An upright phone opens on the case alone. A cable end left lying on the desk beyond it is out
     * of view, and Fit bench brings it back.
     */
    @Test
    fun fitBenchShowsALooseEndBesideTheCase() {
        val lab = parseLab(TestPacks.current("hardware-p3", "labs/11.json"))
        val hand = hand(lab, screen = Size(430f, 932f))
        val session = hand.session
        assertTrue(session.power(PowerCommand.SHUT_DOWN))
        assertTrue(session.power(PowerCommand.DISCONNECT))
        val spot = PointMm(-60.0, 140.0)
        assertTrue(session.rest("hdmi", mapOf("b" to spot)))
        hand.settle()
        assertFalse(hand.inSight(session.camera.toPx(spot)), "the opening view shows the case")
        session.showOverview()
        hand.settle()
        assertTrue(hand.inSight(session.camera.toPx(spot)), "Fit bench shows the loose end")
    }

    /**
     * "Prepare your PC bench" starts with the case closed. The side panel hides the board, so a
     * press on the memory takes hold of the panel; once the PC is shut down and unplugged, the
     * learner drags the panel to the tray and the lab plays through with gestures, as written.
     */
    @Test
    fun theFirstLabTakesTheSidePanelOffBeforeTheMemory() {
        val lab = parseLab(TestPacks.current("hardware-p0", "labs/00.json"))
        val solution = lab.versions.first().solution
        for ((dp, screen) in listOf(1f to Size(1440f, 900f), 2f to Size(1864f, 860f))) {
            val hand = hand(lab, dp, screen)
            val scene = hand.session.runner.scene
            assertFalse(scene.part("panel")!!.inTray, "the case starts closed")
            assertEquals(
                "panel",
                (hand.grabAt(hand.onScreen("DIMM_B2")) as? Grab.Whole)?.part?.id,
                "the panel covers the board",
            )
            val panelStep = solution.indexOfFirst { it.toString().contains("\"panel\"") }
            val ramStep = solution.indexOfFirst { it.toString().contains("ram2") }
            assertTrue(panelStep in 1 until ramStep, "the panel comes off before the memory")
            assertNull(hand.play(solution), "dp $dp $screen")
            assertTrue(scene.part("panel")!!.inTray)
        }
    }

    /**
     * T058: in "Seat the graphics card" the card could go in while the question waited, and the
     * 4-lane slot said nothing. The bench waits for the answer; then the lower slot is named.
     */
    @Test
    fun theCardWaitsForTheAnswerAndTheSlowSlotIsNamed() {
        val lab = parseLab(TestPacks.current("hardware-p3", "labs/09.json"))
        val hand = hand(lab)
        val session = hand.session
        val runner = session.runner
        session.continueStep(runner.stepIndex)
        assertFalse(session.place("gpu", "PCIE2"), "placed while the question waited")
        assertEquals(CoachMessage.AnswerFirst, runner.coachMessage)
        session.answer(runner.stepIndex, 0)
        if (runner.predictionAnswered) session.continueStep(runner.stepIndex)
        // The safety step: the PC is shut down and unplugged before the card goes in.
        assertTrue(session.power(PowerCommand.SHUT_DOWN))
        assertTrue(session.power(PowerCommand.DISCONNECT))
        assertTrue(
            session.place("gpu", "PCIE2"),
            "step ${runner.stepIndex}: ${runner.coachMessage}, ${runner.facts}",
        )
        assertEquals(GpuStatus.SLOW.name, runner.facts[PcFacts.GPU_STATUS])
        assertEquals(
            CoachMessage.WrongSpot("RX-320 graphics card", "PCIe x4", "PCIe x16"),
            runner.coachMessage,
        )
        assertTrue(session.place("gpu", "PCIE1"))
        val seated = (runner.coachMessage as? CoachMessage.Text)?.text.orEmpty()
        assertTrue("no power cable yet" in seated, "Puff-Puff said: $seated")
    }

    /**
     * T052, T054: an M.2 SSD let go on the PCIe x4 slot does not go in; it goes back saying where
     * it belongs, and the try costs one mistake. Let go on empty bench, it costs none.
     */
    @Test
    fun anSsdDroppedOnAPcieSlotGoesBackAndCostsAMistake() {
        val lab = parseLab(TestPacks.current("hardware-p2", "labs/07.json"))
        val hand = hand(lab)
        val runner = hand.session.runner
        val ssdStep = lab.versions.first().solution.indexOfFirst { it.toString().contains("ssd") }
        assertNull(hand.play(lab.versions.first().solution, ssdStep))
        hand.dropFromTray("ssd", hand.emptySpot())
        assertEquals(0, runner.mistakes, "a drop on empty bench")
        if (!runner.scene.part("ssd")!!.inTray) assertTrue(hand.session.toTray("ssd"))
        hand.dropFromTray("ssd", hand.onScreen("PCIE2"))
        val ssd = runner.scene.part("ssd")!!
        assertTrue(ssd.pins.values.all { it == null }, "the SSD went in at ${ssd.pins}")
        assertEquals(
            Res.string.bench_wrong_slot_ssd_pcie,
            (hand.session.ui.feedbackNote as? UiText.Resource)?.id,
        )
        assertEquals(1, runner.mistakes)
    }

    /** T055: a plug let go on a header of another kind is refused, and that costs one mistake. */
    @Test
    fun aPlugOnTheWrongHeaderCostsAMistake() {
        val hand = hand()
        builtToCables(hand)
        val runner = hand.session.runner
        assertEquals(0, runner.mistakes)
        hand.dropFromTray("c24", hand.onScreen("MB_EPS"))
        assertTrue("MB_EPS" !in runner.scene.part("c24")!!.pins.values.filterNotNull())
        assertEquals(
            Res.string.bench_plug_keyed,
            (hand.session.ui.feedbackNote as? UiText.Resource)?.id,
        )
        assertEquals(1, runner.mistakes)
    }

    /**
     * T066: in Lab 15 the memory already works in A2 and B2. Moving a stick into another
     * dual-channel pair gets Puff-Puff's word that A2 and B2 come first, and costs one mistake;
     * moving it back costs none.
     */
    @Test
    fun movingWorkingMemoryOutOfA2AndB2CostsAMistake() {
        val lab = parseLab(TestPacks.current("hardware-p4", "labs/15.json"))
        val session = hand(lab).session
        val runner = session.runner
        session.continueStep(runner.stepIndex)
        assertTrue(session.power(PowerCommand.SHUT_DOWN))
        assertTrue(session.power(PowerCommand.DISCONNECT))
        assertEquals(RamStatus.GOOD.name, runner.facts["ram.status"])
        assertEquals(0, runner.mistakes)
        assertTrue(session.place("ram1", "DIMM_A1"))
        assertEquals(RamStatus.DUAL_OK.name, runner.facts["ram.status"])
        assertEquals(1, runner.mistakes)
        val said = (runner.coachMessage as? CoachMessage.Text)?.text.orEmpty()
        assertTrue("A2 and B2" in said, "Puff-Puff said: $said")
        assertTrue(session.place("ram1", "DIMM_A2"))
        assertEquals(1, runner.mistakes)
    }

    /**
     * T060, T066: the VGA debug light means the graphics could not start. A screen cable in the
     * wrong port leaves it off; a card with no power lights it.
     */
    @Test
    fun theVgaLightIsLitOnlyWhenTheGraphicsCannotStart() {
        val wrongPort = hand(parseLab(TestPacks.current("hardware-p3", "labs/11.json")))
        val facts = wrongPort.session.runner.facts
        assertEquals(PcStatus.NO_DISPLAY.name, facts[PcFacts.STATUS])
        assertEquals(DisplayStatus.ONBOARD_PORT.name, facts[PcFacts.DISPLAY_STATUS])
        assertEquals("", facts[PcFacts.BOARD_LED])
        val unpowered = hand(parseLab(TestPacks.current("hardware-p3", "labs/10.json")))
        val cardFacts = unpowered.session.runner.facts
        assertEquals(DisplayStatus.CARD_UNPOWERED.name, cardFacts[PcFacts.DISPLAY_STATUS])
        assertEquals(DebugLight.VGA.name, cardFacts[PcFacts.BOARD_LED])
    }

    /** T055: the fan-cable fault leaves the cable hanging off the cooler, not in the tray. */
    @Test
    fun theFanFaultLeavesTheCableOnTheCooler() {
        val lab = parseLab(TestPacks.current("hardware-p2", "labs/08.json"))
        val fan = lab.versions.first { it.name == "fan-unplugged" }
        val runner = BenchHand(lab, HardwareField, HardwareRenderer, reactions, fan).session.runner
        val cable = runner.scene.part("cfan")!!
        assertFalse(cable.inTray)
        assertEquals("COOLER_FAN", cable.pins["a"])
        assertNull(cable.pins["b"])
    }

    /** T067: a PC that boots on a supply close to its limit says so on the readings line. */
    @Test
    fun theReadingsSayWhenTheSupplyIsCloseToItsLimit() {
        val facts =
            mapOf<String, Any>(
                PcFacts.STATUS to PcStatus.BOOTS.name,
                PcFacts.SCREEN to "Desktop ready",
                PcFacts.FPS to 210.0,
                PcFacts.PSU_STATUS to PsuStatus.TIGHT.name,
                PcFacts.PSU_LOAD to 0.96,
            )
        val readout = reading(Instrument("pcmon", PcFacts.FPS, ""), facts, completed = false)
        val line = readout.status as UiText.Resource
        assertEquals(Res.string.readout_psu_tight, line.id)
        assertEquals(listOf<Any>("96%"), line.args.toList())
        assertEquals(Signal.Warning, readout.signal)
    }
}
