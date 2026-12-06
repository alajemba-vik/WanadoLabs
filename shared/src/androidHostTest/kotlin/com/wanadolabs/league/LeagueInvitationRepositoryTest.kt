package com.wanadolabs.league

import com.wanadolabs.RecordedFollowUps
import com.wanadolabs.TestAuth
import com.wanadolabs.data.invitation.InvitationException
import com.wanadolabs.data.invitation.InvitationProblem
import com.wanadolabs.data.league.LeagueException
import com.wanadolabs.data.league.LeagueInvitationRepositoryImpl
import com.wanadolabs.data.league.LeagueInvitationState
import com.wanadolabs.data.league.LeaguePaths
import com.wanadolabs.data.league.LeaguePolicy
import com.wanadolabs.data.league.LeagueProblem
import com.wanadolabs.data.remote.firestore.DocumentIds
import com.wanadolabs.data.remote.firestore.RateLimits
import com.wanadolabs.league.LeagueServer.Companion.LEAGUE
import com.wanadolabs.league.LeagueServer.Companion.ME
import com.wanadolabs.league.LeagueServer.Companion.NOW
import com.wanadolabs.league.LeagueServer.Companion.OTHER
import com.wanadolabs.league.LeagueServer.Companion.THIRD
import com.wanadolabs.league.LeagueServer.Companion.clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** League invitations: joining in one commit, idempotent retries, and each refusal's reason. */
class LeagueInvitationRepositoryTest {
    private val server = LeagueServer()
    private val followUps = RecordedFollowUps()
    private val invitations =
        LeagueInvitationRepositoryImpl(TestAuth.signedIn(ME), server.client, followUps, clock)
    private val token = "AbCdEfGhIjKlMnOpQrStUv"

    /** The league as the learner sees it once they are in. */
    private fun joined() {
        server.league(owner = OTHER)
        server.member(ME)
    }

    @Test
    fun joiningUsesTheLinkCreatesTheMembershipAndCountsTheMember() = runBlocking {
        server.invitation(token, uses = 2)
        server.afterCommit = ::joined
        val league = invitations.accept(token).getOrThrow()

        val (used, member, counted) = server.commits.single()
        assertEquals(LeaguePaths.invitation(token), used.path)
        assertEquals(mapOf("uses" to 1L), used.increments)
        assertEquals(LeaguePaths.member(LEAGUE, ME), member.path)
        assertEquals("exists=false", member.precondition)
        assertEquals(JsonPrimitive("member"), member.field("role"))
        assertEquals(JsonPrimitive(token), member.field("invitation"))
        assertEquals(listOf("joinedAt"), member.serverTimes)
        assertEquals(LeaguePaths.league(LEAGUE), counted.path)
        assertEquals(mapOf("memberCount" to 1L), counted.increments)
        assertEquals(JsonPrimitive(ME), counted.field("memberChangeId"))
        assertEquals(LEAGUE, league.id)
    }

    @Test
    fun acceptingADirectInvitationMarksItAccepted() = runBlocking {
        val id = LeaguePaths.directInvitationId(LEAGUE, ME)
        server.invitation(id, LeagueInvitationState.PENDING, maxUses = 1, recipient = ME)
        server.afterCommit = ::joined
        invitations.accept(id).getOrThrow()

        val used = server.commits.single().first()
        assertEquals(JsonPrimitive("accepted"), used.field("state"))
        assertEquals(mapOf("uses" to 1L), used.increments)
    }

