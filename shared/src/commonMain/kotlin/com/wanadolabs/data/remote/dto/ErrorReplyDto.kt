package com.wanadolabs.data.remote.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The error reply Google's APIs, Anthropic and OpenAI-style services send: `{"error": {"message":
 * …}}`. Some services (Ollama, older token endpoints) send `{"error": "…"}` instead, so [error] is
 * read as either.
 */
@Serializable
data class ErrorReplyDto(val error: JsonElement? = null) {
    val message: String
        get() =
            when (val error = error) {
                is JsonObject -> (error["message"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                is JsonPrimitive -> error.contentOrNull.orEmpty()
                else -> ""
            }
}
