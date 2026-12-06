package com.wanadolabs.community

import com.wanadolabs.TestAuth
import com.wanadolabs.TestFirestore
import com.wanadolabs.TestFirestore.Companion.NAME_ROOT
import com.wanadolabs.TestFirestore.Companion.failure
import com.wanadolabs.TestFirestore.Companion.json
import com.wanadolabs.data.remote.firestore.FirestoreValues
import com.wanadolabs.data.repository.AuthRepository
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.serializer

/**
 * A small Firestore for repository tests, on [TestFirestore]'s mock server: documents by path
 * answer gets (a missing one is Firestore's NOT_FOUND, a [refused] one PERMISSION_DENIED),
 * [queryResult] answers every query, and commits succeed unless [commitFailure] names Google's
 * error code. What the app sent is in [commits].
 */
class FakeFirestore(auth: AuthRepository = TestAuth.signedIn(UID)) {
    private val server = TestFirestore(auth)
    val client = server.client
    val requests = server.requests

    private val documents = HashMap<String, String>()
    val refused = HashSet<String>()
    var queryResult: List<String> = emptyList()
    var commitFailure: String? = null
    /** Runs as a commit arrives, before it is answered: another device's change meanwhile. */
    var onCommit: () -> Unit = {}

    init {
        server.reply = { request ->
            val url = request.url.toString().removePrefix(TestFirestore.DOCUMENTS_URL + "/")
            when {
                request.method == HttpMethod.Get && url in refused ->
                    failure(HttpStatusCode.Forbidden, "PERMISSION_DENIED")
                request.method == HttpMethod.Get ->
                    documents[url]?.let { json(it) }
                        ?: failure(HttpStatusCode.NotFound, "NOT_FOUND", "Document not found")
                url.endsWith(":runQuery") ->
                    json(
                        if (queryResult.isEmpty()) """[{"readTime": "$TIME"}]"""
                        else queryResult.joinToString(",", "[", "]") { """{"document": $it}""" }
                    )
                url.endsWith(":commit") -> {
                    onCommit()
                    commitFailure?.let { failure(HttpStatusCode.Conflict, it) } ?: json("{}")
                }
                else -> error("Not expected in these tests: $url")
            }
        }
    }

    /** Stores [value] at [path] for gets. */
    fun <T> put(path: String, value: T, serializer: KSerializer<T>) {
        documents[path] = document(path, value, serializer)
    }

    inline fun <reified T> put(path: String, value: T) = put(path, value, serializer<T>())

    /** [value] at [path] as Firestore returns a document. */
    fun <T> document(path: String, value: T, serializer: KSerializer<T>): String =
        """{"name": "$NAME_ROOT/$path", "fields": ${FirestoreValues.encode(serializer, value)},""" +
            """ "updateTime": "$TIME"}"""

    /** The writes of every commit sent, in order. */
    val commits: List<List<JsonObject>>
        get() =
            requests
                .filter { it.url.toString().endsWith(":commit") }
                .map { server.body(it)["writes"]!!.jsonArray.map { write -> write.jsonObject } }

    /** The structured queries sent, in order. */
    val queries: List<JsonObject>
        get() =
            requests
                .filter { it.url.toString().endsWith(":runQuery") }
                .map { server.body(it)["structuredQuery"]!!.jsonObject }

    companion object {
        const val UID = "learner1"
        const val TIME = "2026-12-06T10:00:00Z"
    }
}

/** The path (from the database root) a write in a commit names. */
val JsonObject.path: String
    get() =
        (this["update"]?.jsonObject?.get("name") ?: this["delete"])!!
            .jsonPrimitive
            .content
            .removePrefix("$NAME_ROOT/")

/** The write in [writes] to [path]. */
fun List<JsonObject>.writeTo(path: String): JsonObject = single { it.path == path }

/** The typed fields a set write sends. */
val JsonObject.fields: JsonObject
    get() = this["update"]!!.jsonObject["fields"]!!.jsonObject

/**
 * Each field transform of a write as `field: what`, such as `stats.likes: 1` or `createdAt: now`.
 */
val JsonObject.transforms: List<String>
    get() =
        (this["updateTransforms"] as? JsonArray).orEmpty().map {
            val transform = it.jsonObject
            val field = transform["fieldPath"]!!.jsonPrimitive.content
            val increment = transform["increment"]?.jsonObject?.get("integerValue")
            "$field: ${increment?.jsonPrimitive?.content ?: "now"}"
        }

/** The precondition of a write, as Firestore reads it, or null. */
val JsonObject.precondition: String?
    get() = this["currentDocument"]?.toString()

/** The fields a merge write changes, or null for a write that replaces the document. */
val JsonObject.mask: List<String>?
    get() =
        this["updateMask"]?.jsonObject?.get("fieldPaths")?.jsonArray?.map {
            it.jsonPrimitive.content
        }

/** A string field of typed [fields][JsonObject.fields]. */
fun JsonObject.stringField(name: String): String =
    this[name]!!.jsonObject["stringValue"]!!.jsonPrimitive.content

/** An integer field of typed fields, as Firestore writes it (a string of digits). */
fun JsonObject.integerField(name: String): String =
    this[name]!!.jsonObject["integerValue"]!!.jsonPrimitive.content

/** A map field's own typed fields. */
fun JsonObject.mapField(name: String): JsonObject =
    this[name]!!.jsonObject["mapValue"]!!.jsonObject["fields"]!!.jsonObject
