package com.wanadolabs.challenge

import com.wanadolabs.RecordedFollowUps
import com.wanadolabs.TestAuth
import com.wanadolabs.challenge.ChallengeFixtures.CHALLENGE
import com.wanadolabs.challenge.ChallengeFixtures.CHALLENGE_PATH
import com.wanadolabs.challenge.ChallengeFixtures.attempt
import com.wanadolabs.challenge.ChallengeFixtures.challenge
import com.wanadolabs.challenge.ChallengeFixtures.invitation
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.challenge.ChallengeException
import com.wanadolabs.data.challenge.ChallengeInvitationRepositoryImpl
import com.wanadolabs.data.challenge.ChallengeProblem
import com.wanadolabs.data.challenge.ChallengeStatus
import com.wanadolabs.data.challenge.InvitationState
import com.wanadolabs.data.invitation.InvitationException
import com.wanadolabs.data.invitation.InvitationProblem
import com.wanadolabs.data.remote.firestore.DocumentIds
import com.wanadolabs.data.remote.firestore.RateWindow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive

/** Challenge invitations against an in-memory Firestore: links, direct invitations, joining. */
class ChallengeInvitationRepositoryTest {
    private val server = FakeFirestore()
    private val token = DocumentIds.newToken()
    private val followUps = RecordedFollowUps()

    private fun repository(uid: String? = "u1") =
        ChallengeInvitationRepositoryImpl(
            uid?.let { TestAuth.signedIn(it) } ?: TestAuth.signedOut,
            server.client,
            followUps,
            ChallengeFixtures.clockAt(FakeFirestore.NOW),
        )

    @Test
    fun theCreatorMakesALinkWithThePreviewCountedAgainstTheDailyLimit() = runBlocking {
        server.put(CHALLENGE_PATH, challenge(participants = 1))

        val link = repository().createLink(CHALLENGE, maxUses = 3).getOrThrow()

        assertTrue(link.isLink)
        assertTrue(DocumentIds.isToken(link.id))
        assertEquals(InvitationState.ACTIVE, link.state)
        assertEquals(3, link.preview.labCount)
        assertEquals(2, server.commits.single().size)
        assertEquals(JsonPrimitive(1L), server.field("limits/u1/actions/challengeLink", "count"))
    }

