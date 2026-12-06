package com.wanadolabs.league

import com.wanadolabs.RecordedFollowUps
import com.wanadolabs.TestAuth
import com.wanadolabs.TestFirestore
import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.data.league.LeagueDetails
import com.wanadolabs.data.league.LeagueEmblem
import com.wanadolabs.data.league.LeagueException
import com.wanadolabs.data.league.LeaguePaths
import com.wanadolabs.data.league.LeagueProblem
import com.wanadolabs.data.league.LeagueRepositoryImpl
import com.wanadolabs.data.league.LeagueRole
import com.wanadolabs.data.remote.firestore.RateLimits
import com.wanadolabs.data.remote.firestore.RateWindow
import com.wanadolabs.league.LeagueServer.Companion.EARLIER
import com.wanadolabs.league.LeagueServer.Companion.LEAGUE
import com.wanadolabs.league.LeagueServer.Companion.ME
import com.wanadolabs.league.LeagueServer.Companion.OTHER
import com.wanadolabs.league.LeagueServer.Companion.THIRD
import com.wanadolabs.league.LeagueServer.Companion.clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** Leagues and membership: what each change commits, and how refusals read. */
class LeagueRepositoryTest {
    private val server = LeagueServer()
    private val followUps = RecordedFollowUps()
    private val leagues =
        LeagueRepositoryImpl(TestAuth.signedIn(ME), server.client, followUps, clock)
    private val details = LeagueDetails("Spark Club", "Friday circuits", LeagueEmblem.BOLT)

    @Test
    fun creatingWritesTheLeagueItsOwnerAndTheRateCountTogether() = runBlocking {
        server.afterCommit = {
            val id = server.commits.last().first().path.substringAfterLast('/')
            server.league(id, memberCount = 1)
            server.member(ME, LeagueRole.OWNER, leagueId = id)
        }
        val created = leagues.create(details, memberLimit = 8).getOrThrow()

        val (league, owner, counted) = server.commits.single()
        assertTrue(league.path.startsWith("${LeaguePaths.LEAGUES}/"))
        assertEquals("exists=false", league.precondition)
        assertEquals(JsonPrimitive("league-bolt"), league.field("emblemId"))
        assertEquals(JsonPrimitive(1), league.field("memberCount"))
        assertEquals(JsonPrimitive(8), league.field("memberLimit"))
        assertEquals(JsonPrimitive(ME), league.field("memberChangeId"))
        assertEquals(JsonPrimitive("active"), league.field("status"))
        assertEquals(listOf("createdAt"), league.serverTimes)
        assertEquals("${league.path}/members/$ME", owner.path)
        assertEquals(JsonPrimitive("owner"), owner.field("role"))
        assertEquals(listOf("joinedAt"), owner.serverTimes)
        assertEquals(RateLimits.path(ME, "league"), counted.path)
        assertEquals(LeagueEmblem.BOLT, created.details.emblem)
    }

    @Test
    fun detailsAreCheckedBeforeAnyCall() = runBlocking {
        for ((name, description) in
            listOf(
                "Hi" to "",
                " Spark" to "",
                "Spark\nClub" to "",
                "Mail me@home" to "",
                "Spark Club" to "Call 0123456789",
                "Spark Club" to "See www.example.com",
            )) {
            val failure = leagues.create(details.copy(name = name, description = description), 8)
            val problem = assertIs<LeagueException>(failure.exceptionOrNull()).problem
            assertTrue(
                problem in listOf(LeagueProblem.NAME_INVALID, LeagueProblem.DESCRIPTION_INVALID)
            )
        }
        assertTrue(server.firestore.requests.isEmpty())
    }

    @Test
    fun aSpentWindowIsTheCreateLimitAndSignedOutIsSignInFirst() = runBlocking {
        server.put(RateLimits.path(ME, "league"), RateWindow(count = 3, start = EARLIER))
        assertEquals(LeagueProblem.CREATE_LIMIT, problemOf(leagues.create(details, 8)))
        assertTrue(server.commits.isEmpty())

        val signedOut =
            LeagueRepositoryImpl(TestAuth.signedOut, TestFirestore().client, followUps, clock)
        assertEquals(LeagueProblem.SIGN_IN_FIRST, problemOf(signedOut.create(details, 8)))
    }

    @Test
    fun aRefusedReadIsNotAMember() = runBlocking {
        server.refused += LeaguePaths.league(LEAGUE)
        assertEquals(LeagueProblem.NOT_A_MEMBER, problemOf(leagues.league(LEAGUE)))
    }

