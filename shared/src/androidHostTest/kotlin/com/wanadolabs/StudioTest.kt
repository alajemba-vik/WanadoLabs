package com.wanadolabs

import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.jsonOf
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.string
import com.wanadolabs.core.json.toJson
import com.wanadolabs.data.model.AccountProblem
import com.wanadolabs.data.repository.AuthRepositoryImpl
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.studio.LabAuthor
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * The pieces of Lab Studio that don't need a network: JSON writing, answer parsing and the lab
 * checker.
 */
class StudioTest {
    private fun lab(path: String) = TestPacks.text(path)

    @Test
    fun jsonWriterRoundTrips() {
        val parsed =
            jsonOf(
                "text" to "quote \" slash \\ newline \n tab \t é",
                "n" to 3,
                "x" to 2.5,
                "neg" to -1,
                "ok" to true,
                "list" to listOf(1, "a", null),
                "obj" to mapOf("k" to "v"),
            )
        assertEquals(parsed, parseJson(parsed.toJson()))
        assertEquals(parsed, parseJson(parsed.toJson(pretty = true)))
        assertEquals("{\"n\":3}", jsonOf("n" to 3.0).toJson())
    }

    @Test
    fun everyBundledLabRoundTripsThroughTheWriter() {
        TestPacks.labFiles().forEach {
            val parsed = parseJson(it.readText())
            assertEquals(parsed, parseJson(parsed.toJson()), it.path)
        }
    }

    @Test
    fun extractsTheLabFromAnAnswer() {
        val answer = "This lab teaches pairs of memory.\n\n```json\n{\"title\": \"A\"}\n```\n"
        assertEquals("{\"title\": \"A\"}", LabAuthor.extractJson(answer))
        assertEquals("This lab teaches pairs of memory.", LabAuthor.summaryOf(answer))
        assertEquals("{\"a\": {\"b\": 1}}", LabAuthor.extractJson("Sure! {\"a\": {\"b\": 1}} done"))
        assertNull(LabAuthor.extractJson("no json here"))
    }

    /**
     * Lab Studio's "See an example" replays this answer through the real checker, so it must pass
     * it.
     */
    @Test
    fun studioExamplePassesTheChecker() {
        val file =
            listOf(
                    "src/commonMain/composeResources/files/studio",
                    "shared/src/commonMain/composeResources/files/studio",
                )
                .map { File(it, "example-electronics.txt") }
                .first { it.isFile }
        val (json, problems) = LabAuthor.check(file.readText(), ElectronicsField)
        assertTrue(problems.isEmpty(), "example: $problems")
        assertNotNull(json)
    }

    @Test
    fun checkerAcceptsAWorkingLabAndPinsAppOwnedFields() {
        for ((path, field) in
            listOf(
                "electronics-p1/1/labs/04.json" to ElectronicsField,
                "hardware-p4/1/labs/15.json" to HardwareField,
            )) {
            val (json, problems) =
                LabAuthor.check("Here you go.\n```json\n${lab(path)}\n```", field)
            assertTrue(problems.isEmpty(), "$path: $problems")
            val parsed = parseJson(assertNotNull(json))
            assertTrue(parsed["id"]!!.string!!.startsWith("user/"))
            assertEquals("mine", parsed["project"]!!.string)
        }
    }

    @Test
    fun checkerReportsBrokenLabs() {
        val good = parseJson(lab("hardware-p1/1/labs/02.json")) as JsonObject
        // An invented part type, and a solution that no longer finishes the lab.
        val badPart =
            JsonObject(good + ("tray" to JsonArray(listOf(jsonOf("type" to "flux-capacitor")))))
        assertTrue(
            LabAuthor.check("```json\n${badPart.toJson()}\n```", HardwareField).second.any {
                "flux-capacitor" in it
            }
        )
        val noSolution = JsonObject(good + ("solution" to JsonArray(listOf(jsonOf("next" to 1)))))
        assertTrue(
            LabAuthor.check("```json\n${noSolution.toJson()}\n```", HardwareField)
                .second
                .isNotEmpty()
        )
        assertTrue(
            LabAuthor.check("```json\n{not json\n```", HardwareField)
                .second
                .single()
                .startsWith("The JSON is not valid")
        )
        assertTrue(LabAuthor.check("I can't do that.", HardwareField).second.isNotEmpty())
    }

    @Test
    fun firebaseErrorsNameTheirProblem() {
        assertEquals(
            AccountProblem.EMAIL_EXISTS,
            AuthRepositoryImpl.accountError("EMAIL_EXISTS")?.problem,
        )
        assertEquals(
            AccountProblem.WEAK_PASSWORD,
            AuthRepositoryImpl.accountError(
                    "WEAK_PASSWORD : Password should be at least 6 characters"
                )
                ?.problem,
        )
        val unknown = AuthRepositoryImpl.accountError("QUOTA_EXCEEDED")
        assertEquals(AccountProblem.OTHER_CODE, unknown?.problem)
        assertEquals("Quota exceeded", unknown?.detail)
        assertEquals(null, AuthRepositoryImpl.accountError(""))
    }
}
