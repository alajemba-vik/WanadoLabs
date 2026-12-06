package com.wanadolabs.data.progression

import kotlin.math.roundToLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The learner's calendar day, as the streak counts it. Security rules know no time zones, so each
 * learner keeps a fixed UTC offset (stored in progress/{uid}), set from the device at identity
 * setup. A day is the whole days since 1970 at that offset; the rules work it out from
 * `request.time` with `dayOf()`, so the device clock never decides it.
 *
 * The offset may move at most once every [OFFSET_CHANGE_INTERVAL], and only to one that gives the
 * same day at that moment: following daylight saving works, jumping time zones to gain a day
 * doesn't. The numbers are mirrored by the `progressOffset…()` constants in the rules.
 */
object LearnerDay {
    val MIN_OFFSET = (-12).hours
    val MAX_OFFSET = 14.hours
    /** Every real time zone's offset is a multiple of this. */
    val OFFSET_STEP = 15.minutes
    val OFFSET_CHANGE_INTERVAL = 7.days

    /** The day [time] falls on for a learner whose clock is [offset] ahead of UTC. */
    fun of(time: Instant, offset: Duration): Long =
        (time.toEpochMilliseconds().milliseconds + offset).inWholeDays

    /**
     * The offset a learner keeps when their device is [device] ahead of UTC: whole steps, bounded.
     */
    fun offsetFor(device: Duration): Duration {
        val steps = (device / OFFSET_STEP).roundToLong()
        return (OFFSET_STEP * steps.toDouble()).coerceIn(MIN_OFFSET, MAX_OFFSET)
    }

    /**
     * Whether a learner whose offset is [stored], last moved at [movedAt], may move it to [wanted]
     * at [now]: the interval has passed and the day stays the same.
     */
    fun canMoveOffset(
        stored: Duration,
        movedAt: Instant?,
        wanted: Duration,
        now: Instant,
    ): Boolean =
        wanted != stored &&
            movedAt != null &&
            now >= movedAt + OFFSET_CHANGE_INTERVAL &&
            of(now, wanted) == of(now, stored)
}

/**
 * Days in a row with a qualifying completion. [lastDay] is the [LearnerDay] of the latest one (0
 * before the first). It moves only in the commit that records a new day, so at most once a day.
 */
data class Streak(val current: Int = 0, val longest: Int = 0, val lastDay: Long = 0) {
    /** The streak to show on [today]: [current] while it is still alive, else 0. */
    fun shownOn(today: Long): Int = if (lastDay >= today - 1) current else 0

    /** Whether [day] is already counted. */
    fun counts(day: Long): Boolean = lastDay == day

    /** The streak once [today] is counted (the rules check the same arithmetic). */
    fun countedOn(today: Long): Streak {
        val next = if (lastDay == today - 1) current + 1 else 1
        return Streak(next, maxOf(longest, next), today)
    }
}

/** How far ahead of UTC the device's clock is right now (daylight saving included). */
expect fun deviceUtcOffset(): Duration
