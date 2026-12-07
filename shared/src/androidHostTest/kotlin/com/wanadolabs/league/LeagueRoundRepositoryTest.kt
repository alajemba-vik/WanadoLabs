package com.wanadolabs.league

import com.russhwolf.settings.MapSettings
import com.wanadolabs.RecordedFollowUps
import com.wanadolabs.TestAuth
import com.wanadolabs.TestPacks
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.challenge.ChallengeLab
import com.wanadolabs.data.challenge.ChallengeScope
import com.wanadolabs.data.challenge.ChallengeSequence
import com.wanadolabs.data.league.LeagueException
import com.wanadolabs.data.league.LeaguePaths
import com.wanadolabs.data.league.LeaguePolicy
import com.wanadolabs.data.league.LeagueProblem
import com.wanadolabs.data.league.LeagueRole
import com.wanadolabs.data.league.LeagueRoundRepositoryImpl
import com.wanadolabs.data.league.RoundDocument
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.PackInfo
import com.wanadolabs.data.remote.PackSource
import com.wanadolabs.data.repository.ContentRepositoryImpl
import com.wanadolabs.league.LeagueServer.Companion.EARLIER
import com.wanadolabs.league.LeagueServer.Companion.LEAGUE
import com.wanadolabs.league.LeagueServer.Companion.ME
import com.wanadolabs.league.LeagueServer.Companion.NOW
import com.wanadolabs.league.LeagueServer.Companion.OTHER
import com.wanadolabs.league.LeagueServer.Companion.THIRD
import com.wanadolabs.league.LeagueServer.Companion.UPDATED
import com.wanadolabs.league.LeagueServer.Companion.clock
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray

/** Rounds, attempts, points and standings: what each step commits, and when it is refused. */
class LeagueRoundRepositoryTest {
    private val server = LeagueServer()
    private val followUps = RecordedFollowUps()
    private val content =
        ContentRepositoryImpl(DiskPacks, DiskPacks, PreferencesManager(MapSettings()))
    private val rounds =
        LeagueRoundRepositoryImpl(
            TestAuth.signedIn(ME),
            server.client,
            content,
            followUps,
            clock,
        )
    private val sequence =
        ChallengeSequence(
            ChallengeScope.ELECTRONICS,
            difficulty = 1,
            labs = listOf("01", "02", "03").map { ChallengeLab("electronics/p1/$it", 1) },
            seed = 7,
        )

    private fun round(
        id: String = ROUND,
        eligible: List<String> = listOf(ME, OTHER),
        openedAt: Instant = EARLIER,
        finishedCount: Int = 0,
    ) =
        server.put(
            LeaguePaths.round(LEAGUE, id),
            RoundDocument(1, sequence, eligible, 1, finishedCount, openedAt),
        )

    @Test
    fun theOwnerOpensTheNextRoundForEveryMemberNow() = runBlocking {
        server.league(roundCount = 1, activeRoundId = "earlier")
        round(id = "earlier", openedAt = NOW - 8.days)
        server.member(ME, LeagueRole.OWNER)
        server.member(OTHER)
        server.queries[LeaguePaths.MEMBERS] =
            listOf(LeaguePaths.member(LEAGUE, ME), LeaguePaths.member(LEAGUE, OTHER))
        server.afterCommit = {
            val opened = server.commits.last().first().path
            server.put(opened, RoundDocument(2, sequence, listOf(ME, OTHER), openedAt = NOW))
        }
        val opened = rounds.openRound(LEAGUE, ChallengeScope.HARDWARE, 2, 5).getOrThrow()

        val (round, league) = server.commits.single()
        assertEquals("exists=false", round.precondition)
        assertEquals(JsonPrimitive(2), round.field("number"))
        assertEquals(
            buildJsonArray {
                add(ME)
                add(OTHER)
            },
            round.field("eligible"),
        )
        assertEquals(listOf("openedAt"), round.serverTimes)
        assertEquals(JsonPrimitive(opened.id), league.field("activeRoundId"))
        assertEquals(mapOf("roundCount" to 1L), league.increments)
        assertEquals("updateTime=$UPDATED", league.precondition)
        val labs = round.field("sequence").toString()
        assertTrue(labs.contains("hardware/"), labs)
    }

