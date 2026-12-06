package com.wanadolabs.data.activity

import com.wanadolabs.data.progression.Rank
import com.wanadolabs.data.remote.firestore.PageCursor
import kotlin.time.Instant

/**
 * One entry of the signed-in learner's activity feed: what happened ([category]), what it opens
 * ([resource]) and who did it ([actorId], a uid; null for the learner's own milestones and for
 * moderators). The screens word it from [category], naming the actor from their public profile
 * ("Former learner" when that profile is gone).
 *
 * [detail] narrows the event, as its category says: an invitation id, a round id, a lab version, a
 * rank name or an achievement id. [invitationId] is the direct invitation an invitation entry
 * answers; [action] the reader's answer so far. [createdAt] is the server's time.
 */
data class ActivityEntry(
    val id: String,
    val category: ActivityCategory,
    val resource: ActivityResource,
    val actorId: String?,
    val detail: String?,
    val createdAt: Instant?,
    val read: Boolean,
    val action: ActivityAction?,
    val invitationId: String?,
)

/** The challenge, league, community lab or profile an entry opens: its kind and document id. */
data class ActivityResource(val kind: ResourceKind, val id: String)

/**
 * One page of the feed, newest first; pass [next] back for the following page (null at the end).
 */
data class ActivityPage(val entries: List<ActivityEntry>, val next: PageCursor?)

/**
 * An event to put in someone's feed, built by the area that caused it and handed to
 * [ActivityRepository.deliver] after that area's own commit succeeded. Each factory names exactly
 * what the rules need to check the relationship, so a notice can't be built for the wrong person.
 * [recipientId] and [resourceId] are null when the notice is about the signed-in learner
 * themselves: it goes to their own feed and opens their own profile.
 */
class ActivityNotice
private constructor(
    val recipientId: String?,
    val category: ActivityCategory,
    val resourceId: String?,
    val detail: String? = null,
) {
    companion object {
        /** To [recipientId]: you invited them directly to [challengeId]. */
        fun challengeInvitation(recipientId: String, challengeId: String) =
            ActivityNotice(recipientId, ActivityCategory.CHALLENGE_INVITATION, challengeId)

        /**
         * To [inviterId]: you joined [challengeId] with their invitation [invitationId] (a link
         * token or a direct invitation's id).
         */
        fun challengeAccepted(inviterId: String, challengeId: String, invitationId: String) =
            ActivityNotice(
                inviterId,
                ActivityCategory.CHALLENGE_ACCEPTED,
                challengeId,
                invitationId,
            )

        /** To [inviterId]: you declined their direct invitation to [challengeId]. */
        fun challengeDeclined(inviterId: String, challengeId: String) =
            ActivityNotice(inviterId, ActivityCategory.CHALLENGE_DECLINED, challengeId)

        /** To [participantId], another participant: you finished [challengeId]. */
        fun challengeCompleted(participantId: String, challengeId: String) =
            ActivityNotice(participantId, ActivityCategory.CHALLENGE_COMPLETED, challengeId)

        /** To [recipientId]: you invited them directly to [leagueId]. */
        fun leagueInvitation(recipientId: String, leagueId: String) =
            ActivityNotice(recipientId, ActivityCategory.LEAGUE_INVITATION, leagueId)

        /** To [heirId]: you left [leagueId], which you owned, and it passed to them. */
        fun leagueOwnership(heirId: String, leagueId: String) =
            ActivityNotice(heirId, ActivityCategory.LEAGUE_OWNERSHIP, leagueId)

        /** To [ownerId], the league's owner: you joined [leagueId]. */
        fun leagueMemberJoined(ownerId: String, leagueId: String) =
            ActivityNotice(ownerId, ActivityCategory.LEAGUE_MEMBER_JOINED, leagueId)

        /** To [memberId], eligible for it: you, the owner, opened round [roundId] of [leagueId]. */
        fun leagueRoundStarted(memberId: String, leagueId: String, roundId: String) =
            ActivityNotice(memberId, ActivityCategory.LEAGUE_ROUND_STARTED, leagueId, roundId)

        /** To [memberId], eligible for it: every eligible member finished round [roundId]. */
        fun leagueRoundCompleted(memberId: String, leagueId: String, roundId: String) =
            ActivityNotice(memberId, ActivityCategory.LEAGUE_ROUND_COMPLETED, leagueId, roundId)

        /** To [authorId], from a moderator: [version] of [labId] was approved. */
        fun publicationApproved(authorId: String, labId: String, version: Int) =
            ActivityNotice(
                authorId,
                ActivityCategory.PUBLICATION_APPROVED,
                labId,
                version.toString(),
            )

        /** To [authorId], from a moderator: [version] of [labId] was not approved. */
        fun publicationRejected(authorId: String, labId: String, version: Int) =
            ActivityNotice(
                authorId,
                ActivityCategory.PUBLICATION_REJECTED,
                labId,
                version.toString(),
            )

        /** To yourself: you reached [rank]. */
        fun rankPromotion(rank: Rank) =
            ActivityNotice(null, ActivityCategory.RANK_PROMOTION, null, rank.name)

        /** To yourself: you unlocked the creator achievement [achievementId]. */
        fun creatorAchievement(achievementId: String) =
            ActivityNotice(null, ActivityCategory.CREATOR_ACHIEVEMENT, null, achievementId)
    }
}
