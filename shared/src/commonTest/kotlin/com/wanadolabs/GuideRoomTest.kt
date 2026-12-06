package com.wanadolabs

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.wanadolabs.ui.screens.lab.LabLayout
import com.wanadolabs.ui.screens.lab.components.GuideGeometry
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
}
