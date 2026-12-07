package com.wanadolabs

import com.russhwolf.settings.MapSettings
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.Account
import com.wanadolabs.data.model.PackInfo
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.PackSource
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepositoryImpl
import com.wanadolabs.data.repository.UserLabsRepositoryImpl
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.studio.AiClient
import com.wanadolabs.studio.AiPreset
import com.wanadolabs.studio.AiSettings
import com.wanadolabs.studio.LabAuthor
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.studio.StudioSession
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield

/**
 * Lab Studio's session never lets a late answer or picture land on a different lab: what replaces
 * the lab on screen waits while Studio is busy, and each new lab gets a new revision.
 */
class StudioSessionTest {
    private val prefs = PreferencesManager(MapSettings())

    /** Holds the AI's answer back until the test lets it through. */
    private val aiAnswers = CompletableDeferred<Unit>()

    private val ai =
        AiClient(
            HttpClient(
                MockEngine {
                    aiAnswers.await()
                    respondError(HttpStatusCode.ServiceUnavailable)
                }
            ) {
                install(ContentNegotiation) { json(NetworkJson) }
            }
        )

    private val session =
        StudioSession(
            prefs,
            UserLabsRepositoryImpl(
                SignedOut,
                prefs,
                FirestoreClient(
                    HttpClient(MockEngine { respondError(NOT_USED) }),
                    SignedOut,
                    projectId = "test",
                ),
            ),
            LabAuthor(ContentRepositoryImpl(NoPacks, NoPacks, prefs), ai),
            ai,
        )

    private val labs =
        TestPacks.labFiles().take(2).mapIndexed { index, file ->
            UserLab("saved-$index", "Lab $index", "electronics", "build", file.readText(), 1L)
        }

    @Test
    fun eachLabOnScreenGetsANewRevision() {
        val start = session.resultRevision
        assertTrue(session.edit(labs[0]))
        assertEquals(start + 1, session.resultRevision)
        assertTrue(session.edit(labs[1]))
        assertEquals(start + 2, session.resultRevision)
        session.startOver()
        assertEquals(start + 3, session.resultRevision)
    }

    @Test
    fun nothingReplacesTheLabWhileItsPictureIsDrawn() = runBlocking {
        // An AI that draws (own keys are hidden for this release, so it is set here, not loaded).
        session.connection.save(
            AiSettings(AiPreset.OPENAI, "sk-test", "gpt-test", AiPreset.OPENAI.baseUrl)
        )
        session.edit(labs[0])
        val drawing = launch { session.drawPicture() }
        yield() // the drawing starts and waits for the AI
        assertTrue(session.drawing, session.pictureError.toString())
        val revision = session.resultRevision

        assertFalse(session.edit(labs[1]))
        session.startOver()
        assertNotNull(session.lab)
        assertEquals(labs[0].id, session.savedId)
        assertEquals(revision, session.resultRevision)

        aiAnswers.complete(Unit)
        drawing.join()
        assertFalse(session.drawing)
        assertTrue(session.edit(labs[1]))
    }

    @Test
    fun aPhotoChosenForAnotherLabIsDropped() {
        session.edit(labs[0])
        val chosenFor = session.resultRevision
        session.edit(labs[1])

        session.usePicture(PHOTO, chosenFor)
        assertEquals("", session.picture)

        session.usePicture(PHOTO, session.resultRevision)
        assertEquals(PHOTO, session.picture)
    }

    @Test
    fun aRequestTheWorkshopCantBuildGetsTheAiReplyAndAnEmailAction() = runBlocking {
        FieldRegistry.register(ElectronicsField)
        val reply =
            "An Arduino isn't in WanadoLabs yet. I could make a lab with a switch and an LED."
        val answer =
            """{"stop_reason":"end_turn","content":[{"type":"text","text":"CANNOT_BUILD\n$reply"}]}"""
        val claude =
            AiClient(
                HttpClient(
                    MockEngine {
                        respond(
                            answer,
                            headers = headersOf(HttpHeaders.ContentType, "application/json"),
                        )
                    }
                ) {
                    install(ContentNegotiation) { json(NetworkJson) }
                }
            )
        val studio =
            StudioSession(
                prefs,
                UserLabsRepositoryImpl(
                    SignedOut,
                    prefs,
                    FirestoreClient(
                        HttpClient(MockEngine { respondError(NOT_USED) }),
                        SignedOut,
                        projectId = "test",
                    ),
                ),
                LabAuthor(ContentRepositoryImpl(NoPacks, NoPacks, prefs), claude),
                claude,
            )
        studio.connection.save(
            AiSettings(AiPreset.CLAUDE, "sk-test", "claude-test", AiPreset.CLAUDE.baseUrl)
        )
        studio.fieldId = ElectronicsField.ID
        studio.request = "Program an Arduino to blink"
        studio.send()

        val last = studio.messages.last()
        assertFalse(last.fromPerson)
        assertFalse(last.isError)
        assertEquals(UiText.Plain(reply), last.text)
        assertEquals("Program an Arduino to blink", last.featureRequest)
        assertEquals(null, studio.lab)
        assertFalse(studio.busy)
    }

    /** No packs: these tests never load content. */
    private object NoPacks : PackSource {
        override val bundled = true

        override suspend fun manifest(): String = error("no packs in this test")

        override suspend fun file(pack: PackInfo, path: String): ByteArray =
            error("no packs in this test")
    }

    private object SignedOut : AuthRepository {
        override val account: Account? = null
        override val signedIn = false

        override suspend fun signUp(name: String, email: String, password: String) =
            Result.failure<Account>(IllegalStateException())

        override suspend fun signIn(email: String, password: String) =
            Result.failure<Account>(IllegalStateException())

        override suspend fun sendPasswordReset(email: String) = Result.success(Unit)

        override fun signOut() = Unit

        override suspend fun deleteAccount() = Result.failure<Unit>(IllegalStateException())

        override suspend fun token() = Result.failure<String>(IllegalStateException())
    }

    private companion object {
        const val PHOTO = "base64-photo"

        /** Saving and syncing are not part of these tests. */
        val NOT_USED = HttpStatusCode.NotImplemented
    }
}
