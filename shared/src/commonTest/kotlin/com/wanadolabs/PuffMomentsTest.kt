package com.wanadolabs

import com.wanadolabs.ui.mascot.PuffMomentGate
import com.wanadolabs.ui.mascot.puffBalanceFrame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PuffMomentsTest {
    @Test
    fun onlyOneMomentCanOwnTheSessionAndCooldownSurvivesCancellation() {
        val gate = PuffMomentGate()
        val first = Any()
        val second = Any()
        assertTrue(gate.claim(first, 1_000L, 60_000L))
        assertFalse(gate.claim(second, 2_000L, 60_000L))
        gate.release(second)
        assertFalse(gate.claim(second, 65_000L, 60_000L))
        gate.release(first)
        assertEquals(59_000L, gate.waitMillis(2_000L))
        assertFalse(gate.claim(second, 60_999L, 60_000L))
        assertTrue(gate.claim(second, 61_000L, 60_000L))
    }

    @Test
    fun theMarkerOnlyTurnsWhilePuffIsInTheFinalJump() {
        for (index in 0..1000) {
            val frame = puffBalanceFrame(index / 1000f)
            if (frame.markerTurn > 0f && frame.markerTurn < 360f) {
                assertTrue(frame.rise > 0f)
            }
            assertTrue(frame.opacity in 0f..1f)
            assertTrue(frame.markerTurn in 0f..360f)
            assertTrue(frame.rise in -1f..1f)
            assertTrue(frame.squash in 0f..1f)
        }
        assertEquals(0f, puffBalanceFrame(-1f).opacity)
        assertEquals(0f, puffBalanceFrame(1f).opacity)
        assertEquals(360f, puffBalanceFrame(1f).markerTurn)
        assertTrue(puffBalanceFrame(.79f).cheer)
    }
}
