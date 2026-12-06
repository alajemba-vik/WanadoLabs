package com.wanadolabs.data.league

import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.RateLimits
import com.wanadolabs.data.remote.firestore.RateWindow
import com.wanadolabs.data.repository.AuthRepository
import kotlin.time.Instant

/* What the league repositories share: who is asking, membership reads and rate limits. */

/** The rate-limited league actions, by the names the rules count them under. */
internal object LeagueActions {
    /** Starting a league: `withinRateLimit('league', …)`. */
    const val CREATE = "league"

    /** Making an invitation: `withinRateLimit('leagueInvite', …)`. */
    const val INVITE = "leagueInvite"
}

/** The signed-in learner's uid. */
internal fun AuthRepository.leagueUid(): String =
    account?.uid ?: throw LeagueException(LeagueProblem.SIGN_IN_FIRST)

/**
 * Runs a read only members may make. The rules refuse anyone else, and that refusal is worded as
 * [LeagueProblem.NOT_A_MEMBER].
 */
internal inline fun <T> asMember(read: () -> T): T =
    try {
        read()
    } catch (refused: FirestoreException) {
        if (refused.problem == FirestoreProblem.PERMISSION_DENIED)
            throw LeagueException(LeagueProblem.NOT_A_MEMBER)
        throw refused
    }

/** The league, read as one of its members. */
internal suspend fun FirestoreClient.leagueOf(leagueId: String): FirestoreDocument<LeagueDocument> =
    asMember { get<LeagueDocument>(LeaguePaths.league(leagueId)) }
        ?: throw LeagueException(LeagueProblem.NOT_A_MEMBER)

/** [uid]'s membership of the league, or null; anyone may read their own. */
internal suspend fun FirestoreClient.membershipOf(
    leagueId: String,
    uid: String,
): FirestoreDocument<MemberDocument>? = get<MemberDocument>(LeaguePaths.member(leagueId, uid))

/**
 * The write that counts one more [action] for [uid] in its rate window, or [LeagueException] with
 * [problem] when the window has no room left (the rules would refuse the commit).
 */
internal suspend fun FirestoreClient.countAction(
    uid: String,
    action: String,
    max: Int,
    now: Instant,
    problem: LeagueProblem,
): DocumentWrite {
    val window = get<RateWindow>(RateLimits.path(uid, action))
    if (RateLimits.isSpent(window, now, max)) throw LeagueException(problem)
    return RateLimits.countOne(uid, action, window, now)
}

/**
 * Commits [writes]. When the commit fails but [applied] finds its effect already in place (an
 * earlier try went through and only its answer was lost), that counts as done; otherwise the
 * failure stands. Deterministic ids and preconditions make the retry itself fail rather than apply
 * twice.
 */
internal suspend fun FirestoreClient.commitUnlessApplied(
    writes: List<DocumentWrite>,
    applied: suspend () -> Boolean,
) {
    try {
        commit(writes)
    } catch (refused: FirestoreException) {
        if (!applied()) throw refused
    }
}
