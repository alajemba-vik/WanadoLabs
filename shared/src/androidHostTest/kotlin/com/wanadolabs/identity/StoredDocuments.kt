package com.wanadolabs.identity

import com.wanadolabs.TestFirestore
import com.wanadolabs.TestFirestore.Companion.failure
import com.wanadolabs.TestFirestore.Companion.json
import com.wanadolabs.data.remote.firestore.FirestoreValues
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer

/**
 * The documents a repository test's mock Firestore holds. It answers gets, batch gets and queries
 * from them as Firestore's REST API does, and records every commit; the next commit fails with
 * [failNextCommit] when a test sets it. Commits don't change the documents: a test states the
 * server's state for each step itself, or after the next commit with [onNextCommit].
 */
class StoredDocuments(private val firestore: TestFirestore = TestFirestore()) {
    val client = firestore.client
    private val stored = LinkedHashMap<String, JsonObject>()
    private var commitFailure: Pair<HttpStatusCode, String>? = null
    private var afterCommit: (() -> Unit)? = null

    /** Every commit's writes, in order. */
    val commits = ArrayList<List<JsonObject>>()

    init {
        firestore.reply = { request -> answer(request) }
    }

    fun <T> put(path: String, value: T, serializer: SerializationStrategy<T>) {
        stored[path] = buildJsonObject {
            put("name", "${TestFirestore.NAME_ROOT}/$path")
            put("fields", FirestoreValues.encode(serializer, value))
            put("updateTime", UPDATE_TIME)
        }
    }

    inline fun <reified T> put(path: String, value: T) = put(path, value, serializer<T>())

    fun remove(path: String) {
        stored.remove(path)
    }

    /** Makes the next commit fail as Firestore words [code] (CONFLICT is `ALREADY_EXISTS`). */
    fun failNextCommit(status: HttpStatusCode, code: String) {
        commitFailure = status to code
    }

    /**
     * Changes the documents when the next commit arrives, so the reads after it see the change:
     * what the commit made, or (when it fails) what another device wrote meanwhile.
     */
    fun onNextCommit(change: () -> Unit) {
        afterCommit = change
    }

    /** The paths read one at a time, in order. */
    val reads: List<String>
        get() =
            firestore.requests
                .filter { it.method == HttpMethod.Get }
                .map { it.url.toString().removePrefix("${TestFirestore.DOCUMENTS_URL}/") }

    private fun MockRequestHandleScope.answer(request: HttpRequestData): HttpResponseData {
        val url = request.url.toString().removePrefix(TestFirestore.DOCUMENTS_URL)
        return when {
            request.method == HttpMethod.Get -> {
                val document = stored[url.removePrefix("/")]
                if (document != null) json(document.toString())
                else failure(HttpStatusCode.NotFound, "NOT_FOUND", "Document not found")
            }
            url == ":batchGet" -> json(batchGet(firestore.body(request)).toString())
            url.endsWith(":runQuery") ->
                json(query(url.removePrefix("/").removeSuffix(":runQuery"), request).toString())
            url == ":commit" -> commit(firestore.body(request))
            else -> error("Unexpected request $url")
        }
    }

    private fun MockRequestHandleScope.commit(body: JsonObject): HttpResponseData {
        commits += body.getValue("writes").jsonArray.map { it.jsonObject }
        afterCommit?.invoke()
        afterCommit = null
        val failing = commitFailure ?: return json("{}")
        commitFailure = null
        return failure(failing.first, failing.second)
    }

    private fun batchGet(body: JsonObject): JsonArray = buildJsonArray {
        for (name in body.getValue("documents").jsonArray.map { it.jsonPrimitive.content }) {
            val document = stored[name.removePrefix("${TestFirestore.NAME_ROOT}/")]
            add(
                buildJsonObject {
                    if (document != null) put("found", document) else put("missing", name)
                }
            )
        }
    }

    /** Every stored document directly in the queried collection under [parent]. */
    private fun query(parent: String, request: HttpRequestData): JsonArray {
        val from = firestore.body(request).getValue("structuredQuery").jsonObject.getValue("from")
        val collection = from.jsonArray.single().jsonObject.getValue("collectionId").jsonPrimitive
        val prefix = "$parent/${collection.content}/"
        return buildJsonArray {
            stored
                .filterKeys { it.startsWith(prefix) && '/' !in it.removePrefix(prefix) }
                .values
                .forEach { add(buildJsonObject { put("document", it) }) }
        }
    }

    companion object {
        const val UPDATE_TIME = "2026-12-06T10:00:00Z"
    }
}

/** The path a write in a commit changes or deletes. */
val JsonObject.writePath: String
    get() =
        (this["update"]?.jsonObject?.getValue("name") ?: getValue("delete"))
            .jsonPrimitive
            .content
            .removePrefix("${TestFirestore.NAME_ROOT}/")

/** Whether the write deletes its document. */
val JsonObject.deletes: Boolean
    get() = "delete" in this

/** The fields a write sets, as plain JSON. */
val JsonObject.writtenFields: JsonObject
    get() =
        FirestoreValues.decode(
            JsonObject.serializer(),
            getValue("update").jsonObject["fields"]?.jsonObject ?: JsonObject(emptyMap()),
        )

/** The write's precondition, such as `{"exists":false}`, or "" when it has none. */
val JsonObject.precondition: String
    get() = this["currentDocument"]?.toString().orEmpty()

/** The fields the write's transforms change, such as `xp`. */
val JsonObject.transformedFields: List<String>
    get() =
        this["updateTransforms"]?.jsonArray.orEmpty().map {
            it.jsonObject.getValue("fieldPath").jsonPrimitive.content
        }

/** The amount the write's increment of [field] adds. */
fun JsonObject.incrementOf(field: String): Long =
    getValue("updateTransforms")
        .jsonArray
        .map { it.jsonObject }
        .single { it.getValue("fieldPath").jsonPrimitive.content == field }
        .getValue("increment")
        .jsonObject
        .getValue("integerValue")
        .jsonPrimitive
        .content
        .toLong()
