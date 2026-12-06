package com.wanadolabs.data.challenge

import com.wanadolabs.data.activity.ActivityNotice
import com.wanadolabs.data.invitation.InvitationException
import com.wanadolabs.data.invitation.InvitationProblem
import com.wanadolabs.data.remote.firestore.Direction
import com.wanadolabs.data.remote.firestore.DocumentIds
import com.wanadolabs.data.remote.firestore.Filter
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.Operator
import com.wanadolabs.data.remote.firestore.Order
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.RateLimits
import com.wanadolabs.data.remote.firestore.RateWindow
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.social.FollowUps
import kotlin.time.Clock

/**
 * [ChallengeInvitationRepository] on Cloud Firestore. Accepting is one commit: the invitation's
 * use, the learner's attempt and the challenge's participant count, so it applies whole or not at
 * all, and a second accept finds the attempt already there.
 */
class ChallengeInvitationRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val followUps: FollowUps,
    private val clock: Clock = Clock.System,
) : ChallengeInvitationRepository {
    override suspend fun createLink(
        challengeId: String,
        maxUses: Int,
    ): Result<ChallengeInvitation> = networkResult {
        val uid = creatorUid()
        val challenge = invitable(challengeId, uid)
        require(maxUses in 1..challenge.maxParticipants - 1) {
            "A link lets 1 to ${challenge.maxParticipants - 1} people join"
        }
        val action = ChallengePolicy.LINK_ACTION
        val window = firestore.get<RateWindow>(RateLimits.path(uid, action))
        val now = clock.now()
        if (RateLimits.isSpent(window, now, ChallengePolicy.LINKS_PER_DAY))
            throw ChallengeException(ChallengeProblem.LINK_LIMIT)
        val token = DocumentIds.newToken()
        firestore.commit(
            ChallengeWrites.newInvitation(token, invitationOf(challenge, uid, maxUses)),
            RateLimits.countOne(uid, action, window, now),
        )
        requireInvitation(token)
    }

    override suspend fun inviteLeagueMember(
        challengeId: String,
        leagueId: String,
        recipientId: String,
    ): Result<ChallengeInvitation> = networkResult {
        val uid = creatorUid()
        inviteDirectly(invitable(challengeId, uid), uid, recipientId, leagueId)
    }

    override suspend fun invitePreviousOpponent(
        challengeId: String,
        recipientId: String,
    ): Result<ChallengeInvitation> = networkResult {
        val uid = creatorUid()
        val challenge = invitable(challengeId, uid)
        val previous =
            challenge.rematchOf ?: throw ChallengeException(ChallengeProblem.RECIPIENT_NOT_ALLOWED)
        firestore.get<AttemptDocument>(ChallengePaths.attempt(previous, recipientId))
            ?: throw ChallengeException(ChallengeProblem.RECIPIENT_NOT_ALLOWED)
        inviteDirectly(challenge, uid, recipientId, leagueId = null)
    }

    override suspend fun preview(token: String): Result<ChallengeInvitation> = networkResult {
        if (!DocumentIds.isToken(token)) throw InvitationException(InvitationProblem.INVALID)
        val invitation = requireInvitation(token)
        invitation.closedProblem(clock.now())?.let { throw InvitationException(it) }
        invitation
    }

    override suspend fun directInvitation(challengeId: String): Result<ChallengeInvitation?> =
        networkResult {
            val uid = invitedUid()
            val id = ChallengePaths.directInvitationId(challengeId, uid)
            firestore.get<InvitationDocument>(ChallengePaths.invitation(id))?.toInvitation()
        }

    override suspend fun accept(id: String): Result<Attempt> = networkResult {
        val uid = invitedUid()
        val invitation =
            firestore.get<InvitationDocument>(ChallengePaths.invitation(id))
                ?: throw InvitationException(InvitationProblem.INVALID)
        val challengeId = invitation.data.challengeId
        val attemptPath = ChallengePaths.attempt(challengeId, uid)
        firestore.get<AttemptDocument>(attemptPath)?.let {
            return@networkResult it.toAttempt(challengeId)
        }
        val now = clock.now()
        invitation.toInvitation().requireUsableBy(uid, now)
        val challenge = firestore.challengeOrNull(challengeId)
        if (challenge == null || !challenge.isLive(now) || challenge.isFull)
            throw InvitationException(InvitationProblem.CLOSED)
        try {
            firestore.commit(
                ChallengeWrites.useInvitation(invitation),
                ChallengeWrites.join(challengeId, uid, id),
                ChallengeWrites.countJoin(challengeId),
            )
        } catch (refused: FirestoreException) {
            // Joined meanwhile, from another device or an earlier try whose reply was lost.
            firestore.get<AttemptDocument>(attemptPath)?.let {
                return@networkResult it.toAttempt(challengeId)
            }
            // Everything the app can see was checked above; what is left is a block between the
            // two learners (either way), which is never named.
            throw if (refused.problem == FirestoreProblem.PERMISSION_DENIED)
                InvitationException(InvitationProblem.UNAVAILABLE)
            else refused
        }
        val inviterId = invitation.data.inviterId
        followUps.notify(listOf(ActivityNotice.challengeAccepted(inviterId, challengeId, id)))
        firestore.requireAttempt(challengeId, uid).toAttempt(challengeId)
    }

    override suspend fun decline(id: String): Result<ChallengeInvitation> = networkResult {
        val uid = invitedUid()
        val invitation = requireInvitation(id)
        require(!invitation.isLink) { "A link is not declined, only left unused" }
        if (invitation.recipientId != uid) throw InvitationException(InvitationProblem.NOT_FOR_YOU)
        when (invitation.state) {
            InvitationState.PENDING -> {
                firestore.commit(ChallengeWrites.invitationState(id, InvitationState.DECLINED))
                val notice =
                    ActivityNotice.challengeDeclined(invitation.inviterId, invitation.challengeId)
                followUps.notify(listOf(notice))
                requireInvitation(id)
            }
            InvitationState.ACCEPTED -> throw ChallengeException(ChallengeProblem.ALREADY_JOINED)
            InvitationState.REVOKED -> throw InvitationException(InvitationProblem.REVOKED)
            InvitationState.DECLINED,
            InvitationState.ACTIVE -> invitation
        }
    }

    override suspend fun revoke(id: String): Result<ChallengeInvitation> = networkResult {
        val uid = creatorUid()
        val invitation = requireInvitation(id)
        if (invitation.inviterId != uid) throw ChallengeException(ChallengeProblem.NOT_CREATOR)
        when (invitation.state) {
            InvitationState.REVOKED -> invitation
            InvitationState.ACCEPTED -> throw ChallengeException(ChallengeProblem.ALREADY_JOINED)
            InvitationState.ACTIVE,
            InvitationState.PENDING,
            InvitationState.DECLINED -> {
                firestore.commit(ChallengeWrites.invitationState(id, InvitationState.REVOKED))
                requireInvitation(id)
            }
        }
    }

    override suspend fun pending(after: PageCursor?): Result<ItemPage<ChallengeInvitation>> =
        networkResult {
            val uid = invitedUid()
            list(
                listOf(
                    Filter(ChallengeFields.RECIPIENT_ID, Operator.EQUAL, uid),
                    Filter(
                        ChallengeFields.INVITATION_STATE,
                        Operator.EQUAL,
                        InvitationState.PENDING.stored,
                    ),
                ),
                after,
            )
        }

    override suspend fun sent(
        challengeId: String,
        after: PageCursor?,
    ): Result<ItemPage<ChallengeInvitation>> = networkResult {
        val uid = creatorUid()
        list(
            listOf(
                Filter(ChallengeFields.INVITATION_CHALLENGE_ID, Operator.EQUAL, challengeId),
                Filter(ChallengeFields.INVITER_ID, Operator.EQUAL, uid),
            ),
            after,
        )
    }

    /** Signed in, for joining: a signed-out learner keeps the invitation until they sign in. */
    private fun invitedUid(): String =
        auth.account?.uid ?: throw InvitationException(InvitationProblem.SIGN_IN_FIRST)

    private fun creatorUid(): String =
        auth.account?.uid ?: throw ChallengeException(ChallengeProblem.SIGN_IN_FIRST)

    /** [challengeId] when [uid] made it and it still has room; otherwise the reason it hasn't. */
    private suspend fun invitable(challengeId: String, uid: String): Challenge {
        val challenge = firestore.requireChallenge(challengeId)
        if (challenge.creatorId != uid) throw ChallengeException(ChallengeProblem.NOT_CREATOR)
        challenge.closedProblem(clock.now())?.let { throw ChallengeException(it) }
        if (challenge.isFull) throw ChallengeException(ChallengeProblem.FULL)
        return challenge
    }

    /** A direct invitation to [recipientId], who isn't in the challenge or invited yet. */
    private suspend fun inviteDirectly(
        challenge: Challenge,
        uid: String,
        recipientId: String,
        leagueId: String?,
    ): ChallengeInvitation {
        require(recipientId != uid) { "The creator is already in the challenge" }
        firestore.get<AttemptDocument>(ChallengePaths.attempt(challenge.id, recipientId))?.let {
            throw ChallengeException(ChallengeProblem.ALREADY_JOINED)
        }
        val id = ChallengePaths.directInvitationId(challenge.id, recipientId)
        firestore.get<InvitationDocument>(ChallengePaths.invitation(id))?.let {
            throw ChallengeException(ChallengeProblem.ALREADY_INVITED)
        }
        val invitation =
            invitationOf(challenge, uid, maxUses = 1)
                .copy(
                    state = InvitationState.PENDING,
                    recipientId = recipientId,
                    leagueId = leagueId,
                )
        try {
            firestore.commit(ChallengeWrites.newInvitation(id, invitation))
        } catch (refused: FirestoreException) {
            // Everything the app can see was checked above; what is left is the recipient's own
            // choice (rematch invitations off, or a block), which is never named.
            throw when (refused.problem) {
                FirestoreProblem.CONFLICT -> ChallengeException(ChallengeProblem.ALREADY_INVITED)
                FirestoreProblem.PERMISSION_DENIED ->
                    ChallengeException(ChallengeProblem.RECIPIENT_UNAVAILABLE)
                else -> refused
            }
        }
        followUps.notify(listOf(ActivityNotice.challengeInvitation(recipientId, challenge.id)))
        return requireInvitation(id)
    }

    /** A link invitation to [challenge] by [uid]; a direct one changes its recipient and state. */
    private fun invitationOf(
        challenge: Challenge,
        uid: String,
        maxUses: Int,
    ) =
        InvitationDocument(
            challengeId = challenge.id,
            inviterId = uid,
            state = InvitationState.ACTIVE,
            maxUses = maxUses,
            uses = 0,
            preview =
                InvitationPreview(
                    challenge.theme,
                    challenge.sequence.scope,
                    challenge.kind,
                    challenge.labCount,
                    challenge.sequence.difficulty,
                ),
        )

    private suspend fun requireInvitation(id: String): ChallengeInvitation =
        firestore.get<InvitationDocument>(ChallengePaths.invitation(id))?.toInvitation()
            ?: throw InvitationException(InvitationProblem.INVALID)

    private suspend fun list(
        filters: List<Filter>,
        after: PageCursor?,
    ): ItemPage<ChallengeInvitation> {
        val query =
            FirestoreQuery(
                ChallengePaths.INVITATIONS,
                filters = filters,
                orderBy =
                    listOf(Order(ChallengeFields.INVITATION_CREATED_AT, Direction.DESCENDING)),
            )
        val page = firestore.query<InvitationDocument>(query, after)
        return ItemPage(page.items.map { it.toInvitation() }, page.next)
    }
}
