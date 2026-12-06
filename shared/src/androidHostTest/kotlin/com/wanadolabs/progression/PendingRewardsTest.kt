package com.wanadolabs.progression

import com.russhwolf.settings.MapSettings
import com.wanadolabs.TestAuth
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.progression.ProgressDocument
import com.wanadolabs.data.progression.ProgressionRepositoryImpl
import com.wanadolabs.data.progression.RewardClaim
import com.wanadolabs.data.progression.RewardDocument
import com.wanadolabs.data.progression.RewardOutcome
import com.wanadolabs.data.progression.StreakDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.RateWindow
import com.wanadolabs.data.repository.ProgressRepositoryImpl
import com.wanadolabs.identity.FixedClock
import com.wanadolabs.identity.StoredDocuments
import com.wanadolabs.identity.writePath
import com.wanadolabs.progression.ProgressionRepositoryTest.Companion.IDLE
import com.wanadolabs.progression.ProgressionRepositoryTest.Companion.NOW
import com.wanadolabs.progression.ProgressionRepositoryTest.Companion.PROGRESS
import com.wanadolabs.progression.ProgressionRepositoryTest.Companion.UID
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.runBlocking

/**
 * Reward claims in the outbox: kept on the device until the server answers them for good, sent in
 * order at the next sync, and kept per account.
 */
class PendingRewardsTest {
    private val documents = StoredDocuments()
    private val prefs = PreferencesManager(MapSettings())

    private fun progression(uid: String = UID) =
        ProgressionRepositoryImpl(
            TestAuth.signedIn(uid),
            documents.client,
            prefs,
            CatalogOnlyContent(emptyList(), packVersion = 1),
            IDLE,
            FixedClock(NOW),
        ) {
            Duration.ZERO
        }

    init {
        documents.put(PROGRESS, ProgressDocument(0, NOW - 30.days, StreakDocument()))
    }

    /** Claims [claim] while offline: it is kept, and the outcome says so. */
    private suspend fun claimOffline(claim: RewardClaim) {
        documents.failNextCommit(HttpStatusCode.ServiceUnavailable, "UNAVAILABLE")
        val repository = progression()
        assertEquals(RewardOutcome.PENDING, repository.reward(claim).getOrThrow())
        val problem = repository.syncProblem as? FirestoreException
        assertEquals(FirestoreProblem.UNAVAILABLE, problem?.problem)
        assertEquals(listOf(claim), repository.pendingRewards)
    }

    @Test
    fun aClaimKeptAfterANetworkFailureIsPaidOnTheNextSync() = runBlocking {
        claimOffline(CHALLENGE)

        // A later launch: the claim was kept on the device.
        val later = progression()
        later.sync().getOrThrow()

        assertEquals(2, documents.commits.size)
        assertEquals("$PROGRESS/rewards/challenge~c1", documents.commits.last().first().writePath)
        assertTrue(later.pendingRewards.isEmpty())
        assertNull(later.syncProblem)
    }

    @Test
    fun aClaimAlreadyPaidIsCleared() = runBlocking {
        claimOffline(COMMUNITY)
        documents.put("$PROGRESS/rewards/community~lab1", RewardDocument("community", "lab1", 10))

        val later = progression()
        later.sync().getOrThrow()

        assertEquals(1, documents.commits.size)
        assertTrue(later.pendingRewards.isEmpty())
    }

    @Test
    fun aClaimPastTheDailyLimitIsCleared() = runBlocking {
        claimOffline(CHALLENGE)
        documents.put("limits/$UID/actions/challengeXp", RateWindow(3, NOW - 1.hours))

        val later = progression()
        later.sync().getOrThrow()

        assertEquals(1, documents.commits.size)
        assertTrue(later.pendingRewards.isEmpty())
    }

    @Test
    fun aLimitSpentByAnotherDeviceMeanwhileIsTheDailyLimit() = runBlocking {
        documents.onNextCommit {
            documents.put("limits/$UID/actions/challengeXp", RateWindow(3, NOW - 1.hours))
        }
        documents.failNextCommit(HttpStatusCode.Forbidden, "PERMISSION_DENIED")
        val repository = progression()

        val outcome = repository.reward(CHALLENGE).getOrThrow()

        assertEquals(RewardOutcome.DAILY_LIMIT_REACHED, outcome)
        assertTrue(repository.pendingRewards.isEmpty())
    }

    @Test
    fun aClaimTheRulesRefuseForGoodIsDroppedAndReported() = runBlocking {
        documents.failNextCommit(HttpStatusCode.Forbidden, "PERMISSION_DENIED")
        val repository = progression()

        val refusal = repository.reward(COMMUNITY).exceptionOrNull() as? FirestoreException

        assertEquals(FirestoreProblem.PERMISSION_DENIED, refusal?.problem)
        assertEquals(refusal, repository.syncProblem)
        assertTrue(progression().pendingRewards.isEmpty())
    }

    @Test
    fun aNewClaimIsSentBehindTheOnesWaiting() = runBlocking {
        claimOffline(CHALLENGE)
        val second = RewardClaim.Challenge("c2", labCount = 3)

        assertEquals(RewardOutcome.GRANTED, progression().reward(second).getOrThrow())

        assertEquals(
            listOf("$PROGRESS/rewards/challenge~c1", "$PROGRESS/rewards/challenge~c2"),
            documents.commits.drop(1).map { it.first().writePath },
        )
    }

    @Test
    fun claimsWaitPerAccount() = runBlocking {
        claimOffline(CHALLENGE)

        assertTrue(progression(uid = "u2").pendingRewards.isEmpty())
        assertEquals(listOf<RewardClaim>(CHALLENGE), progression().pendingRewards)
    }

    @Test
    fun aResetKeepsTheAccountsClaims() = runBlocking {
        claimOffline(CHALLENGE)
        val repository = progression()

        ProgressRepositoryImpl(prefs, repository::submitOfficialCompletion).reset().getOrThrow()

        assertEquals(listOf<RewardClaim>(CHALLENGE), progression().pendingRewards)
    }

    private companion object {
        val CHALLENGE = RewardClaim.Challenge("c1", labCount = 5)
        val COMMUNITY = RewardClaim.CommunityLab("lab1")
    }
}