    @Test
    fun onlyTheCreatorInvitesAndOnlyWithinTheLimits() = runBlocking {
        server.put(CHALLENGE_PATH, challenge(creator = "u2"))
        assertProblem(
            ChallengeProblem.NOT_CREATOR,
            repository().createLink(CHALLENGE, 1).exceptionOrNull(),
        )
        server.put(CHALLENGE_PATH, challenge(participants = 4))
        assertProblem(
            ChallengeProblem.FULL,
            repository().createLink(CHALLENGE, 1).exceptionOrNull(),
        )
        server.put(CHALLENGE_PATH, challenge(status = ChallengeStatus.CANCELLED))
        assertProblem(
            ChallengeProblem.CANCELLED,
            repository().createLink(CHALLENGE, 1).exceptionOrNull(),
        )
        server.put(CHALLENGE_PATH, challenge())
        server.put("limits/u1/actions/challengeLink", RateWindow(30, FakeFirestore.NOW))
        assertProblem(
            ChallengeProblem.LINK_LIMIT,
            repository().createLink(CHALLENGE, 1).exceptionOrNull(),
        )
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun aPreviewWorksSignedOutAndRefusesWhatCantBeUsed() = runBlocking {
        server.put("challengeInvitations/$token", invitation())
        assertEquals(CHALLENGE, repository(uid = null).preview(token).getOrThrow().challengeId)

        assertInvitationProblem(
            InvitationProblem.INVALID,
            repository(uid = null).preview("not a token").exceptionOrNull(),
        )
        assertInvitationProblem(
            InvitationProblem.INVALID,
            repository(uid = null).preview(DocumentIds.newToken()).exceptionOrNull(),
        )
        server.put("challengeInvitations/$token", invitation(state = InvitationState.REVOKED))
        assertInvitationProblem(
            InvitationProblem.REVOKED,
            repository(uid = null).preview(token).exceptionOrNull(),
        )
        server.put(
            "challengeInvitations/$token",
            invitation(createdAt = FakeFirestore.NOW - 8.days),
        )
        assertInvitationProblem(
            InvitationProblem.EXPIRED,
            repository(uid = null).preview(token).exceptionOrNull(),
        )
        server.put("challengeInvitations/$token", invitation(uses = 3))
        assertInvitationProblem(
            InvitationProblem.USED_UP,
            repository(uid = null).preview(token).exceptionOrNull(),
        )
    }

    @Test
    fun acceptingUsesTheInvitationJoinsAndCountsInOneCommitAndAgainChangesNothing() = runBlocking {
        server.put(CHALLENGE_PATH, challenge(participants = 1))
        server.put("challengeInvitations/$token", invitation())
        val repository = repository(uid = "u2")

        val attempt = repository.accept(token).getOrThrow()

        assertEquals(AttemptState.JOINED, attempt.state)
        assertEquals(token, attempt.invitationId)
        assertEquals(3, server.commits.single().size)
        assertEquals(JsonPrimitive(1L), server.field("challengeInvitations/$token", "uses"))
        assertEquals(JsonPrimitive(2L), server.field(CHALLENGE_PATH, "participantCount"))

        assertEquals(attempt, repository.accept(token).getOrThrow())
        assertEquals(1, server.commits.size)
    }

    @Test
    fun acceptingIsRefusedWithTheInvitationsReason() = runBlocking {
        assertInvitationProblem(
            InvitationProblem.SIGN_IN_FIRST,
            repository(uid = null).accept(token).exceptionOrNull(),
        )
        assertInvitationProblem(
            InvitationProblem.INVALID,
            repository(uid = "u2").accept(token).exceptionOrNull(),
        )
        val direct = "$CHALLENGE~u3"
        server.put("challengeInvitations/$direct", invitation(recipient = "u3"))
        assertInvitationProblem(
            InvitationProblem.NOT_FOR_YOU,
            repository(uid = "u2").accept(direct).exceptionOrNull(),
        )
        server.put(CHALLENGE_PATH, challenge(participants = 4))
        server.put("challengeInvitations/$token", invitation())
        assertInvitationProblem(
            InvitationProblem.CLOSED,
            repository(uid = "u2").accept(token).exceptionOrNull(),
        )
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun aDirectInvitationGoesOnlyToAPreviousOpponentOnce() = runBlocking {
        server.put(CHALLENGE_PATH, challenge(participants = 1, rematchOf = "PREVIOUS"))
        assertProblem(
            ChallengeProblem.RECIPIENT_NOT_ALLOWED,
            repository().invitePreviousOpponent(CHALLENGE, "u2").exceptionOrNull(),
        )
        server.put("challenges/PREVIOUS/attempts/u2", attempt("u2", AttemptState.FINISHED))

        val sent = repository().invitePreviousOpponent(CHALLENGE, "u2").getOrThrow()
        assertEquals("$CHALLENGE~u2", sent.id)
        assertEquals(InvitationState.PENDING, sent.state)
        assertEquals("u2", sent.recipientId)

        assertProblem(
            ChallengeProblem.ALREADY_INVITED,
            repository().invitePreviousOpponent(CHALLENGE, "u2").exceptionOrNull(),
        )
    }

    @Test
    fun aRefusedDirectInvitationNeverSaysWhy() = runBlocking {
        server.put(CHALLENGE_PATH, challenge(participants = 1))
        server.refuseCommits = "PERMISSION_DENIED"
        assertProblem(
            ChallengeProblem.RECIPIENT_UNAVAILABLE,
            repository().inviteLeagueMember(CHALLENGE, "LEAGUE", "u2").exceptionOrNull(),
        )
    }

    @Test
    fun theRecipientDeclinesAndTheCreatorRevokes() = runBlocking {
        val direct = "$CHALLENGE~u2"
        server.put("challengeInvitations/$direct", invitation(recipient = "u2"))
        assertEquals(
            InvitationState.DECLINED,
            repository(uid = "u2").decline(direct).getOrThrow().state,
        )
        assertEquals(InvitationState.REVOKED, repository().revoke(direct).getOrThrow().state)
        assertNull(repository(uid = "u2").directInvitation("OTHER").getOrThrow())
    }

    private fun assertProblem(expected: ChallengeProblem, error: Throwable?) {
        assertEquals(expected, assertIs<ChallengeException>(error).problem)
    }

    private fun assertInvitationProblem(expected: InvitationProblem, error: Throwable?) {
        assertEquals(expected, assertIs<InvitationException>(error).problem)
    }
}
