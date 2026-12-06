package com.wanadolabs.safety

import com.wanadolabs.TestAuth
import com.wanadolabs.TestFirestore
import com.wanadolabs.TestFirestore.Companion.DOCUMENTS_URL
import com.wanadolabs.TestFirestore.Companion.json
import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.safety.ReportOutcome
import com.wanadolabs.data.safety.ReportReason
import com.wanadolabs.data.safety.SafetyException
import com.wanadolabs.data.safety.SafetyPolicy
import com.wanadolabs.data.safety.SafetyProblem
import com.wanadolabs.data.safety.SafetyRepositoryImpl
import com.wanadolabs.data.safety.SocialPreferences
import com.wanadolabs.safety.Replies.fields
import com.wanadolabs.safety.Replies.path
import com.wanadolabs.safety.Replies.writes
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking

/** Blocking, preferences and reports against a mock Firestore. */
class SafetyRepositoryTest {
    private val firestore = TestFirestore()
    private val now = Instant.parse(Replies.TIME)
    private val safety =
        SafetyRepositoryImpl(
            TestAuth.signedIn("u1"),
            firestore.client,
            object : Clock {
                override fun now() = now
            },
        )

    @Test
    fun blockingWritesTheBlockWithTheServersTime() = runBlocking {
        safety.block("u2").getOrThrow()

        val write = firestore.writes(firestore.requests.single()).single()
        assertEquals("users/u1/blocks/u2", write.path())
        assertEquals(
            NetworkJson.parseToJsonElement(
                """[{"fieldPath": "createdAt", "setToServerValue": "REQUEST_TIME"}]"""
            ),
            write["updateTransforms"],
        )
    }

    @Test
    fun aLearnerCantBlockThemselves() {
        runBlocking {
            assertIs<IllegalArgumentException>(safety.block("u1").exceptionOrNull())
        }
    }

    @Test
    fun preferencesStoreOnlyTheMutedCategories() = runBlocking {
        safety
            .savePreferences(
                SocialPreferences(
                    allowRematchInvites = false,
                    mutedActivity = setOf(ActivityCategory.LEAGUE_ROUND_STARTED),
                )
            )
            .getOrThrow()

        val write = firestore.writes(firestore.requests.single()).single()
        assertEquals("users/u1/settings/preferences", write.path())
        assertEquals(
            NetworkJson.parseToJsonElement(
                """{"allowRematchInvites": {"booleanValue": false},
                "activity": {"mapValue": {"fields": {
                  "league_round_started": {"booleanValue": false}}}}}"""
            ),
            write.fields(),
        )
    }

    @Test
    fun preferencesReadBackAndDefaultWhenNeverSaved() = runBlocking {
        firestore.reply = {
            json(
                Replies.document(
                    "users/u1/settings/preferences",
                    "allowRematchInvites" to Replies.boolean(true),
                    "activity" to Replies.map("challenge_completed" to Replies.boolean(false)),
                )
            )
        }
        assertEquals(
            SocialPreferences(true, setOf(ActivityCategory.CHALLENGE_COMPLETED)),
            safety.preferences().getOrThrow(),
        )

        firestore.reply = { respond("", HttpStatusCode.NotFound) }
        assertEquals(SocialPreferences(), safety.preferences().getOrThrow())
    }

