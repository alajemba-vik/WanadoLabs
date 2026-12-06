package com.wanadolabs.data.challenge

import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Whether a challenge counts. Stored by its serial name; the rules know these values.
 * - [RANKED]: drawn from the official labs; finishing it earns XP.
 * - [FRIENDLY]: unranked, no XP: a community lab, or an explicit replay of an earlier challenge.
 */
@Serializable
enum class ChallengeKind {
    @SerialName("ranked") RANKED,
    @SerialName("friendly") FRIENDLY,
}

/**
 * The template a challenge is presented with: its title, mission and descriptions are string
 * resources (ChallengeWords.kt), filled with the challenge's own numbers. Stored by its serial
 * name, never as words.
 */
@Serializable
enum class ChallengeTheme {
    /** Electronics labs. */
    @SerialName("circuit-sprint") CIRCUIT_SPRINT,
    /** PC Hardware labs. */
    @SerialName("operation-overheat") OPERATION_OVERHEAT,
    /** Labs from both workshops. */
    @SerialName("science-gauntlet") SCIENCE_GAUNTLET,
    /** One lab from the community library. */
    @SerialName("custom") CUSTOM;

    companion object {
        /** The theme of a challenge drawn from [scope]; the rules check the same pairing. */
        fun of(scope: ChallengeScope): ChallengeTheme =
            when (scope) {
                ChallengeScope.ELECTRONICS -> CIRCUIT_SPRINT
                ChallengeScope.HARDWARE -> OPERATION_OVERHEAT
                ChallengeScope.MIXED -> SCIENCE_GAUNTLET
                ChallengeScope.CUSTOM -> CUSTOM
            }
    }
}

/** What the creator decided about a challenge; everything else about its state is derived. */
@Serializable
enum class ChallengeStatus {
    @SerialName("open") OPEN,
    @SerialName("cancelled") CANCELLED,
}

/** A challenge's state as screens show it, worked out by [Challenge.state]. */
enum class ChallengeState {
    /** Only the creator has joined so far. */
    AWAITING_PARTICIPANTS,
    /** Others have joined and results are still coming in. */
    ACTIVE,
    /**
     * Everyone who joined finished or left, and either every place is taken or the time is up: the
     * standings are final.
     */
    COMPLETED,
    /** The time ran out before everyone finished; the standings stay as they were. */
    EXPIRED,
    CANCELLED,
}

/**
 * A challenge: the same labs, in the same order and with the same starting variants, for every
 * participant ([sequence], fixed for good when it is made).
 *
 * The scoring policy is the same for every challenge and never changes once it begins: completed
 * labs, then total stars ([ChallengeScore]). Challenges are private: only those holding an
 * invitation reach one.
 */
data class Challenge(
    val id: String,
    val creatorId: String,
    val kind: ChallengeKind,
    val theme: ChallengeTheme,
    val sequence: ChallengeSequence,
    /** 2 to [ChallengePolicy.MAX_PARTICIPANTS], the creator included. */
    val maxParticipants: Int,
    val participantCount: Int,
    val finishedCount: Int,
    val withdrawnCount: Int,
    val status: ChallengeStatus,
    /** The server's time when it was made. */
    val createdAt: Instant,
    /** The earlier challenge this one is a rematch of, if any. */
    val rematchOf: String?,
) {
    val expiresAt: Instant
        get() = createdAt + ChallengePolicy.LIFETIME

    val labCount: Int
        get() = sequence.labs.size

    /**
     * The difficulty, 1 to [ChallengeSequence.MAX_DIFFICULTY]; null for a community lab whose
     * author gave none (stored as 0, never invented).
     */
    val difficulty: Int?
        get() = sequence.difficulty.takeIf { it > 0 }

    val isFull: Boolean
        get() = participantCount >= maxParticipants

    /** Whether the challenge still takes joins and results at [now]. */
    fun isLive(now: Instant): Boolean = closedProblem(now) == null

    /**
     * The state at [now]. The device clock only decides what is shown: the rules use the server's
     * time for what may be written.
     */
    fun state(now: Instant): ChallengeState {
        val everyoneDone = finishedCount + withdrawnCount >= participantCount
        val expired = now >= expiresAt
        return when {
            status == ChallengeStatus.CANCELLED -> ChallengeState.CANCELLED
            everyoneDone && (isFull || expired) -> ChallengeState.COMPLETED
            expired -> ChallengeState.EXPIRED
            participantCount <= 1 -> ChallengeState.AWAITING_PARTICIPANTS
            else -> ChallengeState.ACTIVE
        }
    }

    /** The problem that stops joining or playing at [now], or null when nothing does. */
    internal fun closedProblem(now: Instant): ChallengeProblem? =
        when {
            status == ChallengeStatus.CANCELLED -> ChallengeProblem.CANCELLED
            now >= expiresAt -> ChallengeProblem.EXPIRED
            else -> null
        }
}
