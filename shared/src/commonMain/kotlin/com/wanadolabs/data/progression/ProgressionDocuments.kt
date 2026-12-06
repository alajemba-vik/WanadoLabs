package com.wanadolabs.data.progression

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/*
 * The progression documents as Firestore stores them (docs/SOCIAL_BACKEND.md, section 4). Internal
 * to the data layer: screens see Progression, Streak and PendingCompletion instead. Server-set
 * timestamps are null when written and filled by a FieldTransform.ServerTime.
 */

/** progress/{uid}: the learner's day offset and streak. */
@Serializable
internal data class ProgressDocument(
    val utcOffsetMinutes: Int,
    val offsetChangedAt: Instant? = null,
    val streak: StreakDocument = StreakDocument(),
) {
    val offset
        get() = utcOffsetMinutes.minutes

    fun toStreak() = Streak(streak.current, streak.longest, streak.lastDay)
}

@Serializable
internal data class StreakDocument(
    val current: Int = 0,
    val longest: Int = 0,
    val lastDay: Long = 0,
)

internal fun Streak.toDocument() = StreakDocument(current, longest, lastDay)

/** The part of progress/{uid} a newly counted day changes. */
@Serializable internal data class StreakChange(val streak: StreakDocument)

/** The part of progress/{uid} a new offset changes; the time is set by the server. */
@Serializable
internal data class OffsetChange(val utcOffsetMinutes: Int, val offsetChangedAt: Instant? = null)

/** progress/{uid}/days/{day}: the learner was active on that day. */
@Serializable internal data class DayDocument(val createdAt: Instant? = null)

/** progress/{uid}/labs/{labKey}: the best stars in one lab. [kind] is a [LabKind.id]. */
@Serializable
internal data class LabStarsDocument(
    val labId: String,
    val version: Int,
    val stars: Int,
    val kind: String,
    val firstCompletedAt: Instant? = null,
    val lastCompletedAt: Instant? = null,
)

/** The part of a lab's stars document a later completion changes. */
@Serializable internal data class LabReplay(val stars: Int, val version: Int)

/** progress/{uid}/rewards/{rewardId}: one entry of the reward ledger. [source] is its id. */
@Serializable
internal data class RewardDocument(
    val source: String,
    val entityId: String,
    val xp: Int,
    val createdAt: Instant? = null,
)

/** The part of profiles/{uid} a reward changes, besides adding to `xp`. */
@Serializable internal data class RewardMark(val lastRewardId: String)
