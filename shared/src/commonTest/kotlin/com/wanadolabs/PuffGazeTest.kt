package com.wanadolabs

import androidx.compose.ui.geometry.Offset
import com.wanadolabs.ui.mascot.puffGaze
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PuffGazeTest {
    @Test
    fun returnsToNeutralWithoutTargetOrCentre() {
        assertEquals(Offset.Zero, puffGaze(null, Offset.Zero))
        assertEquals(Offset.Zero, puffGaze(Offset.Zero, null))
        assertEquals(Offset.Zero, puffGaze(Offset(10f, 20f), Offset(10f, 20f)))
    }

    @Test
    fun followsTheTargetAndStaysInsideItsTravelLimits() {
        val centre = Offset(100f, 100f)
        assertTrue(puffGaze(Offset(400f, 100f), centre).x > 0f)
        assertTrue(puffGaze(Offset(0f, 100f), centre).x < 0f)
        assertTrue(puffGaze(Offset(100f, 400f), centre).y > 0f)
        assertTrue(puffGaze(Offset(100f, 0f), centre).y < 0f)
        for (x in -2000..2000 step 200) {
            for (y in -2000..2000 step 200) {
                val gaze = puffGaze(Offset(x.toFloat(), y.toFloat()), centre)
                assertTrue(kotlin.math.abs(gaze.x) <= 3.8001f)
                assertTrue(kotlin.math.abs(gaze.y) <= 2.8001f)
            }
        }
    }

    @Test
    fun softensTheGazeNearTheMascot() {
        val centre = Offset(100f, 100f)
        val nearby = puffGaze(Offset(110f, 100f), centre)
        val distant = puffGaze(Offset(400f, 100f), centre)
        assertTrue(nearby.x in 0f..distant.x)
        assertTrue(nearby.x < distant.x)
    }
}