    @Test
    fun aReportIsCountedInTheReportersWindowInTheSameCommit() = runBlocking {
        firestore.reply = { request ->
            if (request.method == HttpMethod.Get) respond("", HttpStatusCode.NotFound)
            else json("{}")
        }
        safety.reportLearner("u2", ReportReason.HARASSMENT, "  Rude names  ").getOrThrow()

        val (reportGet, windowGet, commit) = firestore.requests
        assertEquals("$DOCUMENTS_URL/reports/u1~learner~u2", reportGet.url.toString())
        assertEquals("$DOCUMENTS_URL/limits/u1/actions/report", windowGet.url.toString())
        val (report, window) = firestore.writes(commit)
        assertEquals("reports/u1~learner~u2", report.path())
        assertEquals(
            NetworkJson.parseToJsonElement(
                """{"reporterId": {"stringValue": "u1"}, "kind": {"stringValue": "learner"},
                "targetId": {"stringValue": "u2"}, "reason": {"stringValue": "harassment"},
                "note": {"stringValue": "Rude names"}, "status": {"stringValue": "open"}}"""
            ),
            report.fields(),
        )
        assertEquals("""{"exists":false}""", report["currentDocument"].toString())
        assertEquals("limits/u1/actions/report", window.path())
    }

    @Test
    fun aSecondReportOfTheSameTargetIsAlreadyReported() = runBlocking {
        firestore.reply = {
            json(
                Replies.document(
                    "reports/u1~lab~L",
                    "reporterId" to Replies.string("u1"),
                    "kind" to Replies.string("lab"),
                    "targetId" to Replies.string("L"),
                    "reason" to Replies.string("broken"),
                )
            )
        }
        val failure = safety.reportLab("L", ReportReason.BROKEN, "").exceptionOrNull()
        assertEquals(SafetyProblem.ALREADY_REPORTED, assertIs<SafetyException>(failure).problem)
        assertEquals(1, firestore.requests.size)
    }

    @Test
    fun aSpentWindowRefusesBeforeTheRulesWould() = runBlocking {
        firestore.reply = { request ->
            if (request.url.encodedPath.endsWith("/report"))
                json(
                    Replies.document(
                        "limits/u1/actions/report",
                        "count" to Replies.integer(SafetyPolicy.REPORTS_PER_DAY),
                        "start" to Replies.timestamp("2026-12-06T09:00:00Z"),
                    )
                )
            else respond("", HttpStatusCode.NotFound)
        }
        val failure = safety.reportLab("L", ReportReason.HARMFUL, "").exceptionOrNull()
        assertEquals(SafetyProblem.REPORT_LIMIT_REACHED, assertIs<SafetyException>(failure).problem)
        assertTrue(firestore.requests.none { it.method == HttpMethod.Post })
    }

    @Test
    fun aLongNoteIsRefusedAndALabOnlyReasonCantReportALearner() = runBlocking {
        val note = "x".repeat(SafetyPolicy.REPORT_NOTE_MAX + 1)
        val failure = safety.reportLab("L", ReportReason.HARMFUL, note).exceptionOrNull()
        assertEquals(SafetyProblem.NOTE_TOO_LONG, assertIs<SafetyException>(failure).problem)
        assertFailsWith<IllegalArgumentException> {
            safety.reportLearner("u2", ReportReason.BROKEN, "").getOrThrow()
        }
        assertTrue(firestore.requests.isEmpty())
    }

    @Test
    fun closingAReportSetsItsOutcomeAndTime() = runBlocking {
        safety.closeReport("u2~learner~u3", ReportOutcome.NO_ACTION).getOrThrow()

        val write = firestore.writes(firestore.requests.single()).single()
        assertEquals("reports/u2~learner~u3", write.path())
        assertEquals("""{"fieldPaths":["status","outcome"]}""", write["updateMask"].toString())
        assertEquals(
            NetworkJson.parseToJsonElement(
                """[{"fieldPath": "closedAt", "setToServerValue": "REQUEST_TIME"}]"""
            ),
            write["updateTransforms"],
        )
        assertEquals("""{"exists":true}""", write["currentDocument"].toString())
    }

    @Test
    fun signedOutEveryCallAsksToSignIn() = runBlocking {
        val signedOut = SafetyRepositoryImpl(TestAuth.signedOut, firestore.client)
        val failure = assertIs<SafetyException>(signedOut.blocked().exceptionOrNull())
        assertEquals(SafetyProblem.SIGN_IN_FIRST, failure.problem)
    }
}
