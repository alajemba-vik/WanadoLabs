package com.wanadolabs.data.league

import com.wanadolabs.data.activity.ActivityNotice
import com.wanadolabs.data.invitation.InvitationException
import com.wanadolabs.data.invitation.InvitationProblem
import com.wanadolabs.data.remote.firestore.Direction
import com.wanadolabs.data.remote.firestore.DocumentIds
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.Filter
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.Operator
import com.wanadolabs.data.remote.firestore.Order
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.social.FollowUps
import kotlin.time.Clock

/**
 * [LeagueInvitationRepository] on Firestore. Joining is one commit of three writes the rules check
 * together: the invitation counts one more use, the member document appears, and the league counts
 * one more member, never above its limit.
 */
class LeagueInvitationRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val followUps: FollowUps,
    private val clock: Clock = Clock.System,
) : LeagueInvitationRepository {
    override suspend fun createLink(leagueId: String, maxUses: Int): Result<LeagueInvitation> =
        networkResult {
            val uid = auth.leagueUid()
            val league = ownedOpenLeague(leagueId, uid)
            require(maxUses in 1 until league.data.memberLimit) { "No link for $maxUses people" }
            val token = DocumentIds.newToken()
            firestore.commit(
                newInvitation(token, league, uid, maxUses, recipient = null),
                countInvite(uid),
            )
            invitationAt(token)
        }

    override suspend fun invite(
        leagueId: String,
        recipientId: String,
        challengeId: String,
    ): Result<LeagueInvitation> = networkResult {
        val uid = auth.leagueUid()
        require(recipientId != uid) { "The owner is a member already" }
        val league = ownedOpenLeague(leagueId, uid)
        if (firestore.membershipOf(leagueId, recipientId) != null)
            throw LeagueException(LeagueProblem.ALREADY_MEMBER)
        val id = LeaguePaths.directInvitationId(leagueId, recipientId)
        val existing = firestore.get<InvitationDocument>(LeaguePaths.invitation(id))
        if (existing != null) {
            val earlier = existing.toInvitation()
            if (earlier.state == LeagueInvitationState.DECLINED)
                throw LeagueException(LeagueProblem.CANNOT_INVITE)
            val stillWorks =
                earlier.state == LeagueInvitationState.PENDING &&
                    earlier.inviterId == uid &&
                    clock.now() < earlier.expiresAt
            if (stillWorks) return@networkResult earlier
        }
        val recipient = Recipient(recipientId, challengeId, existing)
        try {
            firestore.commit(
                newInvitation(id, league, uid, maxUses = 1, recipient),
                countInvite(uid),
            )
        } catch (refused: FirestoreException) {
            // The checks above passed, so the rules refused the recipient: not someone the owner
            // played, or someone who doesn't take these invitations (or blocked the owner).
            if (refused.problem == FirestoreProblem.PERMISSION_DENIED)
                throw LeagueException(LeagueProblem.CANNOT_INVITE)
            throw refused
        }
        followUps.notify(listOf(ActivityNotice.leagueInvitation(recipientId, leagueId)))
        invitationAt(id)
    }

    override suspend fun preview(token: String): Result<LeagueInvitation> = networkResult {
        if (!DocumentIds.isToken(token)) throw InvitationException(InvitationProblem.INVALID)
        invitationAt(token)
    }

    override suspend fun accept(invitationId: String): Result<League> = networkResult {
        val uid = auth.account?.uid ?: throw InvitationException(InvitationProblem.SIGN_IN_FIRST)
        val invitation = invitationAt(invitationId)
        val leagueId = invitation.leagueId
        val joining = firestore.membershipOf(leagueId, uid) == null
        if (joining) {
            checkUsable(invitation, uid)
            join(invitation, uid)
        }
        val league = firestore.leagueOf(leagueId).toLeague()
        if (joining)
            followUps.notify(listOf(ActivityNotice.leagueMemberJoined(league.ownerId, leagueId)))
        league
    }

    override suspend fun decline(invitationId: String): Result<Unit> = networkResult {
        val uid = auth.leagueUid()
        val invitation = invitationAt(invitationId)
        if (invitation.recipientId != uid) throw InvitationException(InvitationProblem.NOT_FOR_YOU)
        when (invitation.state) {
            LeagueInvitationState.PENDING ->
                firestore.commit(stateWrite(invitationId, LeagueInvitationState.DECLINED))
            LeagueInvitationState.ACCEPTED -> throw InvitationException(InvitationProblem.USED_UP)
            // Declined already, or withdrawn: nothing left to turn down.
            else -> Unit
        }
    }

    override suspend fun revoke(invitationId: String): Result<Unit> = networkResult {
        val uid = auth.leagueUid()
        val invitation = invitationAt(invitationId)
        if (invitation.inviterId != uid) throw LeagueException(LeagueProblem.NOT_OWNER)
        // An invitation already answered or withdrawn has nothing left to withdraw.
        if (invitation.state in OPEN_STATES)
            firestore.commit(stateWrite(invitationId, LeagueInvitationState.REVOKED))
    }

    override suspend fun received(after: PageCursor?): Result<ItemPage<LeagueInvitation>> =
        networkResult {
            val uid = auth.leagueUid()
            liveInvitations(
                listOf(
                    Filter(InvitationDocument::recipientId.name, Operator.EQUAL, uid),
                    Filter(
                        InvitationDocument::state.name,
                        Operator.EQUAL,
                        LeagueInvitationState.PENDING.storedName(),
                    ),
                ),
                after,
            )
        }

    override suspend fun sent(
        leagueId: String,
        after: PageCursor?,
    ): Result<ItemPage<LeagueInvitation>> = networkResult {
        val uid = auth.leagueUid()
        liveInvitations(
            listOf(
                Filter(InvitationDocument::inviterId.name, Operator.EQUAL, uid),
                Filter(InvitationDocument::leagueId.name, Operator.EQUAL, leagueId),
                Filter(
                    InvitationDocument::state.name,
                    Operator.IN,
                    OPEN_STATES.map { it.storedName() },
                ),
            ),
            after,
        )
    }

    /** One page of invitations matching [filters] that have not expired, newest first. */
    private suspend fun liveInvitations(
        filters: List<Filter>,
        after: PageCursor?,
    ): ItemPage<LeagueInvitation> {
        val createdAt = InvitationDocument::createdAt.name
        val oldestLive = clock.now() - LeaguePolicy.INVITATION_TIME
        val page =
            firestore.query<InvitationDocument>(
                FirestoreQuery(
                    LeaguePaths.INVITATIONS,
                    filters = filters + Filter(createdAt, Operator.GREATER_THAN, oldestLive),
                    orderBy = listOf(Order(createdAt, Direction.DESCENDING)),
                ),
                after,
            )
        return ItemPage(page.items.map { it.toInvitation() }, page.next)
    }

    /** The league [uid] owns and may still invite into. */
    private suspend fun ownedOpenLeague(
        leagueId: String,
        uid: String,
    ): FirestoreDocument<LeagueDocument> {
        val league = firestore.leagueOf(leagueId)
        if (league.data.ownerId != uid) throw LeagueException(LeagueProblem.NOT_OWNER)
        if (league.toLeague().isFull) throw LeagueException(LeagueProblem.FULL)
        return league
    }

    /** The invitation [id]; [InvitationProblem.INVALID] when there is none the learner may see. */
    private suspend fun invitationAt(id: String): LeagueInvitation {
        val document =
            try {
                firestore.get<InvitationDocument>(LeaguePaths.invitation(id))
            } catch (refused: FirestoreException) {
                // Someone else's direct invitation reads as no invitation at all.
                if (refused.problem == FirestoreProblem.PERMISSION_DENIED) null else throw refused
            }
        return document?.toInvitation() ?: throw InvitationException(InvitationProblem.INVALID)
    }

    /** Why [uid] can't use [invitation], checked before the rules would refuse it. */
    private fun checkUsable(invitation: LeagueInvitation, uid: String) {
        val problem =
            when {
                invitation.recipientId != null && invitation.recipientId != uid ->
                    InvitationProblem.NOT_FOR_YOU
                invitation.state == LeagueInvitationState.REVOKED -> InvitationProblem.REVOKED
                // A direct invitation already answered has no use left.
                invitation.state == LeagueInvitationState.ACCEPTED ||
                    invitation.state == LeagueInvitationState.DECLINED -> InvitationProblem.USED_UP
                clock.now() >= invitation.expiresAt -> InvitationProblem.EXPIRED
                invitation.uses >= invitation.maxUses -> InvitationProblem.USED_UP
                else -> null
            }
        problem?.let { throw InvitationException(it) }
    }

    /** The commit that makes [uid] a member with [invitation]. */
    private suspend fun join(invitation: LeagueInvitation, uid: String) {
        val leagueId = invitation.leagueId
        val used = FieldTransform.Increment(InvitationDocument::uses.name, 1)
        val invitationWrite =
            if (invitation.isLink)
                DocumentWrite.transform(LeaguePaths.invitation(invitation.id), listOf(used))
            else stateWrite(invitation.id, LeagueInvitationState.ACCEPTED, listOf(used))
        val joining =
            listOf(
                invitationWrite,
                DocumentWrite.set(
                    LeaguePaths.member(leagueId, uid),
                    MemberDocument(uid, LeagueRole.MEMBER, invitation = invitation.id),
                    transforms = listOf(FieldTransform.ServerTime(MemberDocument::joinedAt.name)),
                    precondition = Precondition.Exists(false),
                ),
                mergeFields(
                    LeaguePaths.league(leagueId),
                    mapOf(LeagueDocument::memberChangeId.name to uid),
                    listOf(FieldTransform.Increment(LeagueDocument::memberCount.name, 1)),
                ),
            )
        try {
            firestore.commitUnlessApplied(joining) {
                firestore.membershipOf(leagueId, uid) != null
            }
        } catch (refused: FirestoreException) {
            // The invitation itself checked out, so the league refused: full, closed, or its
            // owner is no longer the one who invited.
            if (refused.problem == FirestoreProblem.PERMISSION_DENIED)
                throw InvitationException(InvitationProblem.CLOSED)
            throw refused
        }
    }

    private suspend fun countInvite(uid: String): DocumentWrite =
        firestore.countAction(
            uid,
            LeagueActions.INVITE,
            LeaguePolicy.INVITES_PER_WINDOW,
            clock.now(),
            LeagueProblem.INVITE_LIMIT,
        )

    private fun stateWrite(
        invitationId: String,
        state: LeagueInvitationState,
        transforms: List<FieldTransform> = emptyList(),
    ): DocumentWrite =
        mergeFields(
            LeaguePaths.invitation(invitationId),
            mapOf(InvitationDocument::state.name to state.storedName()),
            transforms,
        )

    /**
     * Who a direct invitation is for, the challenge that permits it, and the invitation it
     * replaces, if any (withdrawn, expired, or from a former owner).
     */
    private class Recipient(
        val uid: String,
        val challengeId: String,
        val replaces: FirestoreDocument<InvitationDocument>?,
    )

    /**
     * The write that creates invitation [id] into [league] by [inviterId], for [maxUses] people: a
     * link when [recipient] is null, else a direct invitation.
     */
    private fun newInvitation(
        id: String,
        league: FirestoreDocument<LeagueDocument>,
        inviterId: String,
        maxUses: Int,
        recipient: Recipient?,
    ): DocumentWrite =
        DocumentWrite.set(
            LeaguePaths.invitation(id),
            InvitationDocument(
                leagueId = league.id,
                inviterId = inviterId,
                state =
                    if (recipient == null) LeagueInvitationState.ACTIVE
                    else LeagueInvitationState.PENDING,
                maxUses = maxUses,
                uses = 0,
                preview =
                    InvitationPreview(
                        league.data.name,
                        league.data.emblemId,
                        league.data.description,
                        league.data.memberCount,
                    ),
                recipientId = recipient?.uid,
                viaChallengeId = recipient?.challengeId,
            ),
            transforms = listOf(FieldTransform.ServerTime(InvitationDocument::createdAt.name)),
            precondition =
                recipient?.replaces?.let { Precondition.UpdatedAt(it.updateTime) }
                    ?: Precondition.Exists(false),
        )

    private companion object {
        /** States in which an invitation can still let someone in. */
        val OPEN_STATES = listOf(LeagueInvitationState.ACTIVE, LeagueInvitationState.PENDING)
    }
}
