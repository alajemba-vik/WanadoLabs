package com.wanadolabs.community

import com.wanadolabs.RecordedFollowUps
import com.wanadolabs.TestAuth
import com.wanadolabs.community.CommunityFixtures.AUTHOR
import com.wanadolabs.community.CommunityFixtures.LAB
import com.wanadolabs.community.CommunityFixtures.OTHER_LAB
import com.wanadolabs.community.FakeFirestore.Companion.UID
import com.wanadolabs.data.community.CommunityException
import com.wanadolabs.data.community.CommunityLabDocument
import com.wanadolabs.data.community.CommunityLimits
import com.wanadolabs.data.community.CommunityPaths
import com.wanadolabs.data.community.CommunityProblem
import com.wanadolabs.data.community.CommunityRepositoryImpl
import com.wanadolabs.data.community.CommunityWorkshop
import com.wanadolabs.data.community.CreatorAchievement
import com.wanadolabs.data.community.LabPermission
import com.wanadolabs.data.community.LabStatsDocument
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.LearnerDocument
import com.wanadolabs.data.community.LearnerProgress
import com.wanadolabs.data.community.LearnerState
import com.wanadolabs.data.community.LibraryShelf
import com.wanadolabs.data.community.LikeDocument
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.community.SavedDocument
import com.wanadolabs.data.community.VersionDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The community library against a mock Firestore: the queries each shelf sends, what a learner may
 * open, and that every like, save, start and completion writes its record and moves its counter by
 * exactly one in the same commit, once.
 */
class CommunityRepositoryTest {
    private val firestore = FakeFirestore()
    private val followUps = RecordedFollowUps()
    private val repository =
        CommunityRepositoryImpl(TestAuth.signedIn(UID), firestore.client, followUps)

    private fun labDocument(id: String, lab: CommunityLabDocument) =
        firestore.document(CommunityPaths.lab(id), lab, CommunityLabDocument.serializer())

    @Test
    fun aWorkshopShelfAsksForItsPublicLabsNewestFirst() = runBlocking {
        firestore.queryResult = listOf(labDocument(LAB, CommunityFixtures.lab()))
        val page = repository.discover(LibraryShelf.Recent(CommunityWorkshop.HARDWARE)).getOrThrow()

        assertEquals(listOf(LAB), page.items.map { it.id })
        val query = firestore.queries.single()
        assertEquals(
            listOf("visibility" to "public", "listing.workshop" to "hardware"),
            query.equalityFilters(),
        )
        assertEquals("publishedAt", query.firstOrder())
    }

    @Test
    fun aSearchAsksForItsLongestWordAndNarrowsByTheOthers() = runBlocking {
        val other = CommunityFixtures.listing.copy(title = "Resistors in parallel")
        firestore.queryResult =
            listOf(
                labDocument(LAB, CommunityFixtures.lab()),
                labDocument(OTHER_LAB, CommunityFixtures.lab(listing = other)),
            )
        val page = repository.discover(LibraryShelf.Search("series resis")).getOrThrow()

        assertEquals(listOf(LAB), page.items.map { it.id })
        val contains =
            firestore.queries
                .single()["where"]!!
                .jsonObject["compositeFilter"]!!
                .jsonObject["filters"]!!
                .jsonArray
                .map { it.jsonObject["fieldFilter"]!!.jsonObject }
                .single { it["op"]!!.jsonPrimitive.content == "ARRAY_CONTAINS" }
        assertEquals("listing.keywords", contains.fieldPath())
        assertEquals(
            "series",
            contains["value"]!!.jsonObject["stringValue"]!!.jsonPrimitive.content,
        )
    }

    @Test
    fun aSearchWithNoWordAsksNothing() = runBlocking {
        val page = repository.discover(LibraryShelf.Search(" the ")).getOrThrow()
        assertTrue(page.items.isEmpty())
        assertTrue(firestore.requests.isEmpty())
    }

    @Test
    fun aLabTheRulesRefuseOrItsAuthorWithdrewCantBeOpened() = runBlocking {
        firestore.refused += CommunityPaths.lab(LAB)
        firestore.put(
            CommunityPaths.lab(OTHER_LAB),
            CommunityFixtures.lab(PublicationStatus.WITHDRAWN, LabVisibility.PRIVATE),
        )
        for (id in listOf(LAB, OTHER_LAB, "not/a-lab-id")) {
            val failure = repository.detail(id).exceptionOrNull()
            assertIs<CommunityException>(failure, id)
            assertEquals(CommunityProblem.UNAVAILABLE, failure.problem)
        }
    }

