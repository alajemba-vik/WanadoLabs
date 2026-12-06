package com.wanadolabs.community

import com.wanadolabs.RecordedFollowUps
import com.wanadolabs.TestAuth
import com.wanadolabs.community.CommunityFixtures.LAB
import com.wanadolabs.community.FakeFirestore.Companion.UID
import com.wanadolabs.data.community.CommunityException
import com.wanadolabs.data.community.CommunityPaths
import com.wanadolabs.data.community.CommunityProblem
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.ModerationReason
import com.wanadolabs.data.community.ModerationRepositoryImpl
import com.wanadolabs.data.community.PublicationStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * Moderation against a mock Firestore: each decision is logged and applied in one commit, an
 * approval publishes the waiting version's listing, and a lab already decided isn't decided again.
 */
class ModerationRepositoryTest {
    private val firestore = FakeFirestore()
    private val followUps = RecordedFollowUps()
    private val repository =
        ModerationRepositoryImpl(TestAuth.signedIn(UID), firestore.client, followUps)

    private fun waiting(approvedVersion: Int?) =
        firestore.put(
            CommunityPaths.lab(LAB),
            CommunityFixtures.lab(
                PublicationStatus.PENDING_MODERATION,
                if (approvedVersion == null) LabVisibility.UNLISTED else LabVisibility.PUBLIC,
                version = 2,
                approvedVersion = approvedVersion,
            ),
        )

    @Test
    fun approvalPublishesTheWaitingVersionAndLogsIt() = runBlocking {
        waiting(approvedVersion = null)
        firestore.put(CommunityPaths.version(LAB, 2), CommunityFixtures.version())
        repository.approve(LAB).getOrThrow()

        val (entry, lab) = firestore.commits.single()
        assertEquals(LAB, entry.fields.stringField("labId"))
        assertEquals("approved", entry.fields.stringField("outcome"))
        assertEquals(UID, entry.fields.stringField("adminId"))
        assertEquals("""{"exists":false}""", entry.precondition)
        assertEquals("published", lab.fields.stringField("status"))
        assertEquals("public", lab.fields.stringField("visibility"))
        assertEquals("2", lab.fields.integerField("approvedVersion"))
        assertEquals(
            listOf("updatedAt: now", "moderatedAt: now", "publishedAt: now"),
            lab.transforms,
        )
        assertTrue("stats" !in lab.mask.orEmpty())
    }

    @Test
    fun rejectingAnUpdateKeepsALibraryLabPublished() = runBlocking {
        waiting(approvedVersion = 1)
        repository.reject(LAB, ModerationReason.MISLEADING_SCIENCE).getOrThrow()
        val (entry, lab) = firestore.commits.single()
        assertEquals("misleading_science", entry.fields.stringField("reason"))
        assertEquals("published", lab.fields.stringField("status"))
        assertEquals("public", lab.fields.stringField("visibility"))
    }

    @Test
    fun restrictingLocksAnyLab() = runBlocking {
        firestore.put(CommunityPaths.lab(LAB), CommunityFixtures.lab())
        repository.restrict(LAB, ModerationReason.HARMFUL).getOrThrow()
        val lab = firestore.commits.single()[1]
        assertEquals("restricted", lab.fields.stringField("status"))
        assertEquals("private", lab.fields.stringField("visibility"))
    }

    @Test
    fun aLabAlreadyDecidedIsntDecidedAgain() = runBlocking {
        firestore.put(CommunityPaths.lab(LAB), CommunityFixtures.lab())
        val failure = repository.approve(LAB).exceptionOrNull()
        assertIs<CommunityException>(failure)
        assertEquals(CommunityProblem.ALREADY_REVIEWED, failure.problem)
        assertTrue(firestore.commits.isEmpty())
    }
}
