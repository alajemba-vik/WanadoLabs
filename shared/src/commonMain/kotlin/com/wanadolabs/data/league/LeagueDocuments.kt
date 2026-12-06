package com.wanadolabs.data.league

import com.wanadolabs.data.challenge.ChallengeSequence
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.SetMode
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.serializer

/*
 * The league documents as Firestore stores them (docs/SOCIAL_BACKEND.md, "Leagues"), and where they
 * live. Server-set times are null when written, with a FieldTransform.ServerTime for the field.
 */

/** Paths from the database root. */
internal object LeaguePaths {
    const val LEAGUES = "leagues"
    const val MEMBERS = "members"
    const val ROUNDS = "rounds"
    const val ATTEMPTS = "attempts"
    const val POINTS = "points"
    const val INVITATIONS = "leagueInvitations"

    fun league(leagueId: String) = "$LEAGUES/$leagueId"

    fun member(leagueId: String, uid: String) = "${league(leagueId)}/$MEMBERS/$uid"

    fun round(leagueId: String, roundId: String) = "${league(leagueId)}/$ROUNDS/$roundId"

    fun attempt(leagueId: String, roundId: String, uid: String) =
        "${round(leagueId, roundId)}/$ATTEMPTS/$uid"

    /** One member's points for one round: one id per pair, so they can be written only once. */
    fun pointsId(roundId: String, uid: String) = "$roundId$SEPARATOR$uid"

    fun points(leagueId: String, roundId: String, uid: String) =
        "${league(leagueId)}/$POINTS/${pointsId(roundId, uid)}"

    /** A direct invitation's id: never more than one per league and recipient. */
    fun directInvitationId(leagueId: String, recipientId: String) =
        "$leagueId$SEPARATOR$recipientId"

    fun invitation(invitationId: String) = "$INVITATIONS/$invitationId"

    private const val SEPARATOR = "~"
}

/** Whether a league takes members and rounds; one whose last member left is closed for good. */
@Serializable
internal enum class LeagueStatus {
    @SerialName("active") ACTIVE,
    @SerialName("closed") CLOSED,
}

/**
 * leagues/{leagueId}. [memberChangeId] names the member who joined or left in the commit that last
 * moved [memberCount], so the rules can check that member's document changed with it.
 */
@Serializable
internal data class LeagueDocument(
    val name: String,
    val description: String,
    val emblemId: LeagueEmblem,
    val ownerId: String,
    val memberLimit: Int,
    val memberCount: Int,
    val memberChangeId: String,
    val status: LeagueStatus,
    val roundCount: Int,
    val activeRoundId: String? = null,
    val createdAt: Instant? = null,
)

/** leagues/{leagueId}/members/{uid}. [invitation] is the id of the invitation used to join. */
@Serializable
internal data class MemberDocument(
    val uid: String,
    val role: LeagueRole,
    val points: Int = 0,
    val joinedAt: Instant? = null,
    val lastPointsId: String? = null,
    val invitation: String? = null,
)

/** leagues/{leagueId}/rounds/{roundId}. */
@Serializable
internal data class RoundDocument(
    val number: Int,
    val sequence: ChallengeSequence,
    val eligible: List<String>,
    val participantCount: Int = 0,
    val finishedCount: Int = 0,
    val openedAt: Instant? = null,
)

/** leagues/{leagueId}/rounds/{roundId}/attempts/{uid}, in the shape challenge attempts share. */
@Serializable
internal data class AttemptDocument(
    val uid: String,
    val state: AttemptState,
    val stars: List<Int> = emptyList(),
    val totalStars: Int = 0,
    val completedLabs: Int = 0,
    val joinedAt: Instant? = null,
    val startedAt: Instant? = null,
    val finishedAt: Instant? = null,
)

/** The fields one lab's result changes in an attempt (written with [SetMode.MERGE]). */
@Serializable
internal data class AttemptResult(
    val stars: List<Int>,
    val totalStars: Int,
    val completedLabs: Int,
    val state: AttemptState,
)

/** leagues/{leagueId}/points/{roundId}~{uid}. */
@Serializable
internal data class PointsDocument(
    val uid: String,
    val roundId: String,
    val points: Int,
    val createdAt: Instant? = null,
)

/** What an invitation shows of its league before the person holding it is a member. */
@Serializable internal data class InvitationPreview(val name: String, val emblemId: LeagueEmblem)

/**
 * leagueInvitations/{invitationId}. A direct invitation names [recipientId] and the challenge
 * ([viaChallengeId]) in which inviter and recipient met, which is what permits it.
 */
@Serializable
internal data class InvitationDocument(
    val leagueId: String,
    val inviterId: String,
    val state: LeagueInvitationState,
    val maxUses: Int,
    val uses: Int,
    val preview: InvitationPreview,
    val recipientId: String? = null,
    val viaChallengeId: String? = null,
    val createdAt: Instant? = null,
)

/** How an enum value is stored: its serial name, for query filters and partial writes. */
internal inline fun <reified E : Enum<E>> E.storedName(): String =
    serializer<E>().descriptor.getElementName(ordinal)

/** A write that changes only the string fields in [values], plus any [transforms]. */
internal fun mergeFields(
    path: String,
    values: Map<String, String>,
    transforms: List<FieldTransform> = emptyList(),
    precondition: Precondition? = Precondition.Exists(true),
): DocumentWrite =
    DocumentWrite.set(
        path,
        values,
        MapSerializer(String.serializer(), String.serializer()),
        SetMode.MERGE,
        transforms,
        precondition,
    )

/** A time the server sets when the document is written, so a read document always has it. */
private fun serverTime(time: Instant?): Instant =
    time ?: throw FirestoreException(FirestoreProblem.UNEXPECTED, detail = "No server time")

internal fun FirestoreDocument<LeagueDocument>.toLeague() =
    League(
        id = id,
        details = LeagueDetails(data.name, data.description, data.emblemId),
        ownerId = data.ownerId,
        memberLimit = data.memberLimit,
        memberCount = data.memberCount,
        roundCount = data.roundCount,
        activeRoundId = data.activeRoundId,
        createdAt = serverTime(data.createdAt),
    )

internal fun MemberDocument.toMember() = LeagueMember(uid, role, serverTime(joinedAt), points)

internal fun FirestoreDocument<RoundDocument>.toRound() =
    LeagueRound(
        id = id,
        number = data.number,
        sequence = data.sequence,
        openedAt = serverTime(data.openedAt),
        eligible = data.eligible,
        participantCount = data.participantCount,
        finishedCount = data.finishedCount,
    )

internal fun AttemptDocument.toAttempt() =
    RoundAttempt(
        uid = uid,
        state = state,
        stars = stars,
        totalStars = totalStars,
        completedLabs = completedLabs,
        joinedAt = serverTime(joinedAt),
        startedAt = startedAt,
        finishedAt = finishedAt,
    )

internal fun PointsDocument.toPoints() = RoundPoints(roundId, uid, points, serverTime(createdAt))

internal fun FirestoreDocument<InvitationDocument>.toInvitation() =
    LeagueInvitation(
        id = id,
        leagueId = data.leagueId,
        inviterId = data.inviterId,
        recipientId = data.recipientId,
        state = data.state,
        maxUses = data.maxUses,
        uses = data.uses,
        leagueName = data.preview.name,
        emblem = data.preview.emblemId,
        createdAt = serverTime(data.createdAt),
    )