    @Test
    fun myLeaguesAsksForMyMembershipsAcrossLeagues() = runBlocking {
        server.league()
        server.member(ME)
        server.queries[LeaguePaths.MEMBERS] = listOf(LeaguePaths.member(LEAGUE, ME))
        val page = leagues.myLeagues().getOrThrow()

        assertEquals(listOf(LEAGUE), page.items.map { it.id })
        val query = server.sentQueries.single()
        // A collection group query: memberships in every league.
        assertEquals(JsonPrimitive(true), query["from"]!!.jsonArray[0].jsonObject["allDescendants"])
        assertTrue(query["where"].toString().contains(""""stringValue":"$ME""""))
    }

    @Test
    fun aMemberLeavesWithTheLeagueCountingOneFewer() = runBlocking {
        server.league(owner = OTHER)
        server.member(ME)
        leagues.leave(LEAGUE).getOrThrow()

        val (departure, league) = server.commits.single()
        assertTrue(departure.isDelete)
        assertEquals(LeaguePaths.member(LEAGUE, ME), departure.path)
        assertEquals("exists=true", departure.precondition)
        assertEquals(mapOf("memberCount" to -1L), league.increments)
        assertEquals(JsonPrimitive(ME), league.field("memberChangeId"))
        assertNull(league.field("ownerId"))
    }

    @Test
    fun anOwnerLeavingHandsTheLeagueToTheLongestStandingMember() = runBlocking {
        server.league(memberCount = 3)
        server.member(ME, LeagueRole.OWNER)
        server.member(OTHER)
        server.member(THIRD)
        server.queries[LeaguePaths.MEMBERS] =
            listOf(LeaguePaths.member(LEAGUE, ME), LeaguePaths.member(LEAGUE, OTHER))
        leagues.leave(LEAGUE).getOrThrow()

        val (departure, heir, league) = server.commits.single()
        assertEquals(LeaguePaths.member(LEAGUE, ME), departure.path)
        assertEquals(LeaguePaths.member(LEAGUE, OTHER), heir.path)
        assertEquals(JsonPrimitive("owner"), heir.field("role"))
        assertEquals(JsonPrimitive(OTHER), league.field("ownerId"))
        assertEquals(mapOf("memberCount" to -1L), league.increments)
        // The heir is the oldest member: the query sorts by joinedAt, oldest first.
        assertTrue(
            server.sentQueries.single()["orderBy"].toString().contains("joinedAt")
        ) // The new owner is told, in their own feed.
        val notice = followUps.notices.single()
        assertEquals(
            Triple(OTHER, ActivityCategory.LEAGUE_OWNERSHIP, LEAGUE),
            Triple(notice.recipientId, notice.category, notice.resourceId),
        )
    }

    @Test
    fun anOwnerWhoIsTheLastMemberClosesTheLeague() = runBlocking {
        server.league(memberCount = 1)
        server.member(ME, LeagueRole.OWNER)
        server.queries[LeaguePaths.MEMBERS] = listOf(LeaguePaths.member(LEAGUE, ME))
        leagues.leave(LEAGUE).getOrThrow()

        val (_, league) = server.commits.single()
        assertEquals(JsonPrimitive("closed"), league.field("status"))
        assertEquals(mapOf("memberCount" to -1L), league.increments)
    }

    @Test
    fun leavingAgainChangesNothing() = runBlocking {
        server.league(owner = OTHER)
        leagues.leave(LEAGUE).getOrThrow()
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun aLeaveWhoseAnswerWasLostStillSucceeds() = runBlocking {
        server.league(owner = OTHER)
        server.member(ME)
        server.refuseCommit = "ABORTED"
        server.afterCommit = { server.remove(LeaguePaths.member(LEAGUE, ME)) }
        assertTrue(leagues.leave(LEAGUE).isSuccess)
    }

    @Test
    fun onlyTheOwnerRemovesOrHandsOver() = runBlocking {
        server.league(owner = OTHER)
        server.member(ME)
        server.member(THIRD)
        assertEquals(LeagueProblem.NOT_OWNER, problemOf(leagues.remove(LEAGUE, THIRD)))
        assertEquals(LeagueProblem.NOT_OWNER, problemOf(leagues.transferOwnership(LEAGUE, THIRD)))
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun removingCountsTheRemovedMember() = runBlocking {
        server.league()
        server.member(ME, LeagueRole.OWNER)
        server.member(OTHER)
        leagues.remove(LEAGUE, OTHER).getOrThrow()

        val (removal, league) = server.commits.single()
        assertTrue(removal.isDelete)
        assertEquals(LeaguePaths.member(LEAGUE, OTHER), removal.path)
        assertEquals(JsonPrimitive(OTHER), league.field("memberChangeId"))
    }

    @Test
    fun handingOverSwapsBothRolesWithTheOwner() = runBlocking {
        server.league()
        server.member(ME, LeagueRole.OWNER)
        server.member(OTHER)
        leagues.transferOwnership(LEAGUE, OTHER).getOrThrow()

        val (league, heir, former) = server.commits.single()
        assertEquals(JsonPrimitive(OTHER), league.field("ownerId"))
        assertEquals(listOf("ownerId"), league.mask)
        assertEquals(JsonPrimitive("owner"), heir.field("role"))
        assertEquals(LeaguePaths.member(LEAGUE, ME), former.path)
        assertEquals(JsonPrimitive("member"), former.field("role"))
    }

    private fun problemOf(result: Result<*>): LeagueProblem =
        assertIs<LeagueException>(result.exceptionOrNull()).problem
}