    @Test
    fun theDetailCarriesTheLearnersOwnStateAndPermissions() = runBlocking {
        firestore.put(CommunityPaths.lab(LAB), CommunityFixtures.lab())
        firestore.put(CommunityPaths.saved(UID, LAB), SavedDocument(LAB))
        firestore.put(
            CommunityPaths.learner(LAB, UID),
            LearnerDocument(UID, LearnerState.STARTED, starts = 2),
        )
        val detail = repository.detail(LAB).getOrThrow()

        assertTrue(detail.viewer.saved)
        assertEquals(false, detail.viewer.liked)
        assertEquals(LearnerProgress.STARTED, detail.viewer.progress)
        assertEquals(
            setOf(
                LabPermission.START,
                LabPermission.SAVE,
                LabPermission.LIKE,
                LabPermission.REPORT,
            ),
            detail.viewer.permissions,
        )
        assertEquals(1, detail.servedVersion)
        // Opening again counts nothing: the learner opened it before.
        repository.recordOpen(detail).getOrThrow()
        assertTrue(firestore.commits.isEmpty())
    }

    @Test
    fun savingTwiceCountsOnce() = runBlocking {
        repository.save(LAB).getOrThrow()
        val writes = firestore.commits.single()
        val saved = writes.writeTo(CommunityPaths.saved(UID, LAB))
        assertEquals("""{"exists":false}""", saved.precondition)
        assertEquals(listOf("savedAt: now"), saved.transforms)
        assertEquals(listOf("stats.saves: 1"), writes.writeTo(CommunityPaths.lab(LAB)).transforms)

        firestore.put(CommunityPaths.saved(UID, LAB), SavedDocument(LAB))
        repository.save(LAB).getOrThrow()
        assertEquals(1, firestore.commits.size)
    }

    @Test
    fun removingASaveTouchesOnlyTheCounter() = runBlocking {
        firestore.put(CommunityPaths.saved(UID, LAB), SavedDocument(LAB))
        repository.removeSave(LAB).getOrThrow()
        val writes = firestore.commits.single()
        assertTrue("delete" in writes.writeTo(CommunityPaths.saved(UID, LAB)))
        val lab = writes.writeTo(CommunityPaths.lab(LAB))
        assertEquals(listOf("stats.saves: -1"), lab.transforms)
        assertEquals(emptyList(), lab.mask)
    }

    @Test
    fun aLikeAnotherDeviceMadeMeanwhileIsALike() = runBlocking {
        // The commit is refused because the like exists by then; reading again shows it.
        firestore.commitFailure = "ALREADY_EXISTS"
        firestore.onCommit = { firestore.put(CommunityPaths.like(LAB, UID), LikeDocument(UID)) }
        repository.like(LAB).getOrThrow()
    }

    @Test
    fun aRefusedLikeThatDidntHappenIsAFailure() = runBlocking {
        firestore.commitFailure = "ALREADY_EXISTS"
        val failure = repository.like(LAB).exceptionOrNull()
        assertIs<FirestoreException>(failure)
        assertEquals(FirestoreProblem.CONFLICT, failure.problem)
    }

    @Test
    fun startingChecksTheLabFileAndCountsTheLearnerOnce() = runBlocking {
        firestore.put(CommunityPaths.lab(LAB), CommunityFixtures.lab())
        firestore.put(CommunityPaths.version(LAB, 1), CommunityFixtures.version())
        val version = repository.start(LAB).getOrThrow()

        assertEquals(CommunityFixtures.SPEC, version.spec)
        val writes = firestore.commits.single()
        val learner = writes.writeTo(CommunityPaths.learner(LAB, UID))
        assertEquals("""{"exists":false}""", learner.precondition)
        assertEquals("started", learner.fields.stringField("state"))
        assertEquals(
            listOf("stats.opens: 1", "stats.learners: 1", "stats.starts: 1"),
            writes.writeTo(CommunityPaths.lab(LAB)).transforms,
        )
    }

    @Test
    fun aDamagedOrNewerLabFileIsNeverRun() = runBlocking {
        firestore.put(CommunityPaths.lab(LAB), CommunityFixtures.lab())
        firestore.put(CommunityPaths.version(LAB, 1), CommunityFixtures.version(checksum = "00"))
        assertEquals(CommunityProblem.DAMAGED, repository.start(LAB).communityProblem())

        val newer = CommunityFixtures.version()
        firestore.put(
            CommunityPaths.version(LAB, 1),
            newer.copy(
                listing = newer.listing.copy(engineVersion = CommunityLimits.ENGINE_VERSION + 1)
            ),
            VersionDocument.serializer(),
        )
        assertEquals(CommunityProblem.NEEDS_NEWER_APP, repository.start(LAB).communityProblem())
        assertTrue(firestore.commits.isEmpty())
    }

