package com.wanadolabs

import com.wanadolabs.TestFirestore.Companion.failure
import com.wanadolabs.TestFirestore.Companion.json
import com.wanadolabs.data.remote.NetworkException
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.firestore.Direction
import com.wanadolabs.data.remote.firestore.DocumentIds
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.Filter
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.Operator
import com.wanadolabs.data.remote.firestore.Order
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.QueryScope
import com.wanadolabs.data.remote.firestore.RateLimits
import com.wanadolabs.data.remote.firestore.RateWindow
import com.wanadolabs.data.remote.firestore.SetMode
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The Firestore client against a mock server: what it sends (addresses, typed values, queries,
 * commits) and how it reads replies and failures, as Firestore's REST API documents them.
 */
class FirestoreClientTest {
    @Serializable
    data class Score(val name: String, val stars: Int, val ratio: Double, val tags: List<String>)

    @Serializable
    data class Entry(
        val score: Score,
        val total: Long,
        val done: Boolean,
        val at: Instant? = null,
        val byLab: Map<String, Int> = emptyMap(),
    )

    private val firestore = TestFirestore()
    private val requests = firestore.requests

    private fun client() = firestore.client

    private fun setReply(answer: MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) {
        firestore.reply = answer
    }

    @Test
    fun getReadsTypedValuesWithTheSignedInToken() = runBlocking {
        setReply { json(ENTRY_DOCUMENT) }
        val document = assertNotNull(client().get<Entry>("users/u1/entries/e1"))

        val request = requests.single()
        assertEquals("$DOCUMENTS/users/u1/entries/e1", request.url.toString())
        assertEquals("Bearer id-token", request.headers[HttpHeaders.Authorization])
        assertEquals("users/u1/entries/e1", document.path)
        assertEquals("e1", document.id)
        assertEquals(Instant.parse("2026-12-06T10:00:00.5Z"), document.updateTime)
        assertEquals(
            Entry(
                Score("Ada", 3, 0.5, listOf("a", "b")),
                total = 12,
                done = true,
                at = Instant.parse("2026-12-06T09:00:00Z"),
                byLab = mapOf("x" to 2),
            ),
            document.data,
        )
    }

    @Test
    fun aMissingDocumentIsNullButAMissingDatabaseFails() = runBlocking {
        // Firestore names the missing document's path, which contains "databases".
        setReply {
            failure(
                HttpStatusCode.NotFound,
                "NOT_FOUND",
                "Document \"projects/p/databases/(default)/documents/users/u1/entries/none\" " +
                    "not found.",
            )
        }
        assertNull(client().get<Entry>("users/u1/entries/none"))

        setReply {
            failure(HttpStatusCode.NotFound, "NOT_FOUND", "The database (default) does not exist")
        }
        val error = assertFailsWith<FirestoreException> { client().get<Entry>("a/b") }
        assertEquals(FirestoreProblem.NO_DATABASE, error.problem)
    }

