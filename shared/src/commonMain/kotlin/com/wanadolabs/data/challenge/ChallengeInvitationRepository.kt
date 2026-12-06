package com.wanadolabs.data.challenge

import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor

/**
 * Invitations to challenges: links anyone holding them may use, and direct invitations to the
 * learners the rules allow (docs/SOCIAL_BACKEND.md, "Invitations"). There is no other way into a
 * challenge, no directory and no matchmaking.
 *
 * Failures: an [com.wanadolabs.data.invitation.InvitationException] when an invitation can't be
 * used (invalid, expired, revoked, used up, for someone else, its challenge closed, signed out), a
 * [ChallengeException] for what the inviter can't do, and the Firestore and network failures every
 * repository has.
 */
interface ChallengeInvitationRepository {
    /**
     * Journey: "Share challenge". The creator makes a link for up to [maxUses] people (1 to the
     * places left); its id is the token in `/c/{token}`. Links count against a daily limit.
     */
    suspend fun createLink(challengeId: String, maxUses: Int): Result<ChallengeInvitation>

    /**
     * Journey: challenging a league co-member. A direct invitation to [recipientId], who shares
     * [leagueId] with the creator. Refused with [ChallengeProblem.RECIPIENT_UNAVAILABLE] when the
     * rules refuse it (not co-members, or the recipient blocked the creator: never said which).
     */
    suspend fun inviteLeagueMember(
        challengeId: String,
        leagueId: String,
        recipientId: String,
    ): Result<ChallengeInvitation>

    /**
     * Journey: "Rematch". A direct invitation to [recipientId], who took part in the challenge this
     * one is a rematch of, unless they turned rematch invitations off or blocked the creator
     * ([ChallengeProblem.RECIPIENT_UNAVAILABLE]).
     */
    suspend fun invitePreviousOpponent(
        challengeId: String,
        recipientId: String,
    ): Result<ChallengeInvitation>

    /**
     * Journey: opening `/c/{token}`, signed in or not. The link's invitation with its preview;
     * fails with INVALID, EXPIRED, REVOKED or USED_UP when it can't be used.
     */
    suspend fun preview(token: String): Result<ChallengeInvitation>

    /**
     * Journey: an invitation in the activity feed. The direct invitation to the signed-in learner
     * for [challengeId], whatever its state, or null when there is none.
     */
    suspend fun directInvitation(challengeId: String): Result<ChallengeInvitation?>

    /**
     * Journey: "Join". Uses the invitation [id] and joins its challenge in one commit. Accepting
     * again, or after joining another way, returns the attempt already there.
     */
    suspend fun accept(id: String): Result<Attempt>

    /** Journey: "Not now". The recipient declines a direct invitation; it can still be accepted. */
    suspend fun decline(id: String): Result<ChallengeInvitation>

    /** Journey: the creator withdraws an invitation; nobody can join with it after. */
    suspend fun revoke(id: String): Result<ChallengeInvitation>

    /** Direct invitations waiting for the signed-in learner, newest first, 20 a page. */
    suspend fun pending(after: PageCursor? = null): Result<ItemPage<ChallengeInvitation>>

    /** The invitations the signed-in learner made for [challengeId], newest first, 20 a page. */
    suspend fun sent(
        challengeId: String,
        after: PageCursor? = null,
    ): Result<ItemPage<ChallengeInvitation>>
}
