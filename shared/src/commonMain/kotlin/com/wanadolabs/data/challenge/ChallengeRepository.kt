package com.wanadolabs.data.challenge

import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor

/** What a rematch plays: newly drawn labs, or the very same labs again as a friendly replay. */
enum class RematchMode {
    /** A new draw from the same workshops, difficulty and length; ranked like the first. */
    NEW_LABS,
    /** The same sequence, explicitly unranked: no XP, and the first result stays as it was. */
    FRIENDLY_REPLAY,
}

/**
 * Challenges between learners: making one, playing its labs in order, and the results
 * (docs/SOCIAL_BACKEND.md, "Challenges"). Invitations are [ChallengeInvitationRepository]'s.
 *
 * Every operation needs a signed-in learner and fails with a [ChallengeException] for what the app
 * can tell in advance, a [com.wanadolabs.data.remote.firestore.FirestoreException] when Firestore
 * refuses, or a [com.wanadolabs.data.remote.NetworkException] when it can't be reached.
 */
interface ChallengeRepository {
    /**
     * Journey: "Challenge friends". A challenge of [length] labs (3 or 5) drawn from [scope]'s
     * workshops at [difficulty] (1 to 4), for up to [maxParticipants] learners; the creator joins
     * it at once. [kind] says whether it is ranked (places and XP) or friendly (neither).
     * [ChallengeProblem.NOT_ENOUGH_LABS] when the catalog can't fill it.
     */
    suspend fun create(
        scope: ChallengeScope,
        difficulty: Int,
        length: Int,
        maxParticipants: Int,
        kind: ChallengeKind = ChallengeKind.RANKED,
    ): Result<Challenge>

    /**
     * Journey: Lab Studio's "Challenge a friend". A friendly challenge on one community lab, at
     * [version] (the version the learner has open; the challenge keeps it even after the author
     * publishes another). [difficulty] is the author's, or null when they gave none. The rules
     * refuse a lab that is private, withdrawn or restricted.
     */
    suspend fun createCustom(
        communityLabId: String,
        version: Int,
        difficulty: Int?,
        maxParticipants: Int,
    ): Result<Challenge>

    /** Journey: the challenge screen. The challenge, or null when there is none with that id. */
    suspend fun challenge(id: String): Result<Challenge?>

    /** The learner's own attempt in [challengeId], or null when they haven't joined. */
    suspend fun myAttempt(challengeId: String): Result<Attempt?>

    /**
     * Journey: "Play" and "Continue". Starts the learner's attempt, or resumes it where they left
     * off, and returns what moves them from lab to lab.
     */
    suspend fun play(challengeId: String): Result<ChallengePlay>

    /**
     * Records the stars of the lab at [position] (0-based) of the learner's attempt. The result is
     * first kept on the device ([pendingResults]) and then sent; offline, the call fails with the
     * network problem and the result waits for [syncPending]. Results go in order: a lab after one
     * still waiting is kept behind it. The last lab finishes the attempt. Returns the attempt as
     * the server now has it.
     */
    suspend fun submitResult(
        challengeId: String,
        position: Int,
        stars: Int,
    ): Result<Attempt>

    /** Results kept on this device for [challengeId] and not yet confirmed, in order. */
    fun pendingResults(challengeId: String): List<PendingResult>

    /**
     * Sends every result kept on this device, challenge by challenge, in order. Fails with the
     * first problem met; results that could still be sent stay kept.
     */
    suspend fun syncPending(): Result<Unit>

    /** Journey: "Leave challenge". Withdraws the learner's unfinished attempt; it stays listed. */
    suspend fun withdraw(challengeId: String): Result<Attempt>

    /**
     * Journey: standings. Participants by completed labs then total stars, equal scores sharing a
     * place; unfinished attempts are listed with their progress so far. Pages of 20.
     */
    suspend fun standings(
        challengeId: String,
        after: StandingsCursor? = null,
    ): Result<StandingsPage>

    /** Journey: "My challenges". The challenges the learner joined, newest first, 20 a page. */
    suspend fun history(after: PageCursor? = null): Result<ItemPage<ChallengeEntry>>

    /**
     * Journey: "Rematch". A new challenge after [previousId], which the learner took part in, for
     * as many learners. [RematchMode.NEW_LABS] needs an official challenge to draw from again. The
     * earlier challenge is never changed. Invite the opponents with
     * [ChallengeInvitationRepository.invitePreviousOpponent].
     */
    suspend fun rematch(previousId: String, mode: RematchMode): Result<Challenge>

    /** Journey: "Cancel challenge". The creator cancels it while nobody has finished. */
    suspend fun cancel(challengeId: String): Result<Challenge>
}