    @Test
    fun aRoundOpensOnlyByTheOwnerOnceTheLastHasEnded() = runBlocking {
        server.league(owner = OTHER)
        assertEquals(LeagueProblem.NOT_OWNER, problemOf(rounds.openRound(LEAGUE, MIXED, 1, 3)))
        server.league(activeRoundId = ROUND)
        round()
        assertEquals(LeagueProblem.ROUND_ACTIVE, problemOf(rounds.openRound(LEAGUE, MIXED, 1, 3)))
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun startingEntersTheRoundThenStartsPlaying() = runBlocking {
        round()
        server.afterCommit = {
            server.attempt(ROUND, ME, AttemptState.JOINED)
            server.afterCommit = { server.attempt(ROUND, ME, AttemptState.PLAYING) }
        }
        val attempt = rounds.start(LEAGUE, ROUND).getOrThrow()

        val (entry, playing) = server.commits
        val (created, counted) = entry
        assertEquals(LeaguePaths.attempt(LEAGUE, ROUND, ME), created.path)
        assertEquals("exists=false", created.precondition)
        assertEquals(JsonPrimitive("joined"), created.field("state"))
        assertEquals(listOf("joinedAt"), created.serverTimes)
        assertEquals(mapOf("participantCount" to 1L), counted.increments)
        assertEquals(JsonPrimitive("playing"), playing.single().field("state"))
        assertEquals(listOf("startedAt"), playing.single().serverTimes)
        assertEquals(AttemptState.PLAYING, attempt.state)
    }

    @Test
    fun aLaterMemberJoinsTheRoundAsTheyEnter() = runBlocking {
        round(eligible = listOf(OTHER, THIRD))
        server.afterCommit = {
            server.attempt(ROUND, ME, AttemptState.JOINED)
            server.afterCommit = { server.attempt(ROUND, ME, AttemptState.PLAYING) }
        }
        rounds.start(LEAGUE, ROUND).getOrThrow()

        val counted = server.commits.first()[1]
        assertEquals(mapOf("participantCount" to 1L), counted.increments)
        assertTrue(counted.toString().contains("appendMissingElements"), counted.toString())
        assertTrue(counted.toString().contains(ME), counted.toString())
    }

    @Test
    fun endedRoundsCantBeEntered() = runBlocking {
        round(openedAt = NOW - LeaguePolicy.ROUND_TIME)
        assertEquals(LeagueProblem.ROUND_CLOSED, problemOf(rounds.start(LEAGUE, ROUND)))
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun aResultIsTheNextLabOnly() = runBlocking {
        round()
        server.attempt(ROUND, ME, AttemptState.PLAYING, listOf(3))
        rounds.submitResult(LEAGUE, ROUND, position = 1, stars = 2).getOrThrow()

        val result = server.commits.single().single()
        assertEquals(
            buildJsonArray {
                add(3)
                add(2)
            },
            result.field("stars"),
        )
        assertEquals(JsonPrimitive(5), result.field("totalStars"))
        assertEquals(JsonPrimitive(2), result.field("completedLabs"))
        assertEquals(JsonPrimitive("playing"), result.field("state"))
        assertEquals("updateTime=$UPDATED", result.precondition)
        assertTrue(result.serverTimes.isEmpty())
    }

    @Test
    fun finishingWritesThePointsOnceWithTheFinish() = runBlocking {
        round()
        server.member(ME, points = 4)
        server.attempt(ROUND, ME, AttemptState.PLAYING, listOf(3, 2))
        rounds.submitResult(LEAGUE, ROUND, position = 2, stars = 1).getOrThrow()

        val (attempt, round, points, member) = server.commits.single()
        assertEquals(JsonPrimitive("finished"), attempt.field("state"))
        assertEquals(listOf("finishedAt"), attempt.serverTimes)
        assertEquals(mapOf("finishedCount" to 1L), round.increments)
        assertEquals(LeaguePaths.points(LEAGUE, ROUND, ME), points.path)
        assertEquals("exists=false", points.precondition)
        // 5 for finishing and 1 for each of the 6 stars.
        assertEquals(JsonPrimitive(11), points.field("points"))
        assertEquals(JsonPrimitive(LeaguePaths.pointsId(ROUND, ME)), member.field("lastPointsId"))
        assertEquals(mapOf("points" to 11L), member.increments)
    }

    @Test
    fun aResultAlreadyRecordedIsNotSentAgain() = runBlocking {
        round()
        server.attempt(ROUND, ME, AttemptState.PLAYING, listOf(3, 2))
        assertEquals(listOf(3, 2), rounds.submitResult(LEAGUE, ROUND, 1, 2).getOrThrow().stars)
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun aResultLostInTransitCountsAsSent() = runBlocking {
        round()
        server.attempt(ROUND, ME, AttemptState.PLAYING, listOf(3))
        server.refuseCommit = "FAILED_PRECONDITION"
        server.afterCommit = { server.attempt(ROUND, ME, AttemptState.PLAYING, listOf(3, 2)) }
        assertEquals(listOf(3, 2), rounds.submitResult(LEAGUE, ROUND, 1, 2).getOrThrow().stars)
    }

    @Test
    fun resultsOutOfOrderOrTooLateAreRefused() = runBlocking {
        round()
        server.attempt(ROUND, ME, AttemptState.PLAYING, listOf(3, 2))
        assertEquals(
            LeagueProblem.OUT_OF_ORDER,
            problemOf(rounds.submitResult(LEAGUE, ROUND, 1, 1)),
        )
        assertEquals(
            LeagueProblem.OUT_OF_ORDER,
            problemOf(rounds.submitResult(LEAGUE, ROUND, 0, 2)),
        )
        server.attempt(ROUND, ME, AttemptState.JOINED)
        assertEquals(
            LeagueProblem.OUT_OF_ORDER,
            problemOf(rounds.submitResult(LEAGUE, ROUND, 0, 2)),
        )
        server.attempt(ROUND, ME, AttemptState.PLAYING, listOf(3))
        round(finishedCount = 2)
        assertEquals(
            LeagueProblem.ROUND_CLOSED,
            problemOf(rounds.submitResult(LEAGUE, ROUND, 1, 2)),
        )
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun roundStandingsShareAPlaceOnEqualResults() = runBlocking {
        server.attempt(ROUND, ME, AttemptState.FINISHED, listOf(3, 3, 2))
        server.attempt(ROUND, OTHER, AttemptState.FINISHED, listOf(2, 3, 3))
        server.attempt(ROUND, THIRD, AttemptState.PLAYING, listOf(3, 3))
        server.queries[LeaguePaths.ATTEMPTS] =
            listOf(ME, OTHER, THIRD).map { LeaguePaths.attempt(LEAGUE, ROUND, it) }
        val page = rounds.roundStandings(LEAGUE, ROUND).getOrThrow()

        assertEquals(listOf(1, 1, 3), page.entries.map { it.place })
        assertNull(page.next)
        val order = server.sentQueries.single()["orderBy"].toString()
        assertTrue(order.indexOf("completedLabs") < order.indexOf("totalStars"), order)
    }

    @Test
    fun readsByNonMembersAreRefusedAsNotAMember() = runBlocking {
        server.refused += LeaguePaths.attempt(LEAGUE, ROUND, OTHER)
        assertEquals(LeagueProblem.NOT_A_MEMBER, problemOf(rounds.attempt(LEAGUE, ROUND, OTHER)))
    }

    private fun problemOf(result: Result<*>): LeagueProblem =
        assertIs<LeagueException>(result.exceptionOrNull()).problem

    /** The real content packs, read from disk as if bundled. */
    private object DiskPacks : PackSource {
        override val bundled = true

        override suspend fun manifest(): String = TestPacks.text("manifest.json")

        override suspend fun file(pack: PackInfo, path: String): ByteArray =
            File(TestPacks.root, "${pack.id}/${pack.version}/$path").readBytes()
    }

    private companion object {
        const val ROUND = "round00000000000001"
        val MIXED = ChallengeScope.MIXED
    }
}
