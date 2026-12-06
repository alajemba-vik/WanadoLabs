package com.wanadolabs.progression

import com.russhwolf.settings.MapSettings
import com.wanadolabs.TestAuth
import com.wanadolabs.data.identity.Avatar
import com.wanadolabs.data.identity.ProfileDocument
import com.wanadolabs.data.identity.ProfileException
import com.wanadolabs.data.identity.ProfileProblem
import com.wanadolabs.data.local.LearnerKeys
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.progression.LabKind
import com.wanadolabs.data.progression.LabStarsDocument
import com.wanadolabs.data.progression.LearnerDay
import com.wanadolabs.data.progression.ProgressDocument
import com.wanadolabs.data.progression.ProgressionRepositoryImpl
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.data.progression.StreakDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ProgressRepositoryImpl
import com.wanadolabs.identity.FixedClock
import com.wanadolabs.identity.StoredDocuments
import com.wanadolabs.identity.incrementOf
import com.wanadolabs.identity.precondition
import com.wanadolabs.identity.transformedFields
import com.wanadolabs.identity.writePath
import com.wanadolabs.identity.writtenFields
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive

/**
 * Official completions through the outbox: the commit each sends, what an interrupted or refused
 * send leaves waiting, and the device's progress seeded once.
 */
class ProgressionRepositoryTest {
    private val documents = StoredDocuments()
    private val prefs = PreferencesManager(MapSettings())
    private val clock = FixedClock(NOW)

    private fun progression(auth: AuthRepository = TestAuth.signedIn(UID)) =
        ProgressionRepositoryImpl(
            auth,
            documents.client,
            prefs,
            CatalogOnlyContent(listOf(LAB, OTHER_LAB), PACK_VERSION),
            IDLE,
            clock,
        ) {
            0.minutes
        }

    private fun storeSetUpLearner(streak: StreakDocument = StreakDocument()) {
        documents.put("profiles/$UID", ProfileDocument("ada", "Ada", Avatar.PUFF_PUFF.id))
        documents.put(PROGRESS, ProgressDocument(0, NOW - 30.days, streak))
    }

    @Test
    fun aFirstCompletionSendsStarsRewardAndTodayInOneCommit() = runBlocking {
        storeSetUpLearner(StreakDocument(current = 2, longest = 2, lastDay = TODAY - 1))
        val repository = progression()
        repository.submitOfficialCompletion(LAB, 3)
        assertEquals(1, repository.pending.size)

        repository.sync().getOrThrow()

        val writes = documents.commits.single()
        assertEquals(
            listOf(LAB_DOC, "$PROGRESS/rewards/lab~$LAB_KEY~3", "profiles/$UID", DAY_DOC, PROGRESS),
            writes.map { it.writePath },
        )
        val lab = writes[0].writtenFields
        assertEquals(JsonPrimitive(3), lab["stars"])
        assertEquals(JsonPrimitive(PACK_VERSION), lab["version"])
        assertEquals(JsonPrimitive("official"), lab["kind"])
        assertEquals("""{"exists":false}""", writes[0].precondition)
        assertEquals(JsonPrimitive(30), writes[1].writtenFields["xp"])
        assertEquals(30L, writes[2].incrementOf("xp"))
        assertEquals(JsonPrimitive("lab~$LAB_KEY~3"), writes[2].writtenFields["lastRewardId"])
        assertEquals(
            """{"current":3,"longest":3,"lastDay":$TODAY}""",
            writes[4].writtenFields["streak"].toString(),
        )
        assertTrue(repository.pending.isEmpty())
        assertNull(repository.syncProblem)
    }

    @Test
    fun anImprovementPaysOnlyTheNewStars() = runBlocking {
        storeSetUpLearner(StreakDocument(1, 1, TODAY))
        documents.put(LAB_DOC, LabStarsDocument(LAB, 1, 1, LabKind.OFFICIAL.id))
        val repository = progression()
        repository.submitOfficialCompletion(LAB, 3)
        repository.sync().getOrThrow()

        val writes = documents.commits.single()
        // Today is already counted, so the streak isn't written again.
        assertEquals(
            listOf(LAB_DOC, "$PROGRESS/rewards/lab~$LAB_KEY~3", "profiles/$UID"),
            writes.map { it.writePath },
        )
        assertTrue("updateTime" in writes[0].precondition)
        assertEquals(20L, writes[2].incrementOf("xp"))
    }

    @Test
    fun aReplayWithFewerStarsOnlyMovesTheLabsTime() = runBlocking {
        storeSetUpLearner()
        documents.put(LAB_DOC, LabStarsDocument(LAB, 1, 3, LabKind.OFFICIAL.id))
        val repository = progression()
        clock.now = NOW - 2.days
        repository.submitOfficialCompletion(LAB, 2)
        clock.now = NOW
        repository.sync().getOrThrow()

        // Finished two days ago: it no longer counts as today.
        val write = documents.commits.single().single()
        assertEquals(LAB_DOC, write.writePath)
        assertEquals(JsonPrimitive(3), write.writtenFields["stars"])
        assertEquals(listOf("lastCompletedAt"), write.transformedFields)
    }

    @Test
    fun aCompletionAnotherDeviceAlreadySentIsConfirmed() = runBlocking {
        storeSetUpLearner(StreakDocument(1, 1, TODAY))
        val repository = progression()
        repository.submitOfficialCompletion(LAB, 2)
        documents.onNextCommit {
            documents.put(LAB_DOC, LabStarsDocument(LAB, 1, 2, LabKind.OFFICIAL.id))
        }
        documents.failNextCommit(HttpStatusCode.Conflict, "ALREADY_EXISTS")

        repository.sync().getOrThrow()
        assertTrue(repository.pending.isEmpty())
    }

