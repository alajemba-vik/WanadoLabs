package com.wanadolabs.challenge

import com.russhwolf.settings.MapSettings
import com.wanadolabs.RecordedFollowUps
import com.wanadolabs.TestAuth
import com.wanadolabs.challenge.ChallengeFixtures.CHALLENGE
import com.wanadolabs.challenge.ChallengeFixtures.CHALLENGE_PATH
import com.wanadolabs.challenge.ChallengeFixtures.attempt
import com.wanadolabs.challenge.ChallengeFixtures.challenge
import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.data.challenge.AttemptState
import com.wanadolabs.data.challenge.ChallengeException
import com.wanadolabs.data.challenge.ChallengeKind
import com.wanadolabs.data.challenge.ChallengeProblem
import com.wanadolabs.data.challenge.ChallengeRepositoryImpl
import com.wanadolabs.data.challenge.ChallengeScope
import com.wanadolabs.data.challenge.ChallengeStatus
import com.wanadolabs.data.challenge.PendingResult
import com.wanadolabs.data.challenge.RematchMode
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.progression.RewardClaim
import com.wanadolabs.data.remote.NetworkException
import com.wanadolabs.data.remote.firestore.RateWindow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Challenges against an in-memory Firestore: what each operation writes, and its problems. */
class ChallengeRepositoryTest {
    private val server = FakeFirestore()
    private val prefs = PreferencesManager(MapSettings())
    private val followUps = RecordedFollowUps()

    private fun repository(uid: String? = "u1") = runBlocking {
        ChallengeRepositoryImpl(
            uid?.let { TestAuth.signedIn(it) } ?: TestAuth.signedOut,
            server.client,
            ChallengeFixtures.content(),
            prefs,
            followUps,
            ChallengeFixtures.clockAt(FakeFirestore.NOW),
        )
    }

    private val mine = "$CHALLENGE_PATH/attempts/u1"

    @Test
    fun aFriendlyChallengeDrawsOfficialLabsToo() = runBlocking {
        val challenge =
            repository()
                .create(ChallengeScope.HARDWARE, 1, 3, 2, ChallengeKind.FRIENDLY)
                .getOrThrow()

        assertEquals(ChallengeKind.FRIENDLY, challenge.kind)
        assertEquals(null, challenge.rematchOf)
        assertTrue(challenge.sequence.labs.all { it.id.startsWith("hardware/") })
    }

    @Test
    fun creatingWritesTheChallengeTheCreatorsAttemptAndTheDailyCountInOneCommit() = runBlocking {
        val challenge =
            repository().create(ChallengeScope.ELECTRONICS, 2, 5, maxParticipants = 2).getOrThrow()

        val writes = server.commits.single()
        assertEquals(3, writes.size)
        assertEquals(ChallengeKind.RANKED, challenge.kind)
        assertEquals(5, challenge.labCount)
        assertEquals(1, challenge.participantCount)
        assertEquals(FakeFirestore.NOW, challenge.createdAt)
        assertTrue(challenge.sequence.labs.all { it.id.startsWith("electronics/") })
        val attempt = "challenges/${challenge.id}/attempts/u1"
        assertEquals(JsonPrimitive("joined"), server.field(attempt, "state"))
        assertEquals(JsonArray(emptyList()), server.field(attempt, "stars"))
        assertEquals(JsonPrimitive(1L), server.field("limits/u1/actions/challenge", "count"))
        // New documents only: a retry can never overwrite them.
        assertEquals(
            listOf(false, false),
            writes.take(2).map {
                it.getValue("currentDocument")
                    .jsonObject
                    .getValue("exists")
                    .jsonPrimitive
                    .content
                    .toBoolean()
            },
        )
    }

