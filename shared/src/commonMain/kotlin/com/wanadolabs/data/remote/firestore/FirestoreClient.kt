package com.wanadolabs.data.remote.firestore

import com.wanadolabs.BuildKonfig
import com.wanadolabs.data.remote.FirebaseUrls
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.send
import com.wanadolabs.data.repository.AuthRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.serializer

/**
 * A document read from Firestore: its [path] from the database root, its [data] and when it last
 * changed ([updateTime], for a [Precondition.UpdatedAt] on the next write).
 */
data class FirestoreDocument<T>(val path: String, val data: T, val updateTime: Instant) {
    val id: String
        get() = path.substringAfterLast('/')
}

/**
 * The app's one way to Cloud Firestore, through its REST API so the same code runs on Android, iOS
 * and the web. Every feature repository builds on it; the security rules in
 * firebase/firestore.rules decide what each call may do (docs/SOCIAL_BACKEND.md).
 *
 * Calls carry the signed-in person's ID token, refreshed by [AuthRepository.token]; signed out,
 * they go without one and the rules see no `request.auth`. Each call throws a [FirestoreException]
 * when Firestore refuses, a [com.wanadolabs.data.remote.NetworkException] when it can't be reached,
 * and whatever [AuthRepository.token] fails with when the sign-in can't be renewed. Repositories
 * run them inside [com.wanadolabs.data.remote.networkResult].
 */
