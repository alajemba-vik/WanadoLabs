package com.wanadolabs.data.challenge

import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The attempt challenges and league rounds share (docs/SOCIAL_BACKEND.md, "Shared attempt shape"):
 * the rules check both with the same isAttemptJoin and isAttemptStep, so both areas store and step
 * it with these types.
 */

/** Where an attempt is, as stored. The rules allow only the steps [AttemptStep] describes. */
@Serializable
enum class AttemptState {
    /** Joined (or entered the round), no lab started yet. */
    @SerialName("joined") JOINED,
    @SerialName("playing") PLAYING,
    @SerialName("finished") FINISHED,
    @SerialName("withdrawn") WITHDRAWN,
}

/**
 * challenges/{challengeId}/attempts/{uid} or leagues/{leagueId}/rounds/{roundId}/attempts/{uid}:
 * participation, attempt and results in one. [invitation] is the challenge invitation a learner
 * joined with; rounds have none.
 */
@Serializable
internal data class AttemptDocument(
    val uid: String,
    val state: AttemptState,
    val stars: List<Int> = emptyList(),
    val totalStars: Int = 0,
    val completedLabs: Int = 0,
    val joinedAt: Instant? = null,
    val startedAt: Instant? = null,
    val finishedAt: Instant? = null,
    val invitation: String? = null,
)

/** The fields one lab's result changes in an attempt (written with SetMode.MERGE). */
@Serializable
internal data class AttemptResult(
    val stars: List<Int>,
    val totalStars: Int,
    val completedLabs: Int,
    val state: AttemptState,
)

/**
 * One lab's result for an attempt: [stars] for the lab at [position] in the sequence. The step the
 * rules' `isAttemptStep` checks: results arrive in order, one at a time, and the last lab finishes
 * the attempt.
 */
internal class AttemptStep(val position: Int, val stars: Int) {
    /** Whether [attempt] holds this result already: an earlier send went through. */
    fun isRecordedIn(attempt: AttemptDocument): Boolean = attempt.stars.getOrNull(position) == stars

    /** Whether this is the result [attempt] takes next. */
    fun follows(attempt: AttemptDocument): Boolean =
        attempt.state == AttemptState.PLAYING && attempt.stars.size == position

    /** [attempt] with this result added, in a sequence of [labCount] labs. */
    fun applyTo(attempt: AttemptDocument, labCount: Int): AttemptResult {
        val played = attempt.stars + stars
        return AttemptResult(
            stars = played,
            totalStars = attempt.totalStars + stars,
            completedLabs = played.size,
            state = if (played.size == labCount) AttemptState.FINISHED else AttemptState.PLAYING,
        )
    }
}