    @Test
    fun acceptingAgainOnceAMemberJoinsNothing() = runBlocking {
        server.invitation(token)
        joined()
        assertEquals(LEAGUE, invitations.accept(token).getOrThrow().id)
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun aJoinWhoseAnswerWasLostStillSucceeds() = runBlocking {
        server.invitation(token)
        server.refuseCommit = "PERMISSION_DENIED"
        server.afterCommit = ::joined
        assertEquals(LEAGUE, invitations.accept(token).getOrThrow().id)
    }

    @Test
    fun aRefusedJoinWithAGoodInvitationMeansTheLeagueIsClosed() = runBlocking {
        server.invitation(token)
        server.refuseCommit = "PERMISSION_DENIED"
        assertEquals(InvitationProblem.CLOSED, problemOf(invitations.accept(token)))
    }

    @Test
    fun unusableInvitationsSayWhy() = runBlocking {
        val expired = NOW - LeaguePolicy.INVITATION_TIME
        val cases =
            listOf(
                InvitationProblem.REVOKED to
                    {
                        server.invitation(token, LeagueInvitationState.REVOKED)
                    },
                InvitationProblem.EXPIRED to { server.invitation(token, createdAt = expired) },
                InvitationProblem.USED_UP to { server.invitation(token, uses = 5, maxUses = 5) },
                InvitationProblem.NOT_FOR_YOU to
                    {
                        server.invitation(token, LeagueInvitationState.PENDING, recipient = THIRD)
                    },
            )
        for ((problem, setUp) in cases) {
            setUp()
            assertEquals(problem, problemOf(invitations.accept(token)))
        }
        server.remove(LeaguePaths.invitation(token))
        assertEquals(InvitationProblem.INVALID, problemOf(invitations.accept(token)))
        assertEquals(InvitationProblem.INVALID, problemOf(invitations.preview("not a token")))
        assertTrue(server.commits.isEmpty())

        val signedOut =
            LeagueInvitationRepositoryImpl(TestAuth.signedOut, server.client, followUps, clock)
        assertEquals(InvitationProblem.SIGN_IN_FIRST, problemOf(signedOut.accept(token)))
    }

    @Test
    fun theOwnerMakesALinkShowingTheLeague() = runBlocking {
        server.league()
        server.afterCommit = {
            val id = server.commits.last().first().path.substringAfterLast('/')
            server.invitation(id, inviter = ME)
        }
        invitations.createLink(LEAGUE, maxUses = 4).getOrThrow()

        val (link, counted) = server.commits.single()
        val id = link.path.removePrefix("${LeaguePaths.INVITATIONS}/")
        assertTrue(DocumentIds.isToken(id))
        assertEquals("exists=false", link.precondition)
        assertEquals(JsonPrimitive("active"), link.field("state"))
        assertEquals(JsonPrimitive(4), link.field("maxUses"))
        assertEquals(JsonPrimitive(0), link.field("uses"))
        val preview = buildJsonObject {
            put("name", "Spark Club")
            put("emblemId", "league-bolt")
            put("description", "Friday circuits")
            put("memberCount", 2)
        }
        assertEquals(preview, link.field("preview"))
        assertEquals(RateLimits.path(ME, "leagueInvite"), counted.path)
    }

    @Test
    fun onlyTheOwnerOfALeagueWithRoomInvites() = runBlocking {
        server.league(owner = OTHER)
        assertEquals(LeagueProblem.NOT_OWNER, leagueProblemOf(invitations.createLink(LEAGUE, 2)))
        server.league(memberCount = 10, memberLimit = 10)
        assertEquals(LeagueProblem.FULL, leagueProblemOf(invitations.createLink(LEAGUE, 2)))
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun aDirectInvitationNamesTheChallengeThatPermitsIt() = runBlocking {
        server.league()
        val id = LeaguePaths.directInvitationId(LEAGUE, THIRD)
        server.afterCommit = {
            server.invitation(id, LeagueInvitationState.PENDING, recipient = THIRD, inviter = ME)
        }
        invitations.invite(LEAGUE, THIRD, challengeId = "challenge1").getOrThrow()

        val direct = server.commits.single().first()
        assertEquals(LeaguePaths.invitation(id), direct.path)
        assertEquals(JsonPrimitive(THIRD), direct.field("recipientId"))
        assertEquals(JsonPrimitive("challenge1"), direct.field("viaChallengeId"))
        assertEquals(JsonPrimitive("pending"), direct.field("state"))
        assertEquals(JsonPrimitive(1), direct.field("maxUses"))
    }

    @Test
    fun directInvitationRefusalsAreWordedWithoutSayingWhy() = runBlocking {
        server.league()
        server.refuseCommit = "PERMISSION_DENIED"
        assertEquals(
            LeagueProblem.CANNOT_INVITE,
            leagueProblemOf(invitations.invite(LEAGUE, THIRD, "challenge1")),
        )
        val declined = LeaguePaths.directInvitationId(LEAGUE, THIRD)
        server.invitation(declined, LeagueInvitationState.DECLINED, recipient = THIRD)
        assertEquals(
            LeagueProblem.CANNOT_INVITE,
            leagueProblemOf(invitations.invite(LEAGUE, THIRD, "challenge1")),
        )
        server.member(THIRD)
        assertEquals(
            LeagueProblem.ALREADY_MEMBER,
            leagueProblemOf(invitations.invite(LEAGUE, THIRD, "challenge1")),
        )
    }

    @Test
    fun declineAndRevokeChangeOnlyTheState() = runBlocking {
        val id = LeaguePaths.directInvitationId(LEAGUE, ME)
        server.invitation(id, LeagueInvitationState.PENDING, recipient = ME)
        invitations.decline(id).getOrThrow()
        server.invitation(token, inviter = ME)
        invitations.revoke(token).getOrThrow()

        val (declined, revoked) = server.commits.map { it.single() }
        assertEquals(listOf("state"), declined.mask)
        assertEquals(JsonPrimitive("declined"), declined.field("state"))
        assertEquals(listOf("state"), revoked.mask)
        assertEquals(JsonPrimitive("revoked"), revoked.field("state"))
    }

    @Test
    fun receivedAsksForMyPendingInvitationsThatStillWork() = runBlocking {
        invitations.received().getOrThrow()
        val where = server.sentQueries.single()["where"].toString()
        assertTrue(where.contains(""""fieldPath":"recipientId""""))
        assertTrue(where.contains(""""stringValue":"pending""""))
        val oldestLive = NOW - LeaguePolicy.INVITATION_TIME
        assertTrue(where.contains(""""timestampValue":"$oldestLive""""))
    }

    private fun problemOf(result: Result<*>): InvitationProblem =
        assertIs<InvitationException>(result.exceptionOrNull()).problem

    private fun leagueProblemOf(result: Result<*>): LeagueProblem =
        assertIs<LeagueException>(result.exceptionOrNull()).problem
}
