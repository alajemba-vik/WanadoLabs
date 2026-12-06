package com.wanadolabs.data.challenge

import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.data.activity.ActivityNotice
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.progression.RewardClaim
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.social.FollowUps
import kotlin.time.Clock
import kotlinx.serialization.builtins.ListSerializer

/**
 * Lab results on their way to the server. Each result is kept on the device first (per account, in
 * [PreferencesManager]) and removed only once the server has it or can never take it, so a result
 * played offline or interrupted mid-send is neither lost nor counted twice:
 * - results go in position order, one commit each, and the rules refuse anything else;
 * - a result the server already holds (a reply lost on the way) is recognised by its position on
 *   the attempt as read again, and dropped as sent;
 * - a result that can never be taken (the challenge closed, the attempt finished or withdrawn, a
 *   gap before it) is dropped and the reason returned.
 *
 * Each confirmed result is followed up through [followUps]: the day counts in the streak, and the
 * last one pays a ranked challenge's XP and tells the other participants.
 */
internal class ChallengeResults(
    private val firestore: FirestoreClient,
    private val prefs: PreferencesManager,
    private val followUps: FollowUps,
    private val clock: Clock,
) {
    /** [uid]'s results for [challengeId] not yet confirmed, in order. */
    fun pending(uid: String, challengeId: String): List<PendingResult> =
        stored(uid).filter { it.challengeId == challengeId }.sortedBy { it.position }

    /** Keeps [result] behind any still waiting for the same challenge, then sends them all. */
    suspend fun submit(uid: String, result: PendingResult): Attempt {
        require(result.stars in 1..LabRunner.MAX_STARS) {
            "A finished lab earns 1 to ${LabRunner.MAX_STARS} stars"
        }
        val waiting = pending(uid, result.challengeId)
        val last = waiting.lastOrNull()?.position
        when {
            // Kept already: the first result played for a lab is the one that counts.
            waiting.any { it.position == result.position } -> Unit
            last != null && result.position != last + 1 ->
                throw ChallengeException(ChallengeProblem.OUT_OF_ORDER)
            else -> store(uid, stored(uid) + result)
        }
        return send(uid, result.challengeId)
    }

    /**
     * Sends every kept result, challenge by challenge, and throws the first refusal after trying
     * them all. Being offline stops it at once: nothing else could be sent either.
     */
    suspend fun sendAll(uid: String) {
        var failure: Exception? = null
        for (challengeId in stored(uid).map { it.challengeId }.distinct()) {
            try {
                send(uid, challengeId)
            } catch (problem: ChallengeException) {
                failure = failure ?: problem
            } catch (problem: FirestoreException) {
                failure = failure ?: problem
            }
        }
        failure?.let { throw it }
    }

    /** Sends [uid]'s kept results for [challengeId] in order; returns the attempt as it now is. */
    suspend fun send(uid: String, challengeId: String): Attempt {
        val attemptPath = ChallengePaths.attempt(challengeId, uid)
        val challenge = firestore.requireChallenge(challengeId)
        var attempt =
            firestore.get<AttemptDocument>(attemptPath)
                ?: run {
                    forget(uid, pending(uid, challengeId))
                    throw ChallengeException(ChallengeProblem.NOT_PARTICIPANT)
                }
        for (result in pending(uid, challengeId)) attempt = sendOne(uid, challenge, attempt, result)
        // Read once more for the times only the server knows (started, finished).
        return (firestore.get<AttemptDocument>(attemptPath) ?: attempt).toAttempt(challengeId)
    }

    /** Sends one [result] on [attempt]; returns the attempt as it is after it. */
    private suspend fun sendOne(
        uid: String,
        challenge: Challenge,
        attempt: FirestoreDocument<AttemptDocument>,
        result: PendingResult,
    ): FirestoreDocument<AttemptDocument> {
        val played = attempt.data.stars.size
        if (result.position < played) {
            forget(uid, listOf(result))
            return attempt
        }
        refusal(challenge, attempt.data, result)?.let {
            forget(uid, listOf(result))
            throw ChallengeException(it)
        }
        val playing =
            if (attempt.data.state == AttemptState.JOINED) {
                firestore.commit(ChallengeWrites.start(challenge.id, uid))
                attempt.copy(data = attempt.data.copy(state = AttemptState.PLAYING))
            } else attempt
        try {
            firestore.commit(ChallengeWrites.result(challenge, playing, result.stars))
        } catch (refused: FirestoreException) {
            // An earlier send may have reached the server with its reply lost.
            val now = firestore.get<AttemptDocument>(attempt.path)
            if (now == null || now.data.stars.size <= result.position) throw refused
            forget(uid, listOf(result))
            followUp(uid, challenge, now.data)
            return now
        }
        forget(uid, listOf(result))
        val sent = playing.copy(data = playing.data.withResult(result.stars, challenge.labCount))
        followUp(uid, challenge, sent.data)
        return sent
    }

    /**
     * After a result the server holds, leaving [attempt]: counts the day and, when it finished the
     * attempt, pays a ranked challenge's XP and tells the other participants. Each is idempotent,
     * so a result recognised again after a lost reply is safely followed up again.
     */
    private suspend fun followUp(uid: String, challenge: Challenge, attempt: AttemptDocument) {
        val finished = attempt.state == AttemptState.FINISHED
        val ranked = challenge.kind == ChallengeKind.RANKED
        followUps.labPlayed(
            RewardClaim.Challenge(challenge.id, challenge.labCount).takeIf { finished && ranked }
        )
        if (!finished) return
        // At most ChallengePolicy.MAX_PARTICIPANTS attempts, so one page holds them all.
        val query =
            FirestoreQuery(ChallengePaths.ATTEMPTS, parent = ChallengePaths.challenge(challenge.id))
        val others =
            firestore.query<AttemptDocument>(query).items.map { it.id }.filter { it != uid }
        followUps.notify(others.map { ActivityNotice.challengeCompleted(it, challenge.id) })
    }

    /** Why [result] can never be taken on [attempt], or null when it can be sent now. */
    private fun refusal(
        challenge: Challenge,
        attempt: AttemptDocument,
        result: PendingResult,
    ): ChallengeProblem? =
        when {
            attempt.state == AttemptState.FINISHED -> ChallengeProblem.ALREADY_FINISHED
            attempt.state == AttemptState.WITHDRAWN -> ChallengeProblem.WITHDRAWN
            result.position != attempt.stars.size || result.position >= challenge.labCount ->
                ChallengeProblem.OUT_OF_ORDER
            else -> challenge.closedProblem(clock.now())
        }

    private fun key(uid: String) = "$PENDING_KEY_PREFIX$uid"

    private fun stored(uid: String): List<PendingResult> =
        prefs.getString(key(uid))?.let { NetworkJson.decodeFromString(serializer, it) }
            ?: emptyList()

    private fun store(uid: String, results: List<PendingResult>) =
        prefs.putString(key(uid), NetworkJson.encodeToString(serializer, results))

    private fun forget(uid: String, results: List<PendingResult>) =
        store(uid, stored(uid) - results.toSet())

    private companion object {
        const val PENDING_KEY_PREFIX = "challenge.pending."
        val serializer = ListSerializer(PendingResult.serializer())
    }
}
