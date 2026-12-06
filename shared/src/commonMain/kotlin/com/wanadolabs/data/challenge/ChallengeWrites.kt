package com.wanadolabs.data.challenge

import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.SetMode

/**
 * Every write area B makes, in the shape its rules check (firebase/firestore.rules, area B). Each
 * commit that changes an attempt also moves the challenge's matching counter by one, as the rules
 * require.
 */
internal object ChallengeWrites {
    private val EXISTS = Precondition.Exists(true)
    private val NEW = Precondition.Exists(false)

    /** A new challenge; its creator's attempt goes in the same commit. */
    fun newChallenge(id: String, challenge: ChallengeDocument): DocumentWrite =
        DocumentWrite.set(
            ChallengePaths.challenge(id),
            challenge,
            transforms = listOf(FieldTransform.ServerTime(ChallengeFields.CREATED_AT)),
            precondition = NEW,
        )

    /** A learner joins: an empty attempt, with the invitation used unless they made it. */
    fun join(
        challengeId: String,
        uid: String,
        invitationId: String?,
    ): DocumentWrite =
        DocumentWrite.set(
            ChallengePaths.attempt(challengeId, uid),
            AttemptDocument(
                uid = uid,
                state = AttemptState.JOINED,
                stars = emptyList(),
                totalStars = 0,
                completedLabs = 0,
                invitation = invitationId,
            ),
            transforms = listOf(FieldTransform.ServerTime(ChallengeFields.JOINED_AT)),
            precondition = NEW,
        )

    /** The challenge counts one more participant, with a [join] in the same commit. */
    fun countJoin(challengeId: String): DocumentWrite =
        count(challengeId, ChallengeFields.PARTICIPANT_COUNT)

    /** Moves a joined attempt to playing. */
    fun start(challengeId: String, uid: String): DocumentWrite =
        DocumentWrite.set(
            ChallengePaths.attempt(challengeId, uid),
            AttemptStateField(AttemptState.PLAYING),
            SetMode.MERGE,
            transforms = listOf(FieldTransform.ServerTime(ChallengeFields.STARTED_AT)),
            precondition = EXISTS,
        )

    /**
     * The next lab's [stars] on [attempt] in [challenge]; the last lab finishes the attempt and
     * counts it on the challenge.
     */
    fun result(
        challenge: Challenge,
        attempt: FirestoreDocument<AttemptDocument>,
        stars: Int,
    ): List<DocumentWrite> {
        val after = attempt.data.withResult(stars, challenge.labCount)
        val finishing = after.state == AttemptState.FINISHED
        val fields =
            AttemptResultFields(after.stars, after.totalStars, after.completedLabs, after.state)
        val write =
            DocumentWrite.set(
                attempt.path,
                fields,
                SetMode.MERGE,
                transforms =
                    if (finishing) listOf(FieldTransform.ServerTime(ChallengeFields.FINISHED_AT))
                    else emptyList(),
                precondition = EXISTS,
            )
        return if (finishing) listOf(write, count(challenge.id, ChallengeFields.FINISHED_COUNT))
        else listOf(write)
    }

    /** The learner leaves before finishing; the challenge counts it. */
    fun withdraw(challengeId: String, uid: String): List<DocumentWrite> =
        listOf(
            DocumentWrite.set(
                ChallengePaths.attempt(challengeId, uid),
                AttemptStateField(AttemptState.WITHDRAWN),
                SetMode.MERGE,
                precondition = EXISTS,
            ),
            count(challengeId, ChallengeFields.WITHDRAWN_COUNT),
        )

    /** The creator cancels the challenge; the rules refuse once anyone has finished. */
    fun cancel(challengeId: String): DocumentWrite =
        DocumentWrite.set(
            ChallengePaths.challenge(challengeId),
            ChallengeStatusField(ChallengeStatus.CANCELLED),
            SetMode.MERGE,
            precondition = EXISTS,
        )

    /** A new invitation at [id]; [InvitationDocument.createdAt] is the server's. */
    fun newInvitation(id: String, invitation: InvitationDocument): DocumentWrite =
        DocumentWrite.set(
            ChallengePaths.invitation(id),
            invitation,
            transforms = listOf(FieldTransform.ServerTime(ChallengeFields.INVITATION_CREATED_AT)),
            precondition = NEW,
        )

    /**
     * Accepting [invitation] (as read): one use more, and a direct invitation becomes accepted. The
     * learner's [join] and [countJoin] go in the same commit.
     */
    fun useInvitation(invitation: FirestoreDocument<InvitationDocument>): DocumentWrite {
        val uses = listOf(FieldTransform.Increment(ChallengeFields.USES, 1))
        return if (invitation.data.recipientId == null)
            DocumentWrite.transform(invitation.path, uses, EXISTS)
        else
            DocumentWrite.set(
                invitation.path,
                InvitationStateField(InvitationState.ACCEPTED),
                SetMode.MERGE,
                transforms = uses,
                precondition = EXISTS,
            )
    }

    /** Declining or revoking: the invitation's state alone changes. */
    fun invitationState(id: String, state: InvitationState): DocumentWrite =
        DocumentWrite.set(
            ChallengePaths.invitation(id),
            InvitationStateField(state),
            SetMode.MERGE,
            precondition = EXISTS,
        )

    private fun count(challengeId: String, field: String): DocumentWrite =
        DocumentWrite.transform(
            ChallengePaths.challenge(challengeId),
            listOf(FieldTransform.Increment(field, 1)),
        )
}