    @Test
    fun aRefusedCompletionStaysWaitingAndSaysWhy() = runBlocking {
        storeSetUpLearner()
        val repository = progression()
        repository.submitOfficialCompletion(LAB, 2)
        documents.failNextCommit(HttpStatusCode.Forbidden, "PERMISSION_DENIED")

        val failure = repository.sync().exceptionOrNull()
        assertEquals(FirestoreProblem.PERMISSION_DENIED, (failure as FirestoreException).problem)
        assertEquals(listOf(LAB), repository.pending.map { it.labId })
        assertEquals(failure, repository.syncProblem)
    }

    @Test
    fun completionsWaitUntilIdentitySetUp() = runBlocking {
        val repository = progression()
        repository.submitOfficialCompletion(LAB, 2)
        repository.sync().getOrThrow()
        assertTrue(documents.commits.isEmpty())
        assertEquals(1, repository.pending.size)
    }

    @Test
    fun ownLabsNeverEnterTheOutbox() {
        val repository = progression()
        repository.submitOfficialCompletion("user:abc", 3)
        assertTrue(repository.pending.isEmpty())
    }

    @Test
    fun signedOutCompletionsGoToTheNextAccountThatSyncs() = runBlocking {
        prefs.markSeen(LearnerKeys.PROGRESS_SEEDED)
        val signedOut = progression(TestAuth.signedOut)
        signedOut.submitOfficialCompletion(LAB, 1)
        assertEquals(1, signedOut.pending.size)

        storeSetUpLearner()
        progression().sync().getOrThrow()
        assertEquals(LAB_DOC, documents.commits.single().first().writePath)
        assertTrue(progression(TestAuth.signedOut).pending.isEmpty())
    }

    @Test
    fun theDevicesEarlierStarsAreSentOnce() = runBlocking {
        storeSetUpLearner()
        prefs.putString(LearnerKeys.stars(OTHER_LAB), "2")
        prefs.putString(LearnerKeys.stars("user:abc"), "3")
        val repository = progression()
        repository.sync().getOrThrow()
        val writes = documents.commits.single()
        assertEquals("$PROGRESS/labs/electronics~p1~02", writes.first().writePath)
        // Progress from before syncing is rewarded but never counts as today.
        assertTrue(writes.none { it.writePath == DAY_DOC })

        repository.sync().getOrThrow()
        assertEquals(1, documents.commits.size)
    }

    @Test
    fun resetDropsTheDevicesWaitingCompletionsButKeepsTheAccounts() {
        val signedOut = progression(TestAuth.signedOut)
        val signedIn = progression()
        signedOut.submitOfficialCompletion(LAB, 1)
        signedIn.submitOfficialCompletion(OTHER_LAB, 2)

        ProgressRepositoryImpl(prefs, signedIn::submitOfficialCompletion).reset().getOrThrow()

        assertTrue(progression(TestAuth.signedOut).pending.isEmpty())
        assertEquals(listOf(OTHER_LAB), progression().pending.map { it.labId })
    }

    @Test
    fun aFinishedLabOnTheDeviceIsQueuedForTheServer() {
        val repository = progression()
        ProgressRepositoryImpl(prefs, repository::submitOfficialCompletion).record(LAB, 2)
        assertEquals(listOf(LAB to 2), repository.pending.map { it.labId to it.stars })
    }

    @Test
    fun progressionCountsOfficialLabsAndPendingXp() = runBlocking {
        documents.put("profiles/$UID", ProfileDocument("ada", "Ada", Avatar.PUFF_PUFF.id, 1_080))
        documents.put(PROGRESS, ProgressDocument(0, NOW, StreakDocument(4, 9, TODAY - 1)))
        documents.put(LAB_DOC, LabStarsDocument(LAB, 1, 1, LabKind.OFFICIAL.id))
        val repository = progression()
        prefs.markSeen(LearnerKeys.PROGRESS_SEEDED)
        repository.submitOfficialCompletion(LAB, 3)

        val progression = assertNotNullProgression(repository)
        assertEquals(7, progression.level)
        assertEquals(Rank.MASTER_SCIENTIST, progression.rank)
        assertEquals(mapOf(LAB to 1), progression.officialStars)
        assertEquals(20, progression.pendingXp)
        assertEquals(4, progression.streak)
        assertEquals(9, progression.longestStreak)
        assertEquals(Rank.MASTER_SCIENTIST, progression.newRank)

        repository.acknowledgeRank(Rank.MASTER_SCIENTIST)
        assertNull(assertNotNullProgression(repository).newRank)
    }

    @Test
    fun withoutIdentityThereIsNoProgression() = runBlocking {
        assertNull(progression().progression().getOrThrow())
        val failure = progression(TestAuth.signedOut).progression().exceptionOrNull()
        assertEquals(ProfileProblem.SIGN_IN_FIRST, (failure as ProfileException).problem)
    }

    private suspend fun assertNotNullProgression(repository: ProgressionRepositoryImpl) =
        requireNotNull(repository.progression().getOrThrow())

    companion object {
        const val UID = "u1"
        const val LAB = "electronics/p1/01"
        const val OTHER_LAB = "electronics/p1/02"
        const val LAB_KEY = "electronics~p1~01"
        const val PACK_VERSION = 4
        const val PROGRESS = "progress/$UID"
        const val LAB_DOC = "$PROGRESS/labs/$LAB_KEY"
        val NOW: Instant = Instant.parse("2026-12-06T12:00:00Z")
        val TODAY = LearnerDay.of(NOW, 0.hours)
        val DAY_DOC = "$PROGRESS/days/$TODAY"

        /** Sends happen when a test calls sync(), never in the background. */
        val IDLE = CoroutineScope(Job().apply { cancel() })
    }
}
