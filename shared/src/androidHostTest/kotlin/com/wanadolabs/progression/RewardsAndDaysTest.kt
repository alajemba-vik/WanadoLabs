package com.wanadolabs.progression

import com.russhwolf.settings.MapSettings
import com.wanadolabs.TestAuth
import com.wanadolabs.data.identity.ProfileException
import com.wanadolabs.data.identity.ProfileProblem
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.progression.LearnerDay
import com.wanadolabs.data.progression.ProgressDocument
import com.wanadolabs.data.progression.ProgressionRepositoryImpl
import com.wanadolabs.data.progression.RewardClaim
import com.wanadolabs.data.progression.RewardDocument
import com.wanadolabs.data.progression.RewardLedger
import com.wanadolabs.data.progression.RewardOutcome
import com.wanadolabs.data.progression.Streak
import com.wanadolabs.data.progression.StreakDocument
import com.wanadolabs.data.remote.firestore.RateWindow
import com.wanadolabs.identity.FixedClock
import com.wanadolabs.identity.StoredDocuments
import com.wanadolabs.identity.assertProblem
import com.wanadolabs.identity.incrementOf
import com.wanadolabs.identity.writePath
import com.wanadolabs.identity.writtenFields
import com.wanadolabs.progression.ProgressionRepositoryTest.Companion.IDLE
import com.wanadolabs.progression.ProgressionRepositoryTest.Companion.NOW
import com.wanadolabs.progression.ProgressionRepositoryTest.Companion.PROGRESS
import com.wanadolabs.progression.ProgressionRepositoryTest.Companion.TODAY
import com.wanadolabs.progression.ProgressionRepositoryTest.Companion.UID
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive

/** The functions other features call: rewards for their results, and counting an active day. */
class RewardsAndDaysTest {
    private val documents = StoredDocuments()
    private val clock = FixedClock(NOW)
    private var deviceOffset: Duration = Duration.ZERO

    private val progression =
        ProgressionRepositoryImpl(
            TestAuth.signedIn(UID),
            documents.client,
            PreferencesManager(MapSettings()),
            CatalogOnlyContent(emptyList(), packVersion = 1),
            IDLE,
            clock,
        ) {
            deviceOffset
        }

    /** A learner with identity set up: claims wait until there is a progression record. */
    private fun storeProgress() =
        documents.put(PROGRESS, ProgressDocument(0, NOW - 30.days, StreakDocument()))

    @Test
    fun aRankedChallengePaysPerLabAndCountsAgainstTheDailyLimit() = runBlocking {
        storeProgress()
        val outcome = progression.reward(RewardClaim.Challenge("c1", labCount = 5)).getOrThrow()

        assertEquals(RewardOutcome.GRANTED, outcome)
        val writes = documents.commits.single()
        assertEquals(
            listOf(
                "$PROGRESS/rewards/challenge~c1",
                "profiles/$UID",
                "limits/$UID/actions/challengeXp",
            ),
            writes.map { it.writePath },
        )
        assertEquals(JsonPrimitive("challenge"), writes[0].writtenFields["source"])
        assertEquals(JsonPrimitive(50), writes[0].writtenFields["xp"])
        assertEquals(50L, writes[1].incrementOf("xp"))
    }

    @Test
    fun aRewardIsPaidOnce() = runBlocking {
        storeProgress()
        documents.put(
            "$PROGRESS/rewards/community~lab1",
            RewardDocument("community", "lab1", 10),
        )
        val outcome = progression.reward(RewardClaim.CommunityLab("lab1")).getOrThrow()
        assertEquals(RewardOutcome.ALREADY_GRANTED, outcome)
        assertTrue(documents.commits.isEmpty())

        // Paid by another device between the check and the commit.
        documents.onNextCommit {
            documents.put(
                "$PROGRESS/rewards/community~lab2",
                RewardDocument("community", "lab2", 10),
            )
        }
        documents.failNextCommit(HttpStatusCode.Conflict, "ALREADY_EXISTS")
        assertEquals(
            RewardOutcome.ALREADY_GRANTED,
            progression.reward(RewardClaim.CommunityLab("lab2")).getOrThrow(),
        )
    }

    @Test
    fun theDailyLimitIsCheckedBeforeSending() = runBlocking {
        storeProgress()
        documents.put("limits/$UID/actions/challengeXp", RateWindow(3, NOW - 1.hours))
        val outcome = progression.reward(RewardClaim.Challenge("c2", labCount = 3)).getOrThrow()
        assertEquals(RewardOutcome.DAILY_LIMIT_REACHED, outcome)
        assertTrue(documents.commits.isEmpty())
    }

    @Test
    fun aRewardWithoutAProfileWaitsForIdentitySetup() = runBlocking {
        storeProgress()
        documents.failNextCommit(HttpStatusCode.NotFound, "NOT_FOUND")
        val claim = RewardClaim.Challenge("c3", labCount = 3)
        assertEquals(RewardOutcome.PENDING, progression.reward(claim).getOrThrow())
        val problem = progression.syncProblem
        assertEquals(ProfileProblem.NOT_SET_UP, (problem as? ProfileException)?.problem)
        assertEquals(listOf<RewardClaim>(claim), progression.pendingRewards)
    }

    @Test
    fun aModeratorsApprovalPaysTheContribution() {
        val writes = RewardLedger.contributionWrites("author", "lab9")
        assertEquals(
            listOf("progress/author/rewards/contribution~lab9", "profiles/author"),
            writes.map { it.path },
        )
    }

    @Test
    fun anActiveDayIsCountedOnce() = runBlocking {
        documents.put(PROGRESS, ProgressDocument(0, NOW, StreakDocument(2, 5, TODAY - 1)))
        assertEquals(Streak(3, 5, TODAY), progression.recordActiveDay().getOrThrow())
        assertEquals(
            listOf("$PROGRESS/days/$TODAY", PROGRESS),
            documents.commits.single().map { it.writePath },
        )

        documents.put(PROGRESS, ProgressDocument(0, NOW, StreakDocument(3, 5, TODAY)))
        assertEquals(Streak(3, 5, TODAY), progression.recordActiveDay().getOrThrow())
        assertEquals(1, documents.commits.size)
    }

    @Test
    fun theOffsetFollowsTheDeviceBeforeTheDayIsCounted() = runBlocking {
        deviceOffset = 1.hours
        documents.put(PROGRESS, ProgressDocument(0, NOW - 8.days, StreakDocument()))
        progression.recordActiveDay().getOrThrow()

        val (offsetMove, dayCount) = documents.commits
        assertEquals(JsonPrimitive(60), offsetMove.single().writtenFields["utcOffsetMinutes"])
        assertEquals("$PROGRESS/days/${LearnerDay.of(NOW, Duration.ZERO)}", dayCount[0].writePath)
    }

    @Test
    fun withoutIdentityNoDayIsCounted() = runBlocking {
        assertProblem(ProfileProblem.NOT_SET_UP) { progression.recordActiveDay().getOrThrow() }
    }
}
