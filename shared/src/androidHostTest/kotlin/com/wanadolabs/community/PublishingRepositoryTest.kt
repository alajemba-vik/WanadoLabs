package com.wanadolabs.community

import com.wanadolabs.TestAuth
import com.wanadolabs.community.CommunityFixtures.LAB
import com.wanadolabs.community.FakeFirestore.Companion.UID
import com.wanadolabs.data.community.CommunityException
import com.wanadolabs.data.community.CommunityLimits
import com.wanadolabs.data.community.CommunityPaths
import com.wanadolabs.data.community.CommunityProblem
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.ListingPart
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.community.PublishingRepositoryImpl
import com.wanadolabs.data.community.ValidatedLab
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.remote.firestore.RateLimits
import com.wanadolabs.data.remote.firestore.RateWindow
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.utils.Sha256
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking

/**
 * Sharing and publishing a Lab Studio lab against a mock Firestore: each step writes the version,
 * the lab and the daily count together, a lab is never made public by its author, and the states
 * that can't move refuse with a reason.
 */
class PublishingRepositoryTest {
    private val now = Instant.parse(FakeFirestore.TIME)
    private val firestore = FakeFirestore()
    private val userLabs = LinkedLabs()
    private val repository =
        PublishingRepositoryImpl(
            TestAuth.signedIn(UID),
            firestore.client,
            userLabs,
            object : Clock {
                override fun now() = now
            },
        )

    private val privateLab =
        UserLab(
            "private1",
            "Resistors in series",
            "electronics",
            "build",
            CommunityFixtures.SPEC,
            1L,
        )

    private fun validated(lab: UserLab = privateLab) =
        ValidatedLab(lab, stepCount = 4, solutionRuns = 2)

    @Test
    fun sharingByLinkMakesVersionOneAndLinksThePrivateLab() = runBlocking {
        firestore.onCommit = {
            // What the server holds once the commit applied, for the read that follows it.
            val labId = firestore.commits.last().first().fields.stringField("communityLabId")
            firestore.put(
                CommunityPaths.lab(labId),
                CommunityFixtures.lab(
                    PublicationStatus.DRAFT,
                    LabVisibility.UNLISTED,
                    approvedVersion = null,
                    author = UID,
                ),
            )
        }
        val publication =
            repository.shareByLink(validated(), CommunityFixtures.listing).getOrThrow()

        val writes = firestore.commits.single()
        val labId = writes[0].fields.stringField("communityLabId")
        assertEquals(CommunityPaths.privateLab(UID, "private1"), writes[0].path)
        assertEquals(listOf("communityLabId"), writes[0].mask)
        val lab = writes.writeTo(CommunityPaths.lab(labId))
        assertEquals("draft", lab.fields.stringField("status"))
        assertEquals("unlisted", lab.fields.stringField("visibility"))
        assertEquals("""{"exists":false}""", lab.precondition)
        val version = writes.writeTo(CommunityPaths.version(labId, 1))
        assertEquals(CommunityFixtures.SPEC, version.fields.stringField("spec"))
        assertEquals(
            Sha256.hex(CommunityFixtures.SPEC.encodeToByteArray()),
            version.fields.stringField("checksum"),
        )
        assertEquals("2", version.fields.integerField("solutionRuns"))
        assertEquals(RateLimits.path(UID, CommunityLimits.VERSION_ACTION), writes[3].path)
        assertEquals(labId to "private1", userLabs.linked.single())
        assertEquals(LabVisibility.UNLISTED, publication.visibility)
    }

    @Test
    fun submittingAChangedLibraryLabWritesANewVersionAndKeepsItsApprovedListing() = runBlocking {
        firestore.put(CommunityPaths.lab(LAB), CommunityFixtures.lab(author = UID))
        val changed =
            privateLab.copy(
                json = """{"id": "user/series", "title": "Changed"}""",
                communityLabId = LAB,
            )
        val newListing = CommunityFixtures.listing.copy(summary = "A new summary.")
        repository.submitToLibrary(validated(changed), newListing).getOrThrow()

        val writes = firestore.commits.single()
        val version = writes.writeTo(CommunityPaths.version(LAB, 2))
        assertEquals("A new summary.", version.fields.mapField("listing").stringField("summary"))
        val lab = writes.writeTo(CommunityPaths.lab(LAB))
        assertEquals("pending_moderation", lab.fields.stringField("status"))
        assertEquals("public", lab.fields.stringField("visibility"))
        assertEquals("2", lab.fields.integerField("version"))
        // The card keeps the approved summary until moderators approve version 2.
        assertEquals(
            CommunityFixtures.listing.summary,
            lab.fields.mapField("listing").stringField("summary"),
        )
        assertTrue("stats" !in lab.mask.orEmpty())
    }