class FirestoreClient(
    private val http: HttpClient,
    private val auth: AuthRepository,
    projectId: String = BuildKonfig.FIREBASE_PROJECT_ID,
) {
    private val database = "projects/$projectId/databases/(default)"
    private val documents = "$database/documents"

    /** The document at [path], or null when there is none. */
    suspend fun <T> get(
        path: String,
        deserializer: DeserializationStrategy<T>,
    ): FirestoreDocument<T>? {
        val response = call(HttpMethod.Get, "$BASE_URL/$documents/$path", body = null)
        if (response.status == HttpStatusCode.NotFound) {
            // Firestore answers a missing database with the same status; only that one is a
            // failure.
            val failure = response.failure()
            if (failure.problem == FirestoreProblem.NO_DATABASE) throw failure
            return null
        }
        if (!response.status.isSuccess()) throw response.failure()
        return response.read<DocumentDto>().toDocument(deserializer)
    }

    suspend inline fun <reified T> get(path: String): FirestoreDocument<T>? =
        get(path, serializer<T>())

    /**
     * The documents at [paths] in one round trip, by path; a missing one maps to null. Firestore
     * may answer in any order.
     */
    suspend fun <T> getAll(
        paths: List<String>,
        deserializer: DeserializationStrategy<T>,
    ): Map<String, FirestoreDocument<T>?> {
        if (paths.isEmpty()) return emptyMap()
        val body = buildJsonObject {
            put("documents", buildJsonArray { paths.forEach { add(JsonPrimitive(nameOf(it))) } })
        }
        val found =
            post("$BASE_URL/$documents:batchGet", body).read<List<BatchGetDto>>().mapNotNull {
                it.found?.toDocument(deserializer)
            }
        val byPath = found.associateBy { it.path }
        return paths.associateWith { byPath[it] }
    }

    /** One page of [query], continuing after [after] when given. */
    suspend fun <T> query(
        query: FirestoreQuery,
        deserializer: DeserializationStrategy<T>,
        after: PageCursor? = null,
    ): Page<T> {
        val body = buildJsonObject { put("structuredQuery", query.toJson(after)) }
        val dtos =
            post("${parentUrl(query.parent)}:runQuery", body)
                .read<List<QueryResultDto>>()
                .mapNotNull {
                    it.document
                }
        val next = dtos.lastOrNull()?.takeIf { dtos.size == query.limit }?.cursorFor(query)
        return Page(dtos.map { it.toDocument(deserializer) }, next)
    }

    suspend inline fun <reified T> query(
        query: FirestoreQuery,
        after: PageCursor? = null,
    ): Page<T> = query(query, serializer<T>(), after)

    /**
     * How many documents match [query] (its sort and limit are ignored). Firestore bills one read
     * per thousand index entries counted, so an unread badge costs far less than reading the feed.
     */
    suspend fun count(query: FirestoreQuery): Long {
        val body = buildJsonObject {
            put(
                "structuredAggregationQuery",
                buildJsonObject {
                    put("structuredQuery", query.toJson(after = null).withoutSortAndLimit())
                    put(
                        "aggregations",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("alias", COUNT)
                                    put("count", JsonObject(emptyMap()))
                                }
                            )
                        },
                    )
                },
            )
        }
        val results =
            post("${parentUrl(query.parent)}:runAggregationQuery", body)
                .read<List<AggregationResultDto>>()
        val count = results.firstNotNullOfOrNull {
            it.result?.let { result -> result.aggregateFields[COUNT] }
        }
        return count?.let { FirestoreValues.plain(it.jsonObject).jsonPrimitive.content.toLong() }
            ?: 0L
    }

    /**
     * Applies [writes] atomically: all of them or none. A refused precondition or rule fails the
     * whole commit, so a retry after an interrupted call can never apply half of it.
     */
    suspend fun commit(writes: List<DocumentWrite>) {
        require(writes.size in 1..MAX_WRITES) { "A commit holds 1 to $MAX_WRITES writes" }
        val body = buildJsonObject {
            put("writes", buildJsonArray { writes.forEach { add(it.toJson(nameOf(it.path))) } })
        }
        post("$BASE_URL/$documents:commit", body)
    }

    /** Convenience for a commit of one write. */
    suspend fun commit(vararg writes: DocumentWrite) = commit(writes.toList())

    private fun nameOf(path: String) = "$documents/$path"

    private fun parentUrl(parent: String) =
        if (parent.isEmpty()) "$BASE_URL/$documents" else "$BASE_URL/$documents/$parent"

    private suspend fun post(url: String, body: JsonObject): HttpResponse {
        val response = call(HttpMethod.Post, url, body)
        if (!response.status.isSuccess()) throw response.failure()
        return response
    }

    private suspend fun call(method: HttpMethod, url: String, body: JsonObject?): HttpResponse {
        val token = if (auth.account != null) auth.token().getOrThrow() else null
        return http.send(url) {
            this.method = method
            token?.let(::bearerAuth)
            body?.let {
                contentType(ContentType.Application.Json)
                setBody(NetworkJson.encodeToString(JsonObject.serializer(), it))
            }
        }
    }

    /** The reply read as [T]; a reply in another shape is an unexpected failure, not a crash. */
    private suspend inline fun <reified T> HttpResponse.read(): T =
        try {
            NetworkJson.decodeFromString<T>(bodyAsText())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw FirestoreException(FirestoreProblem.UNEXPECTED, status.value)
        }

    private suspend fun HttpResponse.failure(): FirestoreException {
        val error = runCatching {
            firestoreErrorOf(NetworkJson.parseToJsonElement(bodyAsText()))
        }
            .getOrNull()
        return firestoreFailure(status.value, error?.status.orEmpty(), error?.message.orEmpty())
    }

    private fun DocumentDto.cursorFor(query: FirestoreQuery): PageCursor =
        PageCursor(
            query.sortKeys.map { order ->
                if (order.field == FirestoreQuery.DOCUMENT_NAME)
                    buildJsonObject { put("referenceValue", name) }
                else FirestoreValues.at(fields, order.field) ?: FirestoreValues.of(null)
            }
        )

    private fun <T> DocumentDto.toDocument(deserializer: DeserializationStrategy<T>) =
        FirestoreDocument(
            path = name.substringAfter("/documents/"),
            data = FirestoreValues.decode(deserializer, fields),
            updateTime = Instant.parse(updateTime),
        )

    companion object {
        private val BASE_URL = FirebaseUrls.firestore
        private val NO_DATABASE_MESSAGE =
            Regex("""database \S+ does not exist""", RegexOption.IGNORE_CASE)
        private const val COUNT = "count"
        /** Firestore's limit on the writes in one commit. */
        const val MAX_WRITES = 500

        /**
         * The problem a failed reply names. [status] is Google's error status, such as
         * `PERMISSION_DENIED`; the HTTP status decides when there is none.
         */
        internal fun firestoreFailure(
            httpStatus: Int,
            status: String,
            message: String,
        ): FirestoreException {
            val problem =
                when (status) {
                    "PERMISSION_DENIED",
                    "UNAUTHENTICATED" -> FirestoreProblem.PERMISSION_DENIED
                    // A missing document's message names its path (".../databases/(default)/
                    // documents/..."), so only "the database ... does not exist" means no database.
                    "NOT_FOUND" ->
                        if (NO_DATABASE_MESSAGE.containsMatchIn(message))
                            FirestoreProblem.NO_DATABASE
                        else FirestoreProblem.NOT_FOUND
                    "ALREADY_EXISTS",
                    "ABORTED" -> FirestoreProblem.CONFLICT
                    "FAILED_PRECONDITION" ->
                        if (message.contains("index", ignoreCase = true))
                            FirestoreProblem.MISSING_INDEX
                        else FirestoreProblem.CONFLICT
                    "RESOURCE_EXHAUSTED" -> FirestoreProblem.RATE_LIMITED
                    "UNAVAILABLE",
                    "DEADLINE_EXCEEDED" -> FirestoreProblem.UNAVAILABLE
                    else ->
                        when (httpStatus) {
                            401,
                            403 -> FirestoreProblem.PERMISSION_DENIED
                            404 -> FirestoreProblem.NOT_FOUND
                            409 -> FirestoreProblem.CONFLICT
                            429 -> FirestoreProblem.RATE_LIMITED
                            502,
                            503,
                            504 -> FirestoreProblem.UNAVAILABLE
                            else -> FirestoreProblem.UNEXPECTED
                        }
                }
            return FirestoreException(problem, httpStatus, message)
        }
    }
}

/** A query sent for counting carries neither sort nor limit. */
private fun JsonObject.withoutSortAndLimit() = JsonObject(this - "orderBy" - "limit")

/**
 * The `error` of a failed reply. Most replies are one object; a failed query can come as a list of
 * one.
 */
private fun firestoreErrorOf(reply: JsonElement): FirestoreErrorDto? {
    val first = (reply as? JsonArray)?.firstOrNull() ?: reply
    val error = first.jsonObject["error"] ?: return null
    return NetworkJson.decodeFromJsonElement(FirestoreErrorDto.serializer(), error)
}

@Serializable
private data class DocumentDto(
    val name: String = "",
    val fields: JsonObject = JsonObject(emptyMap()),
    val updateTime: String = "",
)

@Serializable private data class BatchGetDto(val found: DocumentDto? = null)

@Serializable private data class QueryResultDto(val document: DocumentDto? = null)

@Serializable
private data class AggregationDto(val aggregateFields: JsonObject = JsonObject(emptyMap()))

@Serializable private data class AggregationResultDto(val result: AggregationDto? = null)

@Serializable
private data class FirestoreErrorDto(val status: String = "", val message: String = "")
