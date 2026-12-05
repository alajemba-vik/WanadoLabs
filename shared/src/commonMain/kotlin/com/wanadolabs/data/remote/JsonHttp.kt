package com.wanadolabs.data.remote

import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.toJson
import com.wanadolabs.data.httpRequest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * JSON over HTTP, the way every service the app talks to (Firebase, Firestore, AI providers)
 * expects it. One place parses replies and turns failures into the caller's own exception.
 */
object JsonHttp {
    private val JSON_BODY = mapOf("Content-Type" to "application/json")

    /** The header that carries a bearer token, or none when [token] is blank. */
    fun bearer(token: String): Map<String, String> =
        if (token.isBlank()) emptyMap() else mapOf("Authorization" to "Bearer $token")

    /** [base] and [path] joined with exactly one slash. */
    fun join(base: String, path: String): String = base.trimEnd('/') + "/" + path.trimStart('/')

    /**
     * Sends [body] as JSON (or nothing) and returns the parsed reply; an empty reply reads as `{}`.
     * A status outside [accept], or a reply that isn't JSON, throws whatever [onError] makes of the
     * parsed error body (null when there is none) and the status.
     */
    suspend fun send(
        method: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        body: JsonElement? = null,
        accept: (Int) -> Boolean = { it in 200..299 },
        onError: (error: JsonElement?, status: Int) -> Throwable,
    ): JsonElement = sendText(method, url, headers + JSON_BODY, body?.toJson(), accept, onError)

    /** As [send], for a body that is already encoded (a form, for example). */
    suspend fun sendText(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
        accept: (Int) -> Boolean = { it in 200..299 },
        onError: (error: JsonElement?, status: Int) -> Throwable,
    ): JsonElement {
        val reply = httpRequest(method, url, headers, body)
        val json =
            if (reply.body.isBlank()) JsonObject(emptyMap())
            else runCatching { parseJson(reply.body) }.getOrNull()
        if (!accept(reply.status) || json == null) throw onError(json, reply.status)
        return json
    }

    /** The `error.message` most services put in a failed reply, or "" when there is none. */
    fun errorMessage(reply: JsonElement?): String =
        reply?.get("error")?.let { e -> e["message"].str(e.str("")) }.orEmpty()
}
