package com.wanadolabs.challenge

import com.wanadolabs.TestAuth
import com.wanadolabs.TestFirestore
import com.wanadolabs.TestFirestore.Companion.failure
import com.wanadolabs.TestFirestore.Companion.json
import com.wanadolabs.data.remote.firestore.FirestoreValues
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlin.time.Instant
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer

/**
 * Firestore's REST API in memory, for repository tests: gets, batch gets and commits act on
 * [documents] (writes, merges, server times and increments as Firestore applies them), queries
 * answer [queryResult], and [refuseCommits] makes the next commits fail as the rules would. Rules
 * themselves are not run; firebase/firestore.rules is checked by compiling it.
 */
class FakeFirestore(uid: String? = "u1") {
    private val test = TestFirestore(uid?.let { TestAuth.signedIn(it) } ?: TestAuth.signedOut)
    val client = test.client

    /** Every stored document's fields, by path. */
    val documents = LinkedHashMap<String, JsonObject>()

    /** Paths a query answers with, in order. */
    var queryResult: List<String> = emptyList()

    /** Google's error status the next commits fail with, such as PERMISSION_DENIED; null: none. */
    var refuseCommits: String? = null

    /** When set, every request fails as if the server were unreachable. */
    var offline = false

    /** The `writes` of every commit that applied, in order. */
    val commits = ArrayList<List<JsonObject>>()

    val requests: List<HttpRequestData>
        get() = test.requests

    init {
        test.reply = { request -> answer(request) }
    }

    inline fun <reified T> put(path: String, value: T) = put(path, value, serializer<T>())

    fun <T> put(
        path: String,
        value: T,
        serializer: SerializationStrategy<T>,
    ) {
        documents[path] = FirestoreValues.encode(serializer, value)
    }

    /** The plain value of [field] in the document at [path]. */
    fun field(path: String, field: String) =
        documents[path]?.get(field)?.jsonObject?.let { FirestoreValues.plain(it) }

    private fun MockRequestHandleScope.answer(request: HttpRequestData): HttpResponseData {
        if (offline) throw java.io.IOException("offline")
        val url = request.url.toString().removePrefix("${TestFirestore.DOCUMENTS_URL}")
        return when {
            request.method == HttpMethod.Get -> {
                val path = url.removePrefix("/")
                documents[path]?.let { json(documentJson(path, it).toString()) }
                    ?: respond("{}", HttpStatusCode.NotFound)
            }
            url.endsWith(":batchGet") -> json(batchGet(test.body(request)))
            url.endsWith(":runQuery") ->
                json(
                    buildJsonArray {
                        queryResult.forEach { path ->
                            add(buildJsonObject { put("document", documentJson(path)) })
                        }
                    }
                        .toString()
                )
            url.endsWith(":commit") ->
                refuseCommits?.let { failure(HttpStatusCode.Forbidden, it) }
                    ?: run {
                        val writes =
                            test.body(request).getValue("writes").jsonArray.map {
                                it.jsonObject
                            }
                        commits += writes
                        writes.forEach(::apply)
                        json("{}")
                    }
            else -> error("Unexpected request $url")
        }
    }

    private fun batchGet(body: JsonObject): String = buildJsonArray {
        body.getValue("documents").jsonArray.forEach { name ->
            val path = name.jsonPrimitive.content.removePrefix("$NAME_ROOT/")
            add(
                buildJsonObject {
                    if (path in documents) put("found", documentJson(path))
                    else put("missing", name)
                }
            )
        }
    }
        .toString()

    private fun apply(write: JsonObject) {
        write["delete"]?.let {
            documents.remove(it.jsonPrimitive.content.removePrefix("$NAME_ROOT/"))
            return
        }
        val update = write.getValue("update").jsonObject
        val path = update.getValue("name").jsonPrimitive.content.removePrefix("$NAME_ROOT/")
        val fields = update["fields"]?.jsonObject ?: JsonObject(emptyMap())
        val mask = write["updateMask"]?.jsonObject?.get("fieldPaths")?.jsonArray
        val merged =
            if (mask == null) fields.toMutableMap()
            else
                (documents[path].orEmpty() + fields).toMutableMap().also { result ->
                    mask
                        .map { it.jsonPrimitive.content }
                        .filter { it !in fields }
                        .forEach {
                            result.remove(it)
                        }
                }
        write["updateTransforms"]?.jsonArray?.forEach { transform ->
            val spec = transform.jsonObject
            val field = spec.getValue("fieldPath").jsonPrimitive.content
            merged[field] =
                spec["increment"]?.let { increment ->
                    val by = increment.jsonObject.getValue("integerValue").jsonPrimitive.content
                    val before =
                        merged[field]?.jsonObject?.get("integerValue")?.jsonPrimitive?.content
                    integer((before?.toLong() ?: 0L) + by.toLong())
                } ?: buildJsonObject { put("timestampValue", NOW.toString()) }
        }
        documents[path] = JsonObject(merged)
    }

    private fun documentJson(path: String, fields: JsonObject = documents.getValue(path)) =
        buildJsonObject {
            put("name", "$NAME_ROOT/$path")
            put("fields", fields)
            put("updateTime", NOW.toString())
        }

    private fun integer(value: Long) = buildJsonObject {
        put("integerValue", JsonPrimitive("$value"))
    }

    companion object {
        /** The server's time in every test. */
        val NOW = Instant.parse("2026-12-06T10:00:00Z")
        private const val NAME_ROOT = TestFirestore.NAME_ROOT
    }
}
