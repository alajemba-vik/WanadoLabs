package com.wanadolabs.data.safety

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The fields of other areas' documents that account deletion reads or changes, by the shapes in
 * docs/SOCIAL_BACKEND.md. Each class names only those fields: a read skips the rest, and a write
 * merges just these into the document.
 */

/** Where an account stands (accounts/{uid}.status). */
@Serializable
internal enum class AccountStatus {
    @SerialName("active") ACTIVE,
    @SerialName("deleting") DELETING,
    @SerialName("deleted") DELETED,
}

/** accounts/{uid}: only its status changes. */
@Serializable internal data class AccountRecord(val status: AccountStatus)

/** Where an attempt stands (`…/attempts/{uid}.state`). */
@Serializable
internal enum class AttemptState {
    @SerialName("joined") JOINED,
    @SerialName("playing") PLAYING,
    @SerialName("finished") FINISHED,
    @SerialName("withdrawn") WITHDRAWN,
}

/** A challenge or league round attempt (`…/attempts/{uid}`): only its state. */
@Serializable
internal data class AttemptView(val state: AttemptState) {
    val unfinished: Boolean
        get() = state == AttemptState.JOINED || state == AttemptState.PLAYING
}

/** Whether a challenge still takes part (challenges/{id}.status). */
@Serializable
internal enum class ChallengeStatus {
    @SerialName("open") OPEN,
    @SerialName("cancelled") CANCELLED,
}

/** challenges/{id}: what decides whether leaving it cancels it. */
@Serializable
internal data class ChallengeView(
    val creatorId: String,
    val status: ChallengeStatus,
    val participantCount: Int,
) {
    /** Whether [uid] created this challenge, is alone in it, and it is still open. */
    fun isOnlyWith(uid: String) =
        creatorId == uid && participantCount == 1 && status == ChallengeStatus.OPEN
}

/** A challenge's status, merged alone when it is cancelled. */
@Serializable internal data class ChallengeStatusChange(val status: ChallengeStatus)

/** A member's role in a league. */
@Serializable
internal enum class MemberRole {
    @SerialName("owner") OWNER,
    @SerialName("member") MEMBER,
}

/** leagues/{lid}/members/{uid}: only the role. */
@Serializable internal data class MemberView(val role: MemberRole)

/** leagues/{lid}: the owner, merged alone when ownership passes on. */
@Serializable internal data class LeagueOwner(val ownerId: String)

/** Where a community lab stands in publication (communityLabs/{id}.status). */
@Serializable
internal enum class PublicationStatus {
    @SerialName("draft") DRAFT,
    @SerialName("pending_validation") PENDING_VALIDATION,
    @SerialName("pending_moderation") PENDING_MODERATION,
    @SerialName("published") PUBLISHED,
    @SerialName("rejected") REJECTED,
    @SerialName("withdrawn") WITHDRAWN,
    @SerialName("restricted") RESTRICTED,
}

/** Who may read a community lab (communityLabs/{id}.visibility). */
@Serializable
internal enum class LabVisibility {
    @SerialName("private") PRIVATE,
    @SerialName("unlisted") UNLISTED,
    @SerialName("public") PUBLIC,
}

/** communityLabs/{id}: what withdrawing a lab changes. */
@Serializable
internal data class LabPublication(val status: PublicationStatus, val visibility: LabVisibility) {
    companion object {
        /** Withdrawn and private: nobody but moderators can read it any more. */
        val WITHDRAWN = LabPublication(PublicationStatus.WITHDRAWN, LabVisibility.PRIVATE)
    }
}

/** profiles/{uid}: the username it holds a reservation for. */
@Serializable internal data class ProfileView(val username: String = "")

/** Any document, read only for its path and id. */
@Serializable internal class DocumentRef