    @Test
    fun aSpentDailyLimitAndAShortCatalogAreToldBeforeWriting() = runBlocking {
        server.put("limits/u1/actions/challenge", RateWindow(10, FakeFirestore.NOW))
        assertProblem(
            ChallengeProblem.CHALLENGE_LIMIT,
            repository().create(ChallengeScope.ELECTRONICS, 1, 3, 2).exceptionOrNull(),
        )
        server.documents.clear()
        // PC Hardware's first chapter has four labs.
        assertProblem(
            ChallengeProblem.NOT_ENOUGH_LABS,
            repository().create(ChallengeScope.HARDWARE, 1, 5, 2).exceptionOrNull(),
        )
        assertProblem(
            ChallengeProblem.SIGN_IN_FIRST,
            repository(uid = null).create(ChallengeScope.MIXED, 1, 3, 2).exceptionOrNull(),
        )
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun playingStartsAJoinedAttemptAndResultsFinishItInOrder() = runBlocking {
        server.put(CHALLENGE_PATH, challenge())
        server.put(mine, attempt("u1", AttemptState.JOINED))
        server.put("$CHALLENGE_PATH/attempts/u2", attempt("u2", AttemptState.PLAYING, listOf(3)))
        server.queryResult = listOf(mine, "$CHALLENGE_PATH/attempts/u2")
        val repository = repository()

        val play = repository.play(CHALLENGE).getOrThrow()
        assertEquals(AttemptState.PLAYING, play.attempt.state)
        assertEquals(0, play.position)

        repository.submitResult(CHALLENGE, 0, 3).getOrThrow()
        assertProblem(
            ChallengeProblem.OUT_OF_ORDER,
            repository.submitResult(CHALLENGE, 2, 1).exceptionOrNull(),
        )
        repository.submitResult(CHALLENGE, 1, 2).getOrThrow()
        val finished = repository.submitResult(CHALLENGE, 2, 1).getOrThrow()

        assertEquals(AttemptState.FINISHED, finished.state)
        assertEquals(listOf(3, 2, 1), finished.stars)
        assertEquals(FakeFirestore.NOW, finished.finishedAt)
        assertEquals(JsonPrimitive(6L), server.field(mine, "totalStars"))
        assertEquals(JsonPrimitive(1L), server.field(CHALLENGE_PATH, "finishedCount"))
        // Only the last result counts the finish on the challenge, in the same commit.
        assertEquals(listOf(1, 1, 1, 2), server.commits.map { it.size })
        assertTrue(repository.pendingResults(CHALLENGE).isEmpty())
        // Every result counts the day; the ranked finish pays its XP and tells the other player.
        assertEquals(
            listOf<RewardClaim?>(null, null, RewardClaim.Challenge(CHALLENGE, 3)),
            followUps.labsPlayed,
        )
        assertEquals(listOf("u2"), followUps.notices.map { it.recipientId })
        assertEquals(ActivityCategory.CHALLENGE_COMPLETED, followUps.notices.single().category)
    }

    @Test
    fun aResultPlayedOfflineIsKeptAndSentLater() = runBlocking {
        server.put(CHALLENGE_PATH, challenge())
        server.put(mine, attempt("u1"))
        val repository = repository()

        server.offline = true
        assertIs<NetworkException>(repository.submitResult(CHALLENGE, 0, 2).exceptionOrNull())
        assertIs<NetworkException>(repository.submitResult(CHALLENGE, 1, 3).exceptionOrNull())
        assertEquals(
            listOf(PendingResult(CHALLENGE, 0, 2), PendingResult(CHALLENGE, 1, 3)),
            repository.pendingResults(CHALLENGE),
        )

        server.offline = false
        repository.syncPending().getOrThrow()
        assertEquals(JsonPrimitive(2L), server.field(mine, "completedLabs"))
        assertTrue(repository.pendingResults(CHALLENGE).isEmpty())
    }

    @Test
    fun aResultTheServerAlreadyHoldsCountsAsSentNotTwice() = runBlocking {
        server.put(CHALLENGE_PATH, challenge())
        // The first send reached the server; its reply was lost, so the device still keeps it.
        server.put(mine, attempt("u1", stars = listOf(2)))
        val repository = repository()

        val attempt = repository.submitResult(CHALLENGE, 0, 2).getOrThrow()

        assertEquals(listOf(2), attempt.stars)
        assertTrue(server.commits.isEmpty())
        assertTrue(repository.pendingResults(CHALLENGE).isEmpty())
    }

    @Test
    fun aResultForAClosedChallengeIsDroppedWithItsReason() = runBlocking {
        server.put(CHALLENGE_PATH, challenge(createdAt = FakeFirestore.NOW - 8.days))
        server.put(mine, attempt("u1"))
        val repository = repository()

        assertProblem(
            ChallengeProblem.EXPIRED,
            repository.submitResult(CHALLENGE, 0, 3).exceptionOrNull(),
        )
        assertTrue(repository.pendingResults(CHALLENGE).isEmpty())
        assertTrue(server.commits.isEmpty())
    }

    @Test
    fun withdrawingCountsOnTheChallengeAndFinishedAttemptsStay() = runBlocking {
        server.put(CHALLENGE_PATH, challenge())
        server.put(mine, attempt("u1", stars = listOf(3)))
        val repository = repository()

        assertEquals(AttemptState.WITHDRAWN, repository.withdraw(CHALLENGE).getOrThrow().state)
        assertEquals(JsonPrimitive(1L), server.field(CHALLENGE_PATH, "withdrawnCount"))

        server.put(mine, attempt("u1", AttemptState.FINISHED, listOf(3, 3, 3)))
        assertProblem(
            ChallengeProblem.ALREADY_FINISHED,
            repository.withdraw(CHALLENGE).exceptionOrNull(),
        )
    }

    @Test
    fun standingsBreakATieOnStarsByTheFasterTotalTime() = runBlocking {
        server.put(CHALLENGE_PATH, challenge(participants = 4))
        val stars = listOf(3, 3, 2)
        fun finished(uid: String, minutes: Int) =
            attempt(uid, AttemptState.FINISHED, stars)
                .copy(finishedAt = FakeFirestore.NOW + minutes.minutes)
        server.put("$CHALLENGE_PATH/attempts/slow", finished("slow", 6))
        server.put("$CHALLENGE_PATH/attempts/fast", finished("fast", 4))
        server.put("$CHALLENGE_PATH/attempts/twin", finished("twin", 4))
        server.put("$CHALLENGE_PATH/attempts/c", attempt("c", stars = listOf(3)))
        // Firestore orders by labs and stars only; the app puts the faster first.
        server.queryResult =
            listOf("slow", "fast", "c", "twin").map { "$CHALLENGE_PATH/attempts/$it" }

        val page = repository().standings(CHALLENGE).getOrThrow()

        assertEquals(
            listOf("fast" to 1, "twin" to 1, "slow" to 3, "c" to 4),
            page.standings.map { it.attempt.uid to it.place },
        )
        assertEquals(4.minutes, page.standings.first().attempt.time)
        assertNull(page.next)
    }

    @Test
    fun historyListsChallengesOnlyAndReadsThemInOneRoundTrip() = runBlocking {
        server.put(CHALLENGE_PATH, challenge())
        server.put(mine, attempt("u1"))
        server.put("leagues/L/rounds/R/attempts/u1", attempt("u1"))
        server.queryResult = listOf(mine, "leagues/L/rounds/R/attempts/u1")

        val page = repository().history().getOrThrow()

        assertEquals(listOf(CHALLENGE), page.items.map { it.challenge.id })
        assertTrue(server.requests.last().url.toString().endsWith(":batchGet"))
    }

    @Test
    fun aFriendlyReplayKeepsTheSequenceAndNeverChangesTheFirst() = runBlocking {
        server.put(CHALLENGE_PATH, challenge(finished = 2))
        server.put(mine, attempt("u1", AttemptState.FINISHED, listOf(3, 3, 3)))
        val before = server.documents.getValue(CHALLENGE_PATH)

        val replay = repository().rematch(CHALLENGE, RematchMode.FRIENDLY_REPLAY).getOrThrow()

        assertEquals(ChallengeKind.FRIENDLY, replay.kind)
        assertEquals(ChallengeFixtures.SEQUENCE, replay.sequence)
        assertEquals(CHALLENGE, replay.rematchOf)
        assertEquals(before, server.documents.getValue(CHALLENGE_PATH))
    }

    @Test
    fun onlyTheCreatorCancelsAndOnlyBeforeAnyResult() = runBlocking {
        server.put(CHALLENGE_PATH, challenge(creator = "u2"))
        assertProblem(
            ChallengeProblem.NOT_CREATOR,
            repository().cancel(CHALLENGE).exceptionOrNull(),
        )

        server.put(CHALLENGE_PATH, challenge(finished = 1))
        assertProblem(
            ChallengeProblem.HAS_RESULTS,
            repository().cancel(CHALLENGE).exceptionOrNull(),
        )

        server.put(CHALLENGE_PATH, challenge())
        assertEquals(ChallengeStatus.CANCELLED, repository().cancel(CHALLENGE).getOrThrow().status)
        assertEquals(1, server.commits.single().size)
    }

    private fun assertProblem(expected: ChallengeProblem, error: Throwable?) {
        assertEquals(expected, assertIs<ChallengeException>(error).problem)
    }
}
