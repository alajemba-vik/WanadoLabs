package com.wanadolabs.progression

import com.wanadolabs.data.progression.LabKind
import com.wanadolabs.data.progression.LearnerDay
import com.wanadolabs.data.progression.PendingCompletion
import com.wanadolabs.data.progression.Streak
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** The learner's day, the streak's arithmetic and the day offset's rules. */
class LearnerDayTest {
    @Test
    fun theDayIsCountedAtTheLearnersOffset() {
        val lateEvening = Instant.parse("2026-12-06T23:30:00Z")
        val utcDay = LearnerDay.of(lateEvening, 0.minutes)
        assertEquals(utcDay + 1, LearnerDay.of(lateEvening, 1.hours))
        assertEquals(utcDay, LearnerDay.of(lateEvening, (-5).hours))
    }

    @Test
    fun deviceOffsetsBecomeWholeStepsWithinBounds() {
        assertEquals(330.minutes, LearnerDay.offsetFor(5.hours + 31.minutes))
        assertEquals((-12).hours, LearnerDay.offsetFor((-13).hours))
        assertEquals(14.hours, LearnerDay.offsetFor(15.hours))
    }

    @Test
    fun theOffsetFollowsDaylightSavingButNeverGainsADay() {
        val noon = Instant.parse("2026-12-06T12:00:00Z")
        val movedLongAgo = noon - 8.days
        assertTrue(LearnerDay.canMoveOffset(1.hours, movedLongAgo, 2.hours, noon))
        // Too soon after the last move.
        assertFalse(LearnerDay.canMoveOffset(1.hours, noon - 6.days, 2.hours, noon))
        // A jump that would start tomorrow now.
        assertFalse(LearnerDay.canMoveOffset(1.hours, movedLongAgo, 13.hours, noon))
        assertFalse(LearnerDay.canMoveOffset(1.hours, movedLongAgo, 1.hours, noon))
    }

    @Test
    fun theStreakRisesOnceADayAndKeepsTheLongest() {
        var streak = Streak()
        streak = streak.countedOn(100)
        assertEquals(Streak(1, 1, 100), streak)
        assertTrue(streak.counts(100))
        streak = streak.countedOn(101).countedOn(102)
        assertEquals(Streak(3, 3, 102), streak)
        // A missed day starts again at 1 and keeps the longest.
        streak = streak.countedOn(104)
        assertEquals(Streak(1, 3, 104), streak)
        assertEquals(1, streak.shownOn(105))
        assertEquals(0, streak.shownOn(106))
    }

    @Test
    fun aLabFinishedAgainKeepsItsBestStarsAndLatestTime() {
        val first =
            PendingCompletion(LabKind.OFFICIAL, "electronics/p1/01", 1, 3, Instant.DISTANT_PAST)
        val later = first.copy(version = 2, stars = 1, completedAt = Instant.DISTANT_FUTURE)
        assertEquals(later.copy(stars = 3), first.mergedWith(later))
    }
}