    @Test
    fun onlyTheFirstCompletionCounts() = runBlocking {
        firestore.put(CommunityPaths.lab(LAB), CommunityFixtures.lab())
        firestore.put(
            CommunityPaths.learner(LAB, UID),
            LearnerDocument(UID, LearnerState.STARTED, starts = 1),
        )
        assertTrue(repository.recordCompletion(LAB, VERSION, STARS).getOrThrow().firstTime)
        val writes = firestore.commits.single()
        assertEquals(
            listOf("stats.completers: 1"),
            writes.writeTo(CommunityPaths.lab(LAB)).transforms,
        )

        firestore.put(
            CommunityPaths.learner(LAB, UID),
            LearnerDocument(UID, LearnerState.COMPLETED, starts = 1),
        )
        assertEquals(false, repository.recordCompletion(LAB, VERSION, STARS).getOrThrow().firstTime)
        assertEquals(1, firestore.commits.size)
        // Stars, streak and XP follow each completion; only the first one pays.
        assertEquals(listOf(LAB to true, LAB to false), followUps.communityCompletions)
    }

    @Test
    fun anAuthorsOwnPlayIsNeverCounted() = runBlocking {
        firestore.put(CommunityPaths.lab(LAB), CommunityFixtures.lab(author = UID, version = 2))
        firestore.put(CommunityPaths.version(LAB, 2), CommunityFixtures.version())
        assertEquals(2, repository.start(LAB).getOrThrow().number)
        assertEquals(false, repository.recordCompletion(LAB, VERSION, STARS).getOrThrow().firstTime)
        assertTrue(firestore.commits.isEmpty())
        assertTrue(followUps.communityCompletions.isEmpty())
    }

    @Test
    fun aSavedLabThatCantBeOpenedStaysAsAnEntryWithoutACard() = runBlocking {
        firestore.queryResult =
            listOf(
                firestore.document(
                    CommunityPaths.saved(UID, LAB),
                    SavedDocument(LAB),
                    SavedDocument.serializer(),
                ),
                firestore.document(
                    CommunityPaths.saved(UID, OTHER_LAB),
                    SavedDocument(OTHER_LAB),
                    SavedDocument.serializer(),
                ),
            )
        firestore.put(CommunityPaths.lab(LAB), CommunityFixtures.lab())
        firestore.refused += CommunityPaths.lab(OTHER_LAB)
        val page = repository.savedLabs().getOrThrow()

        assertEquals(LAB, page.items[0].lab?.id)
        assertEquals(OTHER_LAB, page.items[1].labId)
        assertNull(page.items[1].lab)
    }

    @Test
    fun aCreatorsSummaryAddsUpTheirPublicLabs() = runBlocking {
        firestore.queryResult =
            listOf(LAB, OTHER_LAB).map {
                labDocument(
                    it,
                    CommunityFixtures.lab(
                        stats = LabStatsDocument(likes = 2, saves = 13, completers = 6)
                    ),
                )
            }
        val summary = repository.creatorSummary(AUTHOR).getOrThrow()

        assertEquals(12, summary.totals.completers)
        assertEquals(26, summary.totals.saves)
        assertEquals(
            setOf(
                CreatorAchievement.FIRST_LAB_APPROVED,
                CreatorAchievement.LEARNERS_10,
                CreatorAchievement.SAVES_25,
            ),
            summary.achievements,
        )
        assertEquals(
            listOf("visibility" to "public", "authorId" to AUTHOR),
            firestore.queries.single().equalityFilters(),
        )
    }

    @Test
    fun signedOutLearnersReadButDontWrite() = runBlocking {
        val signedOut = FakeFirestore(TestAuth.signedOut)
        signedOut.put(
            CommunityPaths.lab(LAB),
            CommunityFixtures.lab(visibility = LabVisibility.UNLISTED, approvedVersion = null),
        )
        val repository = CommunityRepositoryImpl(TestAuth.signedOut, signedOut.client, followUps)
        val detail = repository.detail(LAB).getOrThrow()
        assertTrue(detail.viewer.permissions.isEmpty())
        assertEquals(CommunityProblem.SIGN_IN_FIRST, repository.like(LAB).communityProblem())
    }

    private fun Result<*>.communityProblem(): CommunityProblem? =
        (exceptionOrNull() as? CommunityException)?.problem

    private fun JsonObject.fieldPath() =
        this["field"]!!.jsonObject["fieldPath"]!!.jsonPrimitive.content

    /** The query's `field == value` filters, as text. */
    private fun JsonObject.equalityFilters(): List<Pair<String, String>> {
        val where = this["where"]!!.jsonObject
        val filters =
            where["compositeFilter"]?.jsonObject?.get("filters")?.jsonArray?.map {
                it.jsonObject["fieldFilter"]!!.jsonObject
            } ?: listOf(where["fieldFilter"]!!.jsonObject)
        return filters
            .filter { it["op"]!!.jsonPrimitive.content == "EQUAL" }
            .map {
                it.fieldPath() to it["value"]!!.jsonObject["stringValue"]!!.jsonPrimitive.content
            }
    }

    private fun JsonObject.firstOrder() = this["orderBy"]!!.jsonArray.first().jsonObject.fieldPath()

    private companion object {
        /** The version played and the stars earned when a test completes a lab. */
        const val VERSION = 1
        const val STARS = 3
    }
}
