package com.wanadolabs.data.safety

import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.challenge.ChallengeStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The fields of documents account deletion reads or changes itself; every other change goes through
 * the owning area's writes or repository. Each class names only those fields: a read skips the
 * rest, and a write merges just these into the document.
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

/** A challenge or league round attempt (`…/attempts/{uid}`): only its state. */
@Serializable
internal data class AttemptView(val state: AttemptState) {
    val unfinished: Boolean
        get() = state == AttemptState.JOINED || state == AttemptState.PLAYING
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

/** profiles/{uid}: the username it holds a reservation for. */
@Serializable internal data class ProfileView(val username: String = "")

/** Any document, read only for its path and id. */
@Serializable internal class DocumentRef
