package com.wanadolabs.data.activity

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer

/**
 * What happened, for one entry in a learner's activity feed. The entry stores only this code and
 * ids; the screens word it (strings_social.xml, `activity_*`). Each category says what it is about
 * ([resource]) and who may put it in someone's feed ([writer]); the rules in
 * firebase/firestore.rules check the same pairs.
 */
@Serializable
enum class ActivityCategory(val resource: ResourceKind, val writer: ActivityWriter) {
    /** A learner invited the reader to a challenge; the entry's action answers it. */
    @SerialName("challenge_invitation")
    CHALLENGE_INVITATION(ResourceKind.CHALLENGE, ActivityWriter.PEER),
    /** Someone accepted the reader's invitation; the detail is the invitation's id. */
    @SerialName("challenge_accepted")
    CHALLENGE_ACCEPTED(ResourceKind.CHALLENGE, ActivityWriter.PEER),
    @SerialName("challenge_declined")
    CHALLENGE_DECLINED(ResourceKind.CHALLENGE, ActivityWriter.PEER),
    /**
     * Another participant finished a challenge the reader is in. When the challenge has no one left
     * playing, it is the "results are in" moment; the challenge's own state tells which.
     */
    @SerialName("challenge_completed")
    CHALLENGE_COMPLETED(ResourceKind.CHALLENGE, ActivityWriter.PEER),
    /** A league member invited the reader to a league; the entry's action answers it. */
    @SerialName("league_invitation") LEAGUE_INVITATION(ResourceKind.LEAGUE, ActivityWriter.PEER),
    /** Someone joined a league the reader owns. */
    @SerialName("league_member_joined")
    LEAGUE_MEMBER_JOINED(ResourceKind.LEAGUE, ActivityWriter.PEER),
    /** The owner opened a league round the reader may play; the detail is the round's id. */
    @SerialName("league_round_started")
    LEAGUE_ROUND_STARTED(ResourceKind.LEAGUE, ActivityWriter.PEER),
    /** Every eligible member finished a round; the detail is the round's id. */
    @SerialName("league_round_completed")
    LEAGUE_ROUND_COMPLETED(ResourceKind.LEAGUE, ActivityWriter.PEER),
    /** The owner left a league and it passed to the reader, its longest-standing member. */
    @SerialName("league_ownership") LEAGUE_OWNERSHIP(ResourceKind.LEAGUE, ActivityWriter.PEER),
    /** Moderators approved the reader's lab; the detail is the version they approved. */
    @SerialName("publication_approved")
    PUBLICATION_APPROVED(ResourceKind.COMMUNITY_LAB, ActivityWriter.MODERATOR),
    /** Moderators turned the reader's lab down; the detail is the version they reviewed. */
    @SerialName("publication_rejected")
    PUBLICATION_REJECTED(ResourceKind.COMMUNITY_LAB, ActivityWriter.MODERATOR),
    /** The reader reached a new rank; the detail is the rank's name. */
    @SerialName("rank_promotion") RANK_PROMOTION(ResourceKind.PROFILE, ActivityWriter.SELF),
    /** The reader unlocked a creator achievement; the detail is the achievement's id. */
    @SerialName("creator_achievement")
    CREATOR_ACHIEVEMENT(ResourceKind.PROFILE, ActivityWriter.SELF);

    /** The code stored in the entry and in its id, as the rules know it. */
    val code: String
        get() = storedCode()

    /** Whether the entry asks the reader to accept or decline something. */
    val asksForAnswer: Boolean
        get() = this == CHALLENGE_INVITATION || this == LEAGUE_INVITATION
}

/** What an activity entry opens. */
@Serializable
enum class ResourceKind {
    @SerialName("challenge") CHALLENGE,
    @SerialName("league") LEAGUE,
    @SerialName("communityLab") COMMUNITY_LAB,
    /** The reader's own profile (their rank and achievements). */
    @SerialName("profile") PROFILE,
}

/**
 * Who writes an entry into a learner's feed, which decides what the rules ask them to prove and
 * whether the entry names an actor.
 */
enum class ActivityWriter {
    /** Another learner, named as the actor, with a relationship the rules check. */
    PEER,
    /** A moderator; the entry names no actor, so moderators stay anonymous. */
    MODERATOR,
    /** The learner themselves, for their own milestones. */
    SELF,
}

/** The reader's answer to an entry that [ActivityCategory.asksForAnswer]. */
@Serializable
enum class ActivityAction {
    @SerialName("pending") PENDING,
    @SerialName("accepted") ACCEPTED,
    @SerialName("declined") DECLINED,
}

/**
 * The text a `@Serializable` enum value is stored as (its `@SerialName`), for document ids and
 * query values, which Firestore compares as plain strings.
 */
internal inline fun <reified E : Enum<E>> E.storedCode(): String =
    serializer<E>().descriptor.getElementName(ordinal)
