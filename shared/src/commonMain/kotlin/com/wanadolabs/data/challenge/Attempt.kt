package com.wanadolabs.data.challenge

import com.wanadolabs.data.remote.firestore.PageCursor
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Where an attempt is, as stored. The rules allow only the steps [Attempt] describes. */
@Serializable
enum class AttemptState {
    @SerialName("joined") JOINED,
    @SerialName("playing") PLAYING,
    @SerialName("finished") FINISHED,
    @SerialName("withdrawn") WITHDRAWN,
}

/**
 * A participant's state as screens show it ([Attempt.participantState]). Invited, accepted and
 * declined are the states of a direct invitation ([ChallengeInvitation.state]): a learner has an
 * attempt only once they accept.
 */
enum class ParticipantState {
    NOT_STARTED,
    IN_PROGRESS,
    FINISHED,
    WITHDRAWN,
    /** The challenge's time ran out before they finished. */
    EXPIRED,
}

/**
 * One learner's participation in a challenge, which is also their one ranked attempt: joined, then
 * playing, then one result per lab in order until the last finishes it; or withdrawn before that.
 * Practice replays of the same labs are ordinary lab runs and never change it.
 *
 * Results are reported by the learner's own app; the rules bound them (1 to 3 stars, in order, once
 * each) but can't verify them (docs/SOCIAL_BACKEND.md, "What the rules can't prove"). [startedAt]
 * and [finishedAt] are server times kept for the record. They are not active playing time, which
 * the app can't measure fairly, so standings never use them.
 */
data class Attempt(
    val challengeId: String,
    val uid: String,
    val state: AttemptState,
    /** Stars for each lab played, in sequence order. */
    val stars: List<Int>,
    val joinedAt: Instant,
    val startedAt: Instant?,
    val finishedAt: Instant?,
    /** The invitation used to join; null for the creator. */
    val invitationId: String?,
) {
    val completedLabs: Int
        get() = stars.size

    val totalStars: Int
        get() = stars.sum()

    val score: ChallengeScore
        get() = ChallengeScore(completedLabs, totalStars)

    /** The state at [now] in [challenge]. */
    fun participantState(challenge: Challenge, now: Instant): ParticipantState =
        when (state) {
            AttemptState.FINISHED -> ParticipantState.FINISHED
            AttemptState.WITHDRAWN -> ParticipantState.WITHDRAWN
            else ->
                when {
                    now >= challenge.expiresAt -> ParticipantState.EXPIRED
                    state == AttemptState.JOINED -> ParticipantState.NOT_STARTED
                    else -> ParticipantState.IN_PROGRESS
                }
        }
}

/**
 * A lab result played on this device and not yet confirmed by the server: never shown as final.
 * Kept until it is sent, in order (see [ChallengeRepository.submitResult]).
 */
@Serializable data class PendingResult(val challengeId: String, val position: Int, val stars: Int)

/** One row of the standings: [place] is shared by equal scores (1, 1, 3). */
data class Standing(val place: Int, val attempt: Attempt)

/**
 * Where the next page of standings starts. It carries the last row's score and place, so places
 * continue across pages and a tie that spans two pages keeps one place.
 */
class StandingsCursor
internal constructor(
    internal val page: PageCursor,
    internal val lastScore: ChallengeScore,
    internal val lastPlace: Int,
    /** Rows on the pages before. */
    internal val count: Int,
)

data class StandingsPage(val standings: List<Standing>, val next: StandingsCursor?)

/** A challenge in the learner's history, with their own attempt in it. */
data class ChallengeEntry(val challenge: Challenge, val attempt: Attempt)

/** One page of a list; [next] is null on the last page. */
data class ChallengePage<T>(val items: List<T>, val next: PageCursor?)