    @Test
    fun linkSharingAnUnchangedDraftOnlyChangesItsVisibility() = runBlocking {
        firestore.put(
            CommunityPaths.lab(LAB),
            CommunityFixtures.lab(
                PublicationStatus.DRAFT,
                LabVisibility.PRIVATE,
                approvedVersion = null,
                author = UID,
            ),
        )
        repository
            .shareByLink(
                validated(privateLab.copy(communityLabId = LAB)),
                CommunityFixtures.listing,
            )
            .getOrThrow()
        val write = firestore.commits.single().single()
        assertEquals(listOf("status", "visibility"), write.mask)
        assertEquals(listOf("updatedAt: now"), write.transforms)
        assertEquals("unlisted", write.fields.stringField("visibility"))
    }

    @Test
    fun statesThatCantMoveSayWhy() = runBlocking {
        val shared = privateLab.copy(communityLabId = LAB)
        firestore.put(
            CommunityPaths.lab(LAB),
            CommunityFixtures.lab(
                PublicationStatus.RESTRICTED,
                LabVisibility.PRIVATE,
                author = UID,
            ),
        )
        assertEquals(
            CommunityProblem.RESTRICTED,
            repository.shareByLink(validated(shared), CommunityFixtures.listing).problem(),
        )
        firestore.put(
            CommunityPaths.lab(LAB),
            CommunityFixtures.lab(
                PublicationStatus.REJECTED,
                LabVisibility.PRIVATE,
                approvedVersion = null,
                author = UID,
            ),
        )
        assertEquals(
            CommunityProblem.UNCHANGED_SINCE_REJECTED,
            repository.submitToLibrary(validated(shared), CommunityFixtures.listing).problem(),
        )
        firestore.put(CommunityPaths.lab(LAB), CommunityFixtures.lab(author = UID))
        assertEquals(CommunityProblem.IN_LIBRARY, repository.stopLinkSharing(LAB).problem())
        assertEquals(
            CommunityProblem.UNAVAILABLE,
            repository.update(validated(), CommunityFixtures.listing).problem(),
        )
        assertTrue(firestore.commits.isEmpty())
    }

    @Test
    fun aListingOutOfBoundsAndASpentDayAreRefusedBeforeWriting() = runBlocking {
        val failure =
            repository
                .shareByLink(validated(), CommunityFixtures.listing.copy(title = "Hi"))
                .exceptionOrNull()
        assertIs<CommunityException>(failure)
        assertEquals(ListingPart.TITLE, failure.part)

        firestore.put(
            RateLimits.path(UID, CommunityLimits.VERSION_ACTION),
            RateWindow(CommunityLimits.VERSIONS_PER_DAY, now - 1.hours),
        )
        assertEquals(
            CommunityProblem.TOO_MANY_VERSIONS,
            repository.shareByLink(validated(), CommunityFixtures.listing).problem(),
        )
        assertTrue(firestore.commits.isEmpty())
    }

    @Test
    fun withdrawingLocksTheLabAndAWithdrawnLabIsSharedAnew() =
        runBlocking<Unit> {
            firestore.put(CommunityPaths.lab(LAB), CommunityFixtures.lab(author = UID))
            repository.withdraw(LAB)
            val write = firestore.commits.single().single()
            assertEquals("withdrawn", write.fields.stringField("status"))
            assertEquals("private", write.fields.stringField("visibility"))

            firestore.put(
                CommunityPaths.lab(LAB),
                CommunityFixtures.lab(
                    PublicationStatus.WITHDRAWN,
                    LabVisibility.PRIVATE,
                    author = UID,
                ),
            )
            val shared = privateLab.copy(communityLabId = LAB)
            assertEquals(null, repository.publicationOf(shared).getOrThrow())
            repository.shareByLink(validated(shared), CommunityFixtures.listing)
            val created = firestore.commits.last()
            val newId = created[0].fields.stringField("communityLabId")
            assertTrue(newId != LAB)
            assertNotNull(created.firstOrNull { it.path == CommunityPaths.version(newId, 1) })
        }

    private fun Result<*>.problem(): CommunityProblem? =
        (exceptionOrNull() as? CommunityException)?.problem

    /** The device's labs, recording the publication links publishing reports. */
    private class LinkedLabs : UserLabsRepository {
        val linked = ArrayList<Pair<String, String>>()
        override val labs = emptyList<UserLab>()
        override val syncing = false
        override val error: Throwable? = null
        override var draft: UserLab? = null

        override suspend fun refresh() = Unit

        override fun get(id: String): UserLab? = null

        override suspend fun save(lab: UserLab) = Result.success(lab)

        override fun linkPublication(id: String, communityLabId: String) {
            linked += communityLabId to id
        }

        override suspend fun delete(id: String) = Result.success(Unit)

        override fun clear() = Unit
    }
}
