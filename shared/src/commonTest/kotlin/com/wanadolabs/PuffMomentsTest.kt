package com.wanadolabs

import com.wanadolabs.ui.mascot.BALANCE_LENGTH
import com.wanadolabs.ui.mascot.PuffMomentCooldown
import com.wanadolabs.ui.mascot.puffBalanceFrame
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class PuffMomentsTest {
    @Test
    fun noMomentPlaysDuringTheCooldownAfterOne() {
        val cooldown = PuffMomentCooldown()
        assertEquals(Duration.ZERO, cooldown.remaining(1.seconds))
        assertTrue(cooldown.claim(now = 1.seconds, cooldown = 60.seconds))
        assertFalse(cooldown.claim(now = 2.seconds, cooldown = 60.seconds))
        assertEquals(59.seconds, cooldown.remaining(2.seconds))
        assertFalse(cooldown.claim(now = 60.999.seconds, cooldown = 60.seconds))
        assertTrue(cooldown.claim(now = 61.seconds, cooldown = 60.seconds))
    }

    @Test
    fun theMarkerOnlyTurnsWhilePuffIsInTheAir() {
        val step = BALANCE_LENGTH / 1000
        for (index in 0..1000) {
            val frame = puffBalanceFrame(step * index)
            if (frame.markerTurn > 0f && frame.markerTurn < 360f) assertTrue(frame.rise > 0f)
            assertTrue(frame.opacity in 0f..1f)
            assertTrue(frame.markerTurn in 0f..360f)
            assertTrue(frame.rise in -1f..1f)
            assertTrue(frame.squash in 0f..1f)
        }
    }

    @Test
    fun theMomentStartsAndEndsUnseenWithTheMarkerBackWhereItWas() {
        assertEquals(0f, puffBalanceFrame(Duration.ZERO).opacity)
        assertEquals(0f, puffBalanceFrame(BALANCE_LENGTH).opacity)
        // A full turn: the diamond looks as it did before it spun.
        assertEquals(360f, puffBalanceFrame(BALANCE_LENGTH).markerTurn)
        assertFalse(puffBalanceFrame(Duration.ZERO).cheer)
        assertTrue(puffBalanceFrame(BALANCE_LENGTH - 1.milliseconds).cheer)
    }
}
