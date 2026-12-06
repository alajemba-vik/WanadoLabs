package com.wanadolabs.data.challenge

import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/*
 * The Firestore documents of area B (docs/SOCIAL_BACKEND.md, "Challenges"), internal to the data
 * layer: repositories map them to Challenge, Attempt and ChallengeInvitation. Server-set times are
 * null when written, with a FieldTransform.ServerTime for the field.
 */

/** Paths and collection ids of area B, written once. */
internal object ChallengePaths {
    const val CHALLENGES = "challenges"
    const val ATTEMPTS = "attempts"
    const val INVITATIONS = "challengeInvitations"
    /** Between the challenge and the recipient in a direct invitation's id. */
    const val DIRECT_SEPARATOR = "~"

    fun challenge(id: String) = "$CHALLENGES/$id"

    fun attempt(challengeId: String, uid: String) = "${challenge(challengeId)}/$ATTEMPTS/$uid"

    fun invitation(id: String) = "$INVITATIONS/$id"

    fun directInvitationId(challengeId: String, recipientId: String) =
        "$challengeId$DIRECT_SEPARATOR$recipientId"

    /** The challenge id of an attempt found by a collection group query, or null for another's. */
    fun challengeIdOfAttempt(path: String): String? {
        val parts = path.split('/')
        return parts.getOrNull(1).takeIf { parts.size == 4 && parts[0] == CHALLENGES }
    }
}

/** challenges/{challengeId}. */
@Serializable
internal data class ChallengeDocument(
    val creatorId: String,
    val kind: ChallengeKind,
    val sequence: ChallengeSequence,
    val theme: ChallengeTheme,
    val maxParticipants: Int,
    val participantCount: Int,
    val finishedCount: Int,
    val withdrawnCount: Int,
    val status: ChallengeStatus,
    val createdAt: Instant? = null,
    val rematchOf: String? = null,
)

/** challenges/{challengeId}/attempts/{uid}: participation, attempt and results in one. */
@Serializable
internal data class AttemptDocument(
    val uid: String,
    val state: AttemptState,
    val stars: List<Int>,
    val totalStars: Int,
    val completedLabs: Int,
    val joinedAt: Instant? = null,
    val startedAt: Instant? = null,
    val finishedAt: Instant? = null,
    val invitation: String? = null,
)

/**
 * This attempt after the next lab's [stars] in a sequence of [labCount] labs: the last lab finishes
 * it, as the rules' isAttemptStep requires.
 */
internal fun AttemptDocument.withResult(stars: Int, labCount: Int): AttemptDocument {
    val played = this.stars + stars
    return copy(
        stars = played,
        totalStars = played.sum(),
        completedLabs = played.size,
        state = if (played.size == labCount) AttemptState.FINISHED else AttemptState.PLAYING,
    )
}

/** The fields an attempt step changes; written with SetMode.MERGE. */
@Serializable internal data class AttemptStateField(val state: AttemptState)

@Serializable
internal data class AttemptResultFields(
    val stars: List<Int>,
    val totalStars: Int,
    val completedLabs: Int,
    val state: AttemptState,
)

/** challengeInvitations/{token or challengeId~recipient}. */
@Serializable
internal data class InvitationDocument(
    val challengeId: String,
    val inviterId: String,
    val state: InvitationState,
    val maxUses: Int,
    val uses: Int,
    val preview: InvitationPreview,
    val recipientId: String? = null,
    val leagueId: String? = null,
    val createdAt: Instant? = null,
)

@Serializable internal data class InvitationStateField(val state: InvitationState)

@Serializable internal data class ChallengeStatusField(val status: ChallengeStatus)

/** The names of counters and server-set fields, as the transforms name them. */
internal object ChallengeFields {
    val CREATED_AT = ChallengeDocument::createdAt.name
    val PARTICIPANT_COUNT = ChallengeDocument::participantCount.name
    val FINISHED_COUNT = ChallengeDocument::finishedCount.name
    val WITHDRAWN_COUNT = ChallengeDocument::withdrawnCount.name
    val JOINED_AT = AttemptDocument::joinedAt.name
    val STARTED_AT = AttemptDocument::startedAt.name
    val FINISHED_AT = AttemptDocument::finishedAt.name
    val ATTEMPT_UID = AttemptDocument::uid.name
    val COMPLETED_LABS = AttemptDocument::completedLabs.name
    val TOTAL_STARS = AttemptDocument::totalStars.name
    val USES = InvitationDocument::uses.name
    val INVITATION_CREATED_AT = InvitationDocument::createdAt.name
    val RECIPIENT_ID = InvitationDocument::recipientId.name
    val INVITER_ID = InvitationDocument::inviterId.name
    val INVITATION_CHALLENGE_ID = InvitationDocument::challengeId.name
    val INVITATION_STATE = InvitationDocument::state.name
}

/** The state as documents store it (its serial name), for a query's filter. */
internal val InvitationState.stored: String
    get() = InvitationState.serializer().descriptor.getElementName(ordinal)

/** A server-set time the rules always write; its absence means a document the app can't read. */
private fun Instant?.stamped(path: String): Instant =
    this ?: throw FirestoreException(FirestoreProblem.UNEXPECTED, detail = "No time in $path")

internal fun FirestoreDocument<ChallengeDocument>.toChallenge() =
    with(data) {
        Challenge(
            id = id,
            creatorId = creatorId,
            kind = kind,
            theme = theme,
            sequence = sequence,
            maxParticipants = maxParticipants,
            participantCount = participantCount,
            finishedCount = finishedCount,
            withdrawnCount = withdrawnCount,
            status = status,
            createdAt = createdAt.stamped(path),
            rematchOf = rematchOf,
        )
    }

internal fun FirestoreDocument<AttemptDocument>.toAttempt(challengeId: String) =
    with(data) {
        Attempt(
            challengeId = challengeId,
            uid = uid,
            state = state,
            stars = stars,
            joinedAt = joinedAt.stamped(path),
            startedAt = startedAt,
            finishedAt = finishedAt,
            invitationId = invitation,
        )
    }

internal fun FirestoreDocument<InvitationDocument>.toInvitation() =
    with(data) {
        ChallengeInvitation(
            id = id,
            challengeId = challengeId,
            inviterId = inviterId,
            recipientId = recipientId,
            leagueId = leagueId,
            state = state,
            maxUses = maxUses,
            uses = uses,
            preview = preview,
            createdAt = createdAt.stamped(path),
        )
    }

/** The challenge [id] as stored, or null when there is none. */
internal suspend fun FirestoreClient.challengeOrNull(id: String): Challenge? =
    get<ChallengeDocument>(ChallengePaths.challenge(id))?.toChallenge()

/** The challenge [id]; a missing one fails as Firestore's NOT_FOUND. */
internal suspend fun FirestoreClient.requireChallenge(id: String): Challenge =
    challengeOrNull(id) ?: throw FirestoreException(FirestoreProblem.NOT_FOUND)

/**
 * [uid]'s attempt in [challengeId]; [ChallengeProblem.NOT_PARTICIPANT] when they haven't joined.
 */
internal suspend fun FirestoreClient.requireAttempt(
    challengeId: String,
    uid: String,
): FirestoreDocument<AttemptDocument> =
    get<AttemptDocument>(ChallengePaths.attempt(challengeId, uid))
        ?: throw ChallengeException(ChallengeProblem.NOT_PARTICIPANT)
