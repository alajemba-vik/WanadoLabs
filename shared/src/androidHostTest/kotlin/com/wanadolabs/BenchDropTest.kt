package com.wanadolabs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.wanadolabs.core.json.members
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.lab.parseLab
import com.wanadolabs.core.scene.PointMm
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.electronics.render.ElectronicsRenderer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * T024 and T070: a part lands where it is let go. Its legs go into the holes under the pointer, the
 * bench never slides away under a held part, and a drag the bench refuses moves nothing.
 */
class BenchDropTest {
    private val reactions: Map<String, String> =
        parseJson(TestPacks.current("core", "fields/electronics/reactions.json"))
            .members
            .mapValues { it.value.str() }

    private val screens =
        listOf(
            // A phone held upright and sideways, a laptop and a monitor.
            2.75f to Size(1080f, 2400f),
            2.75f to Size(2400f, 1080f),
            2f to Size(2560f, 1600f),
            1f to Size(1440f, 900f),
        )

    private fun hand(pack: String, file: String, dp: Float, screen: Size): BenchHand {
        val lab = parseLab(TestPacks.current(pack, file))
        return BenchHand(
            lab,
            ElectronicsField,
            ElectronicsRenderer,
            reactions,
            lab.versions.first(),
            dp,
            screen,
        )
    }

    /** Lab 3, "Which way round": the LED let go over C12 and C13 goes into C12 and C13. */
    private fun ledLab(dp: Float, screen: Size): BenchHand {
        val lab = parseLab(TestPacks.current("electronics-p1", "labs/03.json"))
        val hand = hand("electronics-p1", "labs/03.json", dp, screen)
        val beforeLed = lab.solution.indexOfFirst { it.toString().contains("led1") }
        assertNull(hand.play(lab.solution, beforeLed))
        return hand
    }

    private fun BenchHand.legsCentre(partId: String, anchor: String): Offset {
        val fit = checkNotNull(session.runner.fit(partId, anchor)).values.distinct()
        return fit.map { socketOnScreen(it) }.reduce { sum, at -> sum + at } / fit.size.toFloat()
    }

    @Test
    fun aPartFromTheTrayGoesIntoTheHolesItIsLetGoOver() {
        for ((dp, screen) in screens) {
            val hand = ledLab(dp, screen)
            val expected = hand.session.runner.fit("led1", "C:12")
            hand.dropFromTray("led1", { hand.legsCentre("led1", "C:12") })
            val led = checkNotNull(hand.session.runner.scene.part("led1"))
            assertEquals<Map<String, String?>?>(expected, led.pins.toMap(), "dp $dp on $screen")
        }
    }

    /** T070: a part in the hand hangs with its legs round the pointer, not its body. */
    @Test
    fun aPartInTheHandHasItsLegsAtThePointer() {
        for ((dp, screen) in screens) {
            val hand = ledLab(dp, screen)
            val at = hand.legsCentre("led1", "C:12")
            val held = hand.heldFromTray("led1", at)
            val legs = held.pins.values.reduce { sum, p -> sum + p } / held.pins.size.toFloat()
            assertTrue(
                (legs - at).getDistance() < 2f * dp,
                "dp $dp on $screen: legs at $legs, pointer at $at",
            )
        }
    }

    @Test
    fun theBenchHoldsStillUnderAPartInTheHand() {
        for ((dp, screen) in screens) {
            val hand = ledLab(dp, screen)
            val expected = hand.session.runner.fit("led1", "C:12")
            // The learner aims at the holes as they are when the part is picked up; the camera
            // was on its way somewhere else (a zoom button pressed a moment before).
            var aim = Offset.Zero
            hand.dropFromTray(
                "led1",
                { aim },
                beforeDrag = {
                    hand.session.camera.zoomStep(1.5f)
                    aim = hand.legsCentre("led1", "C:12")
                },
            )
            val led = checkNotNull(hand.session.runner.scene.part("led1"))
            assertEquals<Map<String, String?>?>(expected, led.pins.toMap(), "dp $dp on $screen")
        }
    }

    /** Lab 0: with the battery clipped on, a jumper end can't come out, and the bench stays put. */
    @Test
    fun aRefusedDragDoesNotPanTheBench() {
        for ((dp, screen) in screens) {
            val hand = hand("electronics-p0", "labs/00.json", dp, screen)
            val camera = hand.session.camera
            val feed = hand.views().first { it.part.id == "feed" }
            val end = checkNotNull(feed.pins["b"])
            val before = Triple(camera.cx, camera.cy, camera.scale)
            hand.dragBetween(end, end + Offset(120f * dp, 90f * dp))
            assertEquals("A:7", feed.part.pins["b"], "dp $dp on $screen: the end came out")
            assertEquals(
                before,
                Triple(camera.cx, camera.cy, camera.scale),
                "dp $dp on $screen: the bench moved",
            )
        }
    }

    /** T024: sideways, a snap laid down below the board comes back into view with Fit bench. */
    @Test
    fun fitBenchShowsEveryPartOnTheBench() {
        for ((dp, screen) in screens) {
            val hand = hand("electronics-p0", "labs/00.json", dp, screen)
            val session = hand.session
            assertTrue(session.runner.setPin("conn", "cap", null))
            val bounds = session.renderer.workspaceBounds
            val far = PointMm(bounds.x + bounds.w / 2, bounds.y + bounds.h + 90.0)
            assertTrue(session.rest("conn", mapOf("cap" to far)))
            session.showOverview()
            hand.settle()
            val snap = hand.views().first { it.part.id == "conn" }
            val cap = checkNotNull(snap.pins["cap"])
            assertTrue(hand.inSight(cap), "dp $dp on $screen: the snap is off screen at $cap")
        }
    }
}
