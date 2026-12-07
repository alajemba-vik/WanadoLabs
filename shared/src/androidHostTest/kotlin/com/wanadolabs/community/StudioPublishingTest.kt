package com.wanadolabs.community

import com.russhwolf.settings.MapSettings
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.toJson
import com.wanadolabs.core.lab.LabFileKey
import com.wanadolabs.data.community.CommunityException
import com.wanadolabs.data.community.CommunityLabVersion
import com.wanadolabs.data.community.CommunityProblem
import com.wanadolabs.data.community.LabListing
import com.wanadolabs.data.community.ModerationReason
import com.wanadolabs.data.community.ModerationRepository
import com.wanadolabs.data.community.Publication
import com.wanadolabs.data.community.PublishingRepository
import com.wanadolabs.data.community.ValidatedLab
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.PackInfo
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.remote.PackSource
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.repository.ContentRepositoryImpl
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.studio.AiClient
import com.wanadolabs.studio.LabAuthor
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.studio.PublishStep
import com.wanadolabs.ui.screens.studio.StudioPublishing
import com.wanadolabs.ui.screens.studio.StudioSession
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.problem_community_not_publishable
import wanadolabs.shared.generated.resources.problem_community_save_first

/**
 * Lab Studio's publishing: only the saved lab is shared, only after Lab Studio's checker passed it
 * again, and what comes back belongs to the lab it was made for.
 */
class StudioPublishingTest {
    private val prefs = PreferencesManager(MapSettings())
    private val ai =
        AiClient(HttpClient(MockEngine { respondError(HttpStatusCode.NotImplemented) }))
    private val userLabs = DeviceLabs()
    private val session =
        StudioSession(
            prefs,
            userLabs,
            LabAuthor(ContentRepositoryImpl(NoPacks, NoPacks, prefs), ai),
            ai,
        )
    private val sent = ArrayList<ValidatedLab>()
    private val publishing =
        StudioPublishing(session, userLabs, RecordingPublishing(sent), NoModeration)

    init {
        FieldRegistry.register(ElectronicsField)
    }

    /** Lab Studio's recorded example lab, as the checker leaves it. */
    private val exampleLab: String =
        assertNotNull(LabAuthor.check(exampleAnswer(), ElectronicsField).first)

    private fun saved(json: String = exampleLab) =
        UserLab("private1", "Glow", ElectronicsField.ID, "build", json, 1L).also {
            userLabs.labs = listOf(it)
            assertTrue(session.edit(it))
        }

    @Test
    fun aSavedLabIsCheckedAgainThenShared() = runBlocking {
        saved()
        val listing = assertNotNull(publishing.startingListing())
        publishing.shareByLink(listing)

        val validated = sent.single()
        assertEquals("private1", validated.lab.id)
        assertTrue(validated.solutionRuns >= 1)
        assertEquals(CommunityFixtures.LAB, publishing.publication?.id)
        assertNull(publishing.problem)
        assertEquals(PublishStep.IDLE, publishing.step)
    }

    @Test
    fun changesNotYetSavedAreNeverShared() = runBlocking {
        val listing = assertNotNull(saved().let { publishing.startingListing() })
        session.rename("Glow, renamed")
        publishing.shareByLink(listing)

        assertTrue(sent.isEmpty())
        assertEquals(Res.string.problem_community_save_first, publishing.problemWords())
    }

    @Test
    fun aLabTheCheckerRefusesIsNotPublishable() = runBlocking {
        val lab = parseJson(exampleLab) as JsonObject
        saved(JsonObject(lab - LabFileKey.SOLUTION).toJson())
        publishing.shareByLink(CommunityFixtures.listing)

        assertTrue(sent.isEmpty())
        assertEquals(Res.string.problem_community_not_publishable, publishing.problemWords())
    }

    @Test
    fun aPublicationBelongsToTheLabItWasMadeFor() = runBlocking {
        saved()
        publishing.shareByLink(CommunityFixtures.listing)
        assertNotNull(publishing.publication)
        session.startOver()
        assertNull(publishing.publication)
    }

    private fun StudioPublishing.problemWords() = (problem as? UiText.Resource)?.id

    /** Lab Studio's "See an example" answer, bundled with the app. */
    private fun exampleAnswer(): String =
        listOf(
                "src/commonMain/composeResources/files/studio",
                "shared/src/commonMain/composeResources/files/studio",
            )
            .map { File(it, "example-electronics.txt") }
            .first { it.isFile }
            .readText()

    /** Publishing that keeps what it was sent and answers as the server would. */
    /** Moderation these tests only reach through the contest's self-approval, which succeeds. */
    private object NoModeration : ModerationRepository {
        private fun <T> none(): Result<T> =
            Result.failure(IllegalStateException("not in this test"))

        override suspend fun isModerator(): Result<Boolean> = none()

        override suspend fun queue(after: PageCursor?): Result<ItemPage<Publication>> = none()

        override suspend fun versionToReview(labId: String): Result<CommunityLabVersion> = none()

        override suspend fun approve(labId: String): Result<Unit> = none()

        override suspend fun approveOwn(labId: String): Result<Unit> = Result.success(Unit)

        override suspend fun reject(labId: String, reason: ModerationReason): Result<Unit> = none()

        override suspend fun restrict(labId: String, reason: ModerationReason): Result<Unit> =
            none()
    }

    private class RecordingPublishing(private val sent: MutableList<ValidatedLab>) :
        PublishingRepository {
        private fun published(lab: ValidatedLab): Result<Publication> {
            sent += lab
            return Result.success(
                CommunityFixtures.lab()
                    .copy(sourceLabId = lab.lab.id)
                    .toPublication(CommunityFixtures.LAB)
            )
        }

        override suspend fun publicationOf(lab: UserLab) = Result.success<Publication?>(null)

        override suspend fun myPublications(after: PageCursor?) =
            Result.success(ItemPage<Publication>(emptyList(), null))

        override suspend fun shareByLink(lab: ValidatedLab, listing: LabListing) = published(lab)

        override suspend fun submitToLibrary(lab: ValidatedLab, listing: LabListing) =
            published(lab)

        override suspend fun update(lab: ValidatedLab, listing: LabListing) = published(lab)

        // Not part of these tests.
        override suspend fun stopLinkSharing(id: String) = unavailable()

        override suspend fun withdraw(id: String) = unavailable()

        private fun unavailable(): Result<Publication> =
            Result.failure(CommunityException(CommunityProblem.UNAVAILABLE))
    }

    /** The device's saved labs, without a server. */
    private class DeviceLabs : UserLabsRepository {
        override var labs = emptyList<UserLab>()
        override val syncing = false
        override val error: Throwable? = null
        override var draft: UserLab? = null

        override suspend fun refresh() = Unit

        override fun get(id: String): UserLab? = labs.firstOrNull { it.id == id }

        override suspend fun save(lab: UserLab) = Result.success(lab)

        override fun linkPublication(id: String, communityLabId: String) = Unit

        override suspend fun delete(id: String) = Result.success(Unit)

        override fun clear() = Unit
    }

    /** No packs: these tests never load content. */
    private object NoPacks : PackSource {
        override val bundled = true

        override suspend fun manifest(): String = error("no packs in this test")

        override suspend fun file(pack: PackInfo, path: String): ByteArray =
            error("no packs in this test")
    }
}
