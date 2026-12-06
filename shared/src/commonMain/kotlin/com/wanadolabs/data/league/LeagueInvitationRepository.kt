package com.wanadolabs.data.league

import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor

/**
 * Invitations into private leagues: links anyone holding them may use (`/l/{token}`), and direct
 * invitations to a learner the owner has played a challenge with. Only a league's owner invites.
 *
 * Using an invitation fails with an [com.wanadolabs.data.invitation.InvitationException]; making or
 * managing one with a [LeagueException]; either may also fail with a database or network failure,
 * as in [LeagueRepository].
 */
interface LeagueInvitationRepository {
    /**
     * "Invite with a link": a new link for up to [maxUses] people (1 to the league's member limit
     * less one). Share its [LeagueInvitation.id], the token. Fails with [LeagueProblem.NOT_OWNER],
     * [LeagueProblem.FULL] or [LeagueProblem.INVITE_LIMIT].
     */
    suspend fun createLink(leagueId: String, maxUses: Int): Result<LeagueInvitation>

    /**
     * "Invite a previous opponent": a direct invitation for [recipientId], whom the owner played in
     * the challenge [challengeId]. The recipient sees it in [received]. Inviting someone already
     * invited returns that invitation; someone who declined can't be invited to this league again.
     * Fails with [LeagueProblem.CANNOT_INVITE], [LeagueProblem.ALREADY_MEMBER], or as [createLink].
     */
    suspend fun invite(
        leagueId: String,
        recipientId: String,
        challengeId: String,
    ): Result<LeagueInvitation>

    /**
     * The invitation behind a link's [token], also when signed out, so the invitation screen shows
     * where it leads before sign-in. [com.wanadolabs.data.invitation.InvitationProblem.INVALID]
     * when there is none.
     */
    suspend fun preview(token: String): Result<LeagueInvitation>

    /**
     * "Join": uses the invitation [invitationId] (a link's token or a direct invitation's id) and
     * returns the league joined. Joining is one atomic commit, and accepting again once a member
     * returns the league without joining twice.
     */
    suspend fun accept(invitationId: String): Result<League>

    /** The recipient turns a direct invitation down; the league can't invite them again. */
    suspend fun decline(invitationId: String): Result<Unit>

    /** The owner withdraws an invitation they made; it lets nobody else in. */
    suspend fun revoke(invitationId: String): Result<Unit>

    /**
     * Direct invitations waiting for the learner's answer, newest first; expired ones are left out.
     */
    suspend fun received(after: PageCursor? = null): Result<ItemPage<LeagueInvitation>>

    /**
     * The owner's invitations into the league that still work, newest first, to share or revoke.
     */
    suspend fun sent(
        leagueId: String,
        after: PageCursor? = null,
    ): Result<ItemPage<LeagueInvitation>>
}
