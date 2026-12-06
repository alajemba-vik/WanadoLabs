package com.wanadolabs.data.progression

import kotlin.time.Instant
import kotlinx.serialization.Serializable

/**
 * The signed-in learner's progression as the server confirms it, plus what is still waiting on the
 * device. [officialStars] holds official labs only, by lab id, so community labs never inflate the
 * workshops' progress or their maximum. [pendingXp] is XP for completions not yet confirmed:
 * screens show it as pending, never as earned.
 */
data class Progression(
    val xp: Int,
    val streak: Int,
    val longestStreak: Int,
    val officialStars: Map<String, Int>,
    val pendingXp: Int,
    /**
     * A rank reached since the learner was last told ([ProgressionRepository.acknowledgeRank]), for
     * the promotion moment and its activity entry; null when there is none.
     */
    val newRank: Rank?,
) {
    val level: Int
        get() = LevelPolicy.levelOf(xp)

    val rank: Rank
        get() = Rank.of(xp)

    /** XP gained since the current level began. */
    val xpIntoLevel: Int
        get() = xp - LevelPolicy.xpFor(level)

    /** XP the current level spans, from its start to the next level. */
    val levelSpan: Int
        get() = LevelPolicy.xpFor(level + 1) - LevelPolicy.xpFor(level)
}

/**
 * A finished lab not yet confirmed by the server, kept on the device until it is. [completedAt] is
 * when it was finished (by the device clock), so a completion sent later doesn't count today in the
 * streak; it is null for progress made before syncing existed on this device.
 */
@Serializable
data class PendingCompletion(
    val kind: LabKind,
    val labId: String,
    val version: Int,
    val stars: Int,
    val completedAt: Instant? = null,
) {
    /** Its lab's document id under progress/{uid}/labs. */
    val labKey: String
        get() = ProgressPaths.labKey(kind, labId)

    /** The same lab finished again: the best stars, and the latest version and time. */
    fun mergedWith(later: PendingCompletion): PendingCompletion =
        later.copy(stars = maxOf(stars, later.stars))
}

/**
 * A reward another feature claims after its own result is confirmed. The rules recompute the XP
 * from the result itself, so a claim can't ask for more.
 */
sealed interface RewardClaim {
    /** [challengeId] was finished; it is ranked and has [labCount] labs. */
    data class Challenge(val challengeId: String, val labCount: Int) : RewardClaim

    /** [communityLabId], published by someone else, was completed for the first time. */
    data class CommunityLab(val communityLabId: String) : RewardClaim
}

/** What became of a [RewardClaim]. */
enum class RewardOutcome {
    /** The XP was added. */
    GRANTED,
    /** The reward was already paid, by an earlier call or another device. */
    ALREADY_GRANTED,
    /** Today's limit for this kind of reward is reached; the result stands, without XP. */
    DAILY_LIMIT_REACHED,
}