    @Test
    fun signedOutCallsCarryNoToken() = runBlocking {
        val signedOut = TestFirestore(TestAuth.signedOut)
        signedOut.reply = { json(ENTRY_DOCUMENT) }
        signedOut.client.get<Entry>("users/u1/entries/e1")
        assertNull(signedOut.requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun queriesPageWithACursorAfterTheLastDocument() = runBlocking {
        val query =
            FirestoreQuery(
                "attempts",
                parent = "challenges/c1",
                filters = listOf(Filter("state", Operator.EQUAL, "finished")),
                orderBy = listOf(Order("score.stars", Direction.DESCENDING)),
                limit = 1,
            )
        setReply { json("""[{"document": $ENTRY_DOCUMENT, "readTime": "2026-12-06T10:00:00Z"}]""") }
        val first = client().query<Entry>(query)
        assertEquals(listOf("e1"), first.items.map { it.id })
        val cursor = assertNotNull(first.next, "A full page may have more after it")

        setReply { json("""[{"readTime": "2026-12-06T10:00:00Z"}]""") }
        val second = client().query<Entry>(query, after = cursor)
        assertEquals(emptyList(), second.items)
        assertNull(second.next)

        assertEquals("$DOCUMENTS/challenges/c1:runQuery", requests[0].url.toString())
        val sent = body(requests[1])["structuredQuery"]!!.jsonObject
        assertEquals(
            """[{"collectionId":"attempts","allDescendants":false}]""",
            sent["from"].toString(),
        )
        assertEquals(
            """{"fieldFilter":{"field":{"fieldPath":"state"},"op":"EQUAL",""" +
                """"value":{"stringValue":"finished"}}}""",
            sent["where"].toString(),
        )
        // The document name is the last sort key, in the direction of the one before it.
        assertEquals(
            listOf("score.stars" to "DESCENDING", "__name__" to "DESCENDING"),
            sent["orderBy"]!!.jsonArray.map {
                it.jsonObject["field"]!!.jsonObject["fieldPath"]!!.jsonPrimitive.content to
                    it.jsonObject["direction"]!!.jsonPrimitive.content
            },
        )
        assertEquals(
            """{"values":[{"integerValue":"3"},""" +
                """{"referenceValue":"$NAME_ROOT/users/u1/entries/e1"}],"before":false}""",
            sent["startAt"].toString(),
        )
        assertEquals("1", sent["limit"]!!.jsonPrimitive.content)
    }

    @Test
    fun collectionGroupQueriesAndCountsGoToTheRoot() = runBlocking {
        setReply {
            json(
                """[{"result": {"aggregateFields": {"count": {"integerValue": "7"}}},
                "readTime": "2026-12-06T10:00:00Z"}]"""
            )
        }
        val query =
            FirestoreQuery(
                "members",
                scope = QueryScope.COLLECTION_GROUP,
                filters = listOf(Filter("uid", Operator.EQUAL, "u1")),
            )
        assertEquals(7L, client().count(query))

        val request = requests.single()
        assertEquals("$DOCUMENTS:runAggregationQuery", request.url.toString())
        val structured =
            body(request)["structuredAggregationQuery"]!!.jsonObject["structuredQuery"]!!.jsonObject
        assertEquals(
            """[{"collectionId":"members","allDescendants":true}]""",
            structured["from"].toString(),
        )
        assertNull(structured["orderBy"])
        assertNull(structured["limit"])
    }

    @Test
    fun commitsSendTypedFieldsMasksTransformsAndPreconditions() = runBlocking {
        val entry = Entry(Score("Ada", 3, 2.0, listOf("a")), total = 12, done = false)
        client()
            .commit(
                DocumentWrite.set(
                    "users/u1/entries/e1",
                    entry,
                    mode = SetMode.MERGE,
                    transforms =
                        listOf(
                            FieldTransform.ServerTime("at"),
                            FieldTransform.Increment("byLab.x", 1),
                        ),
                    precondition = Precondition.Exists(false),
                    remove = listOf("old"),
                ),
                DocumentWrite.delete(
                    "users/u1/entries/e0",
                    Precondition.UpdatedAt(Instant.parse("2026-12-06T10:00:00.5Z")),
                ),
            )

        val request = requests.single()
        assertEquals("$DOCUMENTS:commit", request.url.toString())
        val (update, delete) = body(request)["writes"]!!.jsonArray.map { it.jsonObject }
        assertEquals(
            NetworkJson.parseToJsonElement(
                """
                {
                  "update": {
                    "name": "$NAME_ROOT/users/u1/entries/e1",
                    "fields": {
                      "score": {"mapValue": {"fields": {
                        "name": {"stringValue": "Ada"},
                        "stars": {"integerValue": "3"},
                        "ratio": {"doubleValue": 2.0},
                        "tags": {"arrayValue": {"values": [{"stringValue": "a"}]}}
                      }}},
                      "total": {"integerValue": "12"},
                      "done": {"booleanValue": false},
                      "byLab": {"mapValue": {"fields": {}}}
                    }
                  },
                  "updateMask": {"fieldPaths": ["score", "total", "done", "byLab", "old"]},
                  "updateTransforms": [
                    {"fieldPath": "at", "setToServerValue": "REQUEST_TIME"},
                    {"fieldPath": "byLab.x", "increment": {"integerValue": "1"}}
                  ],
                  "currentDocument": {"exists": false}
                }
                """
            ),
            update,
        )
        assertEquals(
            NetworkJson.parseToJsonElement(
                """{"delete": "$NAME_ROOT/users/u1/entries/e0",
                "currentDocument": {"updateTime": "2026-12-06T10:00:00.500Z"}}"""
            ),
            delete,
        )
    }

    @Test
    fun aTimestampValueIsWrittenAsATimestamp() = runBlocking {
        val at = Instant.parse("2026-12-06T09:00:00Z")
        client().commit(DocumentWrite.set("a/b", RateWindow(count = 2, start = at)))
        val fields =
            body(requests.single())["writes"]!!
                .jsonArray[0]
                .jsonObject["update"]!!
                .jsonObject["fields"]!!
                .jsonObject
        assertEquals("""{"timestampValue":"2026-12-06T09:00:00Z"}""", fields["start"].toString())
    }

    @Test
    fun failuresBecomeTypedProblems() = runBlocking {
        val cases =
            listOf(
                Triple(
                    HttpStatusCode.Forbidden,
                    "PERMISSION_DENIED",
                    FirestoreProblem.PERMISSION_DENIED,
                ),
                Triple(HttpStatusCode.Conflict, "ALREADY_EXISTS", FirestoreProblem.CONFLICT),
                Triple(HttpStatusCode.Conflict, "ABORTED", FirestoreProblem.CONFLICT),
                Triple(HttpStatusCode.BadRequest, "FAILED_PRECONDITION", FirestoreProblem.CONFLICT),
                Triple(
                    HttpStatusCode.TooManyRequests,
                    "RESOURCE_EXHAUSTED",
                    FirestoreProblem.RATE_LIMITED,
                ),
                Triple(
                    HttpStatusCode.ServiceUnavailable,
                    "UNAVAILABLE",
                    FirestoreProblem.UNAVAILABLE,
                ),
                Triple(HttpStatusCode.InternalServerError, "INTERNAL", FirestoreProblem.UNEXPECTED),
            )
        for ((status, code, problem) in cases) {
            setReply { failure(status, code, "Refused") }
            val error =
                assertFailsWith<FirestoreException> { client().commit(DocumentWrite.delete("a/b")) }
            assertEquals(problem, error.problem, code)
            assertEquals(status.value, error.status)
        }
        // A query that needs an index Firestore lacks, reported in a list as queries are.
        setReply {
            respond(
                """[{"error": {"code": 400, "status": "FAILED_PRECONDITION",
                "message": "The query requires an index. You can create it here: …"}}]""",
                HttpStatusCode.BadRequest,
                headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val missingIndex =
            assertFailsWith<FirestoreException> { client().query<Entry>(FirestoreQuery("x")) }
        assertEquals(FirestoreProblem.MISSING_INDEX, missingIndex.problem)
        // A reply in a shape nobody expects is unexpected, not a crash.
        setReply { json("<html>proxy</html>") }
        val unreadable = assertFailsWith<FirestoreException> { client().get<Entry>("a/b") }
        assertEquals(FirestoreProblem.UNEXPECTED, unreadable.problem)
    }

    @Test
    fun anUnreachableServerIsANetworkProblem() = runBlocking {
        setReply { throw IOException("offline") }
        val error = assertFailsWith<NetworkException> { client().get<Entry>("a/b") }
        assertEquals("firestore.googleapis.com", error.host)
    }

    @Test
    fun rateWindowsCountOnceThenStartAgain() = runBlocking {
        val now = Instant.parse("2026-12-06T12:00:00Z")
        val opened = now - 1.hours
        val window =
            FirestoreDocument(
                "limits/u1/actions/invite",
                RateWindow(count = 3, start = opened),
                updateTime = opened,
            )
        assertTrue(RateLimits.isSpent(window, now, max = 3))
        assertTrue(!RateLimits.isSpent(window, now + RateLimits.WINDOW, max = 3))
        client()
            .commit(
                RateLimits.countOne("u1", "invite", window, now),
                RateLimits.countOne("u1", "invite", window, now + RateLimits.WINDOW),
                RateLimits.countOne("u1", "report", null, now),
            )
        val (counted, restarted, first) =
            body(requests.single())["writes"]!!.jsonArray.map { it.jsonObject }
        assertEquals(
            """[{"fieldPath":"count","increment":{"integerValue":"1"}}]""",
            counted["updateTransforms"].toString(),
        )
        assertEquals(
            """{"updateTime":"2026-12-06T11:00:00Z"}""",
            counted["currentDocument"].toString(),
        )
        assertEquals(
            """{"count":{"integerValue":"1"}}""",
            restarted["update"]!!.jsonObject["fields"].toString(),
        )
        assertEquals(
            """[{"fieldPath":"start","setToServerValue":"REQUEST_TIME"}]""",
            restarted["updateTransforms"].toString(),
        )
        assertEquals("""{"exists":false}""", first["currentDocument"].toString())
    }

    @Test
    fun idsAndTokensAreUrlSafeAndUnguessablyLong() {
        val tokens = List(1_000) { DocumentIds.newToken() }
        assertEquals(tokens.size, tokens.toSet().size)
        assertTrue(tokens.all(DocumentIds::isToken))
        assertTrue(tokens.all { it.matches(Regex("[A-Za-z0-9_-]{22}")) })
        assertTrue(DocumentIds.newDocumentId().matches(Regex("[A-Za-z0-9_-]{20}")))
        assertTrue(!DocumentIds.isToken("not a token"))
    }

    private fun body(request: HttpRequestData): JsonObject = firestore.body(request)

    private companion object {
        const val NAME_ROOT = TestFirestore.NAME_ROOT
        const val DOCUMENTS = TestFirestore.DOCUMENTS_URL

        const val ENTRY_DOCUMENT =
            """{
              "name": "$NAME_ROOT/users/u1/entries/e1",
              "fields": {
                "score": {"mapValue": {"fields": {
                  "name": {"stringValue": "Ada"},
                  "stars": {"integerValue": "3"},
                  "ratio": {"doubleValue": 0.5},
                  "tags": {"arrayValue": {"values": [{"stringValue": "a"}, {"stringValue": "b"}]}}
                }}},
                "total": {"integerValue": "12"},
                "done": {"booleanValue": true},
                "at": {"timestampValue": "2026-12-06T09:00:00Z"},
                "byLab": {"mapValue": {"fields": {"x": {"integerValue": "2"}}}},
                "unknown": {"nullValue": null}
              },
              "createTime": "2026-12-06T09:00:00Z",
              "updateTime": "2026-12-06T10:00:00.500Z"
            }"""
    }
}
