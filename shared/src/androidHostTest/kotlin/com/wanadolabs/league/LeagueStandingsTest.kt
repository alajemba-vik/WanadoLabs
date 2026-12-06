package com.wanadolabs.league

import com.wanadolabs.data.challenge.AttemptDocument
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.challenge.AttemptStep
import com.wanadolabs.data.challenge.ChallengeScore
import com.wanadolabs.data.challenge.standingPlaces
import com.wanadolabs.data.league.standingsPage
import com.wanadolabs.data.progression.LeaguePointsPolicy
import com.wanadolabs.data.remote.firestore.PageCursor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The pure parts of leagues: places across pages, attempt steps and round points. */
class LeagueStandingsTest {
    @Test
    fun aTieAcrossTwoPagesSharesOnePlace() {
        val points = listOf(12, 9, 9, 9, 4)
        val first =
            standingsPage(points.take(2), { it }, after = null, next = PageCursor(emptyList()))
        val cursor = assertNotNull(first.next)
        val second = standingsPage(points.drop(2), { it }, after = cursor, next = null)

        assertEquals(listOf(1, 2), first.entries.map { it.place })
        assertEquals(listOf(2, 2, 5), second.entries.map { it.place })
        assertNull(second.next)
    }

    @Test
    fun placesAgreeWithTheFoundationsRankingOfOneWholeList() {
        val scores =
            listOf(
                ChallengeScore(5, 14),
                ChallengeScore(5, 12),
                ChallengeScore(5, 12),
                ChallengeScore(3, 9),
                ChallengeScore(3, 9),
            )
        val page = standingsPage(scores, { it }, after = null, next = null)
        assertEquals(standingPlaces(scores), page.entries.map { it.place })
    }

    @Test
    fun aStepIsTheNextLabAndTheLastFinishes() {
        val playing = AttemptDocument("u1", AttemptState.PLAYING, listOf(3, 2), 5, 2)
        assertTrue(AttemptStep(2, 1).follows(playing))
        assertFalse(AttemptStep(3, 1).follows(playing))
        assertFalse(AttemptStep(2, 1).follows(playing.copy(state = AttemptState.JOINED)))
        assertTrue(AttemptStep(1, 2).isRecordedIn(playing))
        assertFalse(AttemptStep(1, 3).isRecordedIn(playing))

        val last = AttemptStep(2, 1).applyTo(playing, labCount = 3)
        assertEquals(listOf(3, 2, 1), last.stars)
        assertEquals(6, last.totalStars)
        assertEquals(3, last.completedLabs)
        assertEquals(AttemptState.FINISHED, last.state)
        assertEquals(AttemptState.PLAYING, AttemptStep(2, 1).applyTo(playing, 5).state)
    }

    @Test
    fun aRoundEarnsFivePlusOnePerStar() {
        assertEquals(8, LeaguePointsPolicy.pointsFor(totalStars = 3))
        assertEquals(20, LeaguePointsPolicy.pointsFor(totalStars = 15))
    }
}
