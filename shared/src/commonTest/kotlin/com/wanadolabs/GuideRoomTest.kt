package com.wanadolabs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.screens.lab.LabLayout
import com.wanadolabs.ui.screens.lab.components.GuideGeometry
import com.wanadolabs.ui.screens.lab.components.guideCardMax
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The guide card and the parts organiser share a phone held upright without covering each other.
 */
class GuideRoomTest {
    private val inCard = Offset(40f, 40f)

    private fun geometry(cardHeight: Float) =
        GuideGeometry().apply {
            update(Rect(0f, 0f, 400f, 800f), inCard, 30f, homeLift = 100f)
            cardSize = Size(380f, cardHeight)
        }

    /** A card moved up the bench, whose next step says more, grows upwards over the bench. */
    @Test
    fun aMovedCardGrowsUpwardsRatherThanOverTheOrganiser() {
        val pin = Offset(200f, 500f)
        val short = geometry(150f).cardTopLeft(pin)
        assertEquals(460f, short.y, "a short card stays where it was put")
        val tall = geometry(320f).cardTopLeft(pin)
        assertEquals(800f - 100f - 320f, tall.y)
    }

    /** A card the learner put on the organiser stays there. */
    @Test
    fun aCardPutOnTheOrganiserStaysThere() {
        val pin = Offset(200f, 760f)
        assertEquals(800f - 150f, geometry(150f).cardTopLeft(pin).y)
    }

    /** At the largest system text size, the card may be taller, so a question's answers fit. */
    @Test
    fun biggerTextGetsATallerCard() {
        val normal = LabLayout(400.dp, 860.dp, extraRoom = true, hasStorage = true)
        val large = normal.copy(fontScale = 2f)
        assertTrue(large.maxCardHeight > normal.maxCardHeight * 1.25f)
        assertTrue(large.guideBottomReserved(true) < 860.dp * .8f, "the bench keeps some room")
    }

    /**
     * A two-line question with three one-line answers needs about 312dp: the grab strip and header
     * (59), a hairline, the question (48), three answers with their gaps and the reading's padding
     * (156), a hairline and the footer (48). The top bar takes 56dp and the card keeps 12dp from
     * each edge.
     */
    private val threeAnswers = 312.dp
    private val topBar = 56.dp

    /** Upright, a question may use all the height above the organiser, never over it. */
    @Test
    fun anUprightQuestionShowsAllItsAnswers() {
        val layout = LabLayout(390.dp, 780.dp, extraRoom = true, hasStorage = true)
        val room = 780.dp - topBar - 24.dp
        val max = guideCardMax(layout.maxCardHeight, room, layout.homeLift, question = true)
        assertTrue(layout.maxCardHeight < threeAnswers, "the default cap alone would scroll")
        assertTrue(max >= threeAnswers, "the answers fit: $max")
        assertTrue(max <= room - layout.homeLift, "the card stays clear of the organiser")
        assertEquals(
            minOf(layout.maxCardHeight, room),
            guideCardMax(layout.maxCardHeight, room, layout.homeLift, question = false),
            "other steps keep the default",
        )
    }

    /** Sideways the organiser runs down the side, so a question gets the bench's whole height. */
    @Test
    fun aSidewaysQuestionGetsTheWholeHeight() {
        val layout = LabLayout(844.dp, 390.dp, extraRoom = true, hasStorage = true)
        assertTrue(layout.sideways)
        val room = 390.dp - topBar - 24.dp
        assertEquals(room, guideCardMax(layout.maxCardHeight, room, layout.homeLift, true))
    }

    /**
     * On a wide screen the guide is as much wider as the rest of the lab's chrome; phones keep
     * theirs.
     */
    @Test
    fun aWideScreenGetsAWiderGuide() {
        val desk = LabLayout(1280.dp, 800.dp, extraRoom = false, hasStorage = true)
        val wide = desk.copy(chrome = 1.15f)
        assertEquals(desk.maxCardWidth * 1.15f, wide.maxCardWidth)
        assertTrue(
            wide.sideGuideWidth(true) > desk.sideGuideWidth(true),
            "the bench keeps it clear",
        )
    }
}
