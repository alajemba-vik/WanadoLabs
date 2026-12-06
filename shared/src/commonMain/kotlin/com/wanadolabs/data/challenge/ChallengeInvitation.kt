package com.wanadolabs.data.challenge

import com.wanadolabs.data.invitation.InvitationException
import com.wanadolabs.data.invitation.InvitationProblem
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * An invitation's state as stored. A link moves [ACTIVE] → [REVOKED]; a direct invitation moves
 * [PENDING] → [ACCEPTED], [DECLINED] (and may still be accepted after) or [REVOKED]. Expiry is
 * derived ([ChallengeInvitation.isExpired]).
 */
@Serializable
enum class InvitationState {
    @SerialName("active") ACTIVE,
    @SerialName("pending") PENDING,
    @SerialName("accepted") ACCEPTED,
    @SerialName("declined") DECLINED,
    @SerialName("revoked") REVOKED,
}

/**
 * What the invitation screen shows before anyone signs in or joins, copied from the challenge when
 * the invitation is made (the rules check the copy).
 */
@Serializable
data class InvitationPreview(
    val theme: ChallengeTheme,
    val scope: ChallengeScope,
    val kind: ChallengeKind,
    val labCount: Int,
    /** The sequence's difficulty: 0 when a community lab's author gave none. */
    val difficulty: Int,
)

/**
 * An invitation to a challenge.
 * - A link ([recipientId] null): its id is an unguessable token (`/c/{token}`); anyone holding it
 *   may read it, signed out too, and up to [maxUses] people may join with it.
 * - A direct invitation: to one learner the inviter may invite (a league co-member, [leagueId], or
 *   an opponent from the challenge this one is a rematch of). Its id is
 *   `{challengeId}~{recipient}`, so there is never more than one per recipient and challenge.
 */
data class ChallengeInvitation(
    val id: String,
    val challengeId: String,
    val inviterId: String,
    val recipientId: String?,
    /** The league both learners are in, for a direct invitation to a co-member. */
    val leagueId: String?,
    val state: InvitationState,
    val maxUses: Int,
    val uses: Int,
    val preview: InvitationPreview,
    val createdAt: Instant,
) {
    val isLink: Boolean
        get() = recipientId == null

    val expiresAt: Instant
        get() = createdAt + ChallengePolicy.INVITATION_LIFETIME

    fun isExpired(now: Instant): Boolean = now >= expiresAt

    /** Why nobody can join with this invitation at [now] any more, or null while someone can. */
    internal fun closedProblem(now: Instant): InvitationProblem? =
        when {
            state == InvitationState.REVOKED -> InvitationProblem.REVOKED
            isExpired(now) -> InvitationProblem.EXPIRED
            uses >= maxUses -> InvitationProblem.USED_UP
            else -> null
        }

    /**
     * Throws the reason [uid] can't join with this invitation at [now]. The challenge itself may
     * still be closed; accepting checks that.
     */
    internal fun requireUsableBy(uid: String, now: Instant) {
        val problem =
            closedProblem(now)
                ?: InvitationProblem.NOT_FOR_YOU.takeIf {
                    recipientId != null && recipientId != uid
                }
        problem?.let { throw InvitationException(it) }
    }
}
