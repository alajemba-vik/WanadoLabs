package com.wanadolabs

import com.russhwolf.settings.MapSettings
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.PackInfo
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.PackSource
import com.wanadolabs.data.repository.ContentRepositoryImpl
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.studio.AiClient
import com.wanadolabs.studio.AiException
import com.wanadolabs.studio.AiPreset
import com.wanadolabs.studio.AiProblem
import com.wanadolabs.studio.AiSettings
import com.wanadolabs.studio.AuthorStep
import com.wanadolabs.studio.LabAuthor
import com.wanadolabs.studio.LabOutOfScope
import com.wanadolabs.ui.screens.studio.featureRequestUri
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Lab Studio's answer for a request the workshop can't build: the AI writes no lab, starts with the
 * marker, and the author hands its words to the conversation without retrying.
 */
class StudioOutOfScopeTest {
    @Test
    fun markerWithWordsGivesTheReply() {
        val answer =
            "CANNOT_BUILD\nAn Arduino isn't in WanadoLabs yet.\n\nI could make a lab where you light an LED with a switch."
        assertEquals(
            "An Arduino isn't in WanadoLabs yet. I could make a lab where you light an LED with a switch.",
            LabAuthor.outOfScopeReply(answer),
        )
    }

    @Test
    fun markerIsReadThroughWhitespaceFencesAndMarkdown() {
        val expected = "Soldering isn't in WanadoLabs yet. Try a series circuit."
        for (answer in
            listOf(
                "\n\n   CANNOT_BUILD   \n  Soldering isn't in WanadoLabs yet. Try a series circuit.  \n",
                "```\nCANNOT_BUILD\nSoldering isn't in WanadoLabs yet. Try a series circuit.\n```",
                "```text\nCANNOT_BUILD\nSoldering isn't in WanadoLabs yet.\nTry a series circuit.\n```\n",
                "**CANNOT_BUILD**\nSoldering isn't in WanadoLabs yet. Try a series circuit.",
                "`CANNOT_BUILD`: Soldering isn't in WanadoLabs yet. Try a series circuit.",
                "cannot build - Soldering isn't in WanadoLabs yet. Try a series circuit.",
                // Words before the marker, in an answer with no lab.
                "Soldering isn't in WanadoLabs yet.\nCANNOT_BUILD\nTry a series circuit.",
            )) assertEquals(expected, LabAuthor.outOfScopeReply(answer), answer)
        assertEquals("", LabAuthor.outOfScopeReply("CANNOT_BUILD"))
    }

    @Test
    fun normalLabsAreUnaffected() {
        assertNull(LabAuthor.outOfScopeReply(studioExample()))
        assertNull(LabAuthor.outOfScopeReply(""))
        assertNull(
            LabAuthor.outOfScopeReply("This lab lights an LED.\n```json\n{\"title\":\"A\"}\n```")
        )
        // A lab's own text mentioning the words further down doesn't count.
        assertNull(
            LabAuthor.outOfScopeReply(
                "Build a circuit.\n```json\n{\"say\":\"CANNOT_BUILD here\"}\n```\nCANNOT_BUILD"
            )
        )
        assertNull(LabAuthor.outOfScopeReply("Cannot builder is not the marker."))
    }

    @Test
    fun outOfScopeAnswerIsHandedBackWithoutRetrying() = runBlocking {
        val reply =
            "Phone repairs aren't in WanadoLabs yet. I could make a lab about a torch circuit."
        val author = authorAnswering("CANNOT_BUILD\n$reply")
        val steps = ArrayList<AuthorStep>()
        val error =
            assertFailsWith<LabOutOfScope> {
                author.lab.write(SETTINGS, ElectronicsField.ID, "Fix my phone screen", null) {
                    steps.add(it)
                }
            }
        assertEquals(reply, error.reply)
        assertEquals(1, author.calls)
        assertFalse(steps.any { it is AuthorStep.Fixing || it == AuthorStep.Testing }, "$steps")
    }

    @Test
    fun aLabThatNeverWorksStillFailsAfterEveryTry() = runBlocking {
        val author = authorAnswering("Here is a lab.\n```json\n{\"title\":\"A\",\"steps\":[]}\n```")
        val error =
            assertFailsWith<AiException> {
                author.lab.write(SETTINGS, ElectronicsField.ID, "Light an LED", null) {}
            }
        assertEquals(AiProblem.NO_WORKING_LAB, error.problem)
        assertEquals(LabAuthor.MAX_ATTEMPTS, author.calls)
    }

    @Test
    fun featureRequestEmailIsEncoded() {
        assertEquals(
            "mailto:alaje.vik@gmail.com?subject=WanadoLabs%20feature%20request&body=An%20Arduino%0A%26%20more%3F",
            featureRequestUri("WanadoLabs feature request", "An Arduino\n& more?"),
        )
    }

    private class FakeAuthor(val lab: LabAuthor, private val counter: () -> Int) {
        val calls: Int
            get() = counter()
    }

    /** A lab author whose AI always gives [text], counting the calls. */
    private fun authorAnswering(text: String): FakeAuthor {
        FieldRegistry.register(ElectronicsField)
        var calls = 0
        val body = buildJsonObject {
            put("type", "message")
            put("role", "assistant")
            put("stop_reason", "end_turn")
            put(
                "content",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("type", "text")
                            put("text", text)
                        }
                    )
                },
            )
        }
            .toString()
        val http =
            HttpClient(
                MockEngine {
                    calls++
                    respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                }
            ) {
                install(ContentNegotiation) { json(NetworkJson) }
            }
        val prefs = PreferencesManager(MapSettings())
        val lab = LabAuthor(ContentRepositoryImpl(NoPacks, NoPacks, prefs), AiClient(http))
        return FakeAuthor(lab) { calls }
    }

    private fun studioExample(): String =
        listOf(
                "src/commonMain/composeResources/files/studio",
                "shared/src/commonMain/composeResources/files/studio",
            )
            .map { File(it, "example-electronics.txt") }
            .first { it.isFile }
            .readText()

    /** No packs: the prompt is built from the field alone. */
    private object NoPacks : PackSource {
        override val bundled = true

        override suspend fun manifest(): String = error("no packs in this test")

        override suspend fun file(pack: PackInfo, path: String): ByteArray =
            error("no packs in this test")
    }

    private companion object {
        val SETTINGS =
            AiSettings(AiPreset.CLAUDE, "sk-test", "claude-test", AiPreset.CLAUDE.baseUrl)
    }
}
