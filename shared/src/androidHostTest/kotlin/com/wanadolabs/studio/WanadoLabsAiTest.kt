package com.wanadolabs.studio

import com.russhwolf.settings.MapSettings
import com.wanadolabs.BuildKonfig
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.remote.NetworkJson
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/**
 * WanadoLabs AI: the only AI offered while its Worker is set (own keys are hidden for this
 * release), and none without it.
 */
class WanadoLabsAiTest {
    private fun prefs() = PreferencesManager(MapSettings())

    @Test
    fun theOnlyAiOfferedWhenTheWorkerIsSet() {
        assertEquals(listOf(AiPreset.WANADOLABS), AiPreset.offeredFor("https://ai.example.dev"))
    }

    @Test
    fun noAiWhenTheWorkerIsBlank() {
        assertTrue(AiPreset.offeredFor("").isEmpty())
    }

    @Test
    fun aNewLearnerStartsOnItReadyToWrite() {
        assertTrue(BuildKonfig.AI_PROXY_URL.isNotBlank())
        val settings = AiSettings.load(prefs())
        assertEquals(AiPreset.WANADOLABS, settings.preset)
        assertEquals("claude-sonnet-5-5", settings.model)
        assertEquals(BuildKonfig.AI_PROXY_URL.trimEnd('/'), settings.baseUrl)
        assertTrue(settings.ready, "no key is needed")
    }

    @Test
    fun aSavedOwnKeyMovesToItAndTheKeyIsNotUsed() {
        val prefs = prefs()
        AiSettings(AiPreset.CLAUDE, "sk-ant-test", "claude-opus-5-5", AiPreset.CLAUDE.baseUrl)
            .save(prefs)
        val settings = AiSettings.load(prefs)
        assertEquals(AiPreset.WANADOLABS, settings.preset)
        assertEquals("", settings.apiKey)
        assertEquals("claude-sonnet-5-5", settings.model)
    }

    @Test
    fun aChosenModelIsKept() {
        val prefs = prefs()
        AiSettings(AiPreset.WANADOLABS, "", "claude-haiku-5-5", "https://old.example.dev")
            .save(prefs)
        val settings = AiSettings.load(prefs)
        assertEquals("claude-haiku-5-5", settings.model)
        assertEquals(AiPreset.WANADOLABS.baseUrl, settings.baseUrl, "the build's address wins")
    }

    @Test
    fun aReachedLimitSaysTheFreeAiIsUsedUpAndNoKeyIsSent() = runBlocking {
        var sent: HttpRequestData? = null
        val client =
            AiClient(
                HttpClient(
                    MockEngine { request ->
                        sent = request
                        respond(
                            """{"error":{"message":"Daily limit reached"}}""",
                            HttpStatusCode.TooManyRequests,
                            headersOf("Content-Type", "application/json"),
                        )
                    }
                ) {
                    install(ContentNegotiation) { json(NetworkJson) }
                }
            )
        val settings = AiSettings.load(prefs())
        val error = assertFailsWith<AiException> { client.complete(settings, "system", "user") }
        assertEquals(AiProblem.FREE_LIMIT_REACHED, error.problem)
        assertEquals("${settings.baseUrl}/v1/messages", sent!!.url.toString())
        assertNull(sent!!.headers["x-api-key"])
    }

    @Test
    fun aReachedPictureLimitSaysThePicturesAreUsedUpAndNoKeyIsSent() = runBlocking {
        var sent: HttpRequestData? = null
        val client =
            AiClient(
                HttpClient(
                    MockEngine { request ->
                        sent = request
                        respond("", HttpStatusCode.TooManyRequests)
                    }
                ) {
                    install(ContentNegotiation) { json(NetworkJson) }
                }
            )
        val settings = AiSettings.load(prefs())
        assertTrue(settings.canDraw)
        val error =
            assertFailsWith<AiException> {
                client.draw(settings, AiPreset.WANADOLABS.pictureModel, "a lab")
            }
        assertEquals(AiProblem.FREE_PICTURES_USED_UP, error.problem)
        assertEquals("${settings.baseUrl}/images/generations", sent!!.url.toString())
        assertNull(sent!!.headers["Authorization"])
    }

    @Test
    fun anotherProvidersLimitKeepsItsOwnWords() = runBlocking {
        val client =
            AiClient(
                HttpClient(MockEngine { respond("", HttpStatusCode.TooManyRequests) }) {
                    install(ContentNegotiation) { json(NetworkJson) }
                }
            )
        val settings =
            AiSettings(AiPreset.CLAUDE, "sk-ant-test", "claude-opus-5-5", AiPreset.CLAUDE.baseUrl)
        val error = assertFailsWith<AiException> { client.complete(settings, "system", "user") }
        assertEquals(AiProblem.TOO_MANY_REQUESTS, error.problem)
    }
}
