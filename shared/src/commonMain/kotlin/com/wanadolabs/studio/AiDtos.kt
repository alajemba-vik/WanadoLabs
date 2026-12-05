package com.wanadolabs.studio

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Who wrote a chat message. */
@Serializable
enum class ChatRole {
    @SerialName("system") SYSTEM,
    @SerialName("user") USER,
}

@Serializable data class ChatMessageDto(val role: ChatRole, val content: String)

/** Anthropic Messages API: one request. */
@Serializable
data class ClaudeRequestDto(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int,
    val system: List<ClaudeTextBlockDto>,
    @SerialName("output_config") val outputConfig: ClaudeOutputConfigDto,
    /** "default" lets the API retry on a fallback model if a safety classifier declines. */
    val fallbacks: String,
    val messages: List<ChatMessageDto>,
)

/** A system prompt block, marked so the API caches it between requests. */
@Serializable
data class ClaudeTextBlockDto(
    val text: String,
    val type: String = "text",
    @SerialName("cache_control") val cacheControl: ClaudeCacheControlDto = ClaudeCacheControlDto(),
)

@Serializable data class ClaudeCacheControlDto(val type: String = "ephemeral")

@Serializable data class ClaudeOutputConfigDto(val effort: String)

/** Anthropic Messages API: the answer. Only text blocks matter here. */
@Serializable
data class ClaudeReplyDto(
    @SerialName("stop_reason") val stopReason: String = "",
    val content: List<ClaudeContentDto> = emptyList(),
) {
    val text: String
        get() = content.filter { it.type == "text" }.joinToString("") { it.text }
}

@Serializable data class ClaudeContentDto(val type: String = "", val text: String = "")

/** OpenAI-style chat completions: one request. */
@Serializable data class ChatRequestDto(val model: String, val messages: List<ChatMessageDto>)

/** OpenAI-style chat completions: the answer. */
@Serializable data class ChatReplyDto(val choices: List<ChatChoiceDto> = emptyList())

@Serializable
data class ChatChoiceDto(
    @SerialName("finish_reason") val finishReason: String? = null,
    val message: ChatReplyMessageDto? = null,
)

/** An answer's content can be null (for example when the model only called a tool). */
@Serializable data class ChatReplyMessageDto(val content: String? = null)

/**
 * OpenAI-style images endpoint: one request. [size] and [responseFormat] are sent only where the
 * provider documents them; null leaves them out.
 */
@Serializable
data class ImageRequestDto(
    val model: String,
    val prompt: String,
    // How many pictures to draw.
    @SerialName("n") val count: Int = 1,
    val size: String? = null,
    @SerialName("response_format") val responseFormat: String? = null,
)

/** OpenAI-style images endpoint: the answer, with each picture inline (base64) or as a link. */
@Serializable data class ImageReplyDto(val data: List<ImageDataDto> = emptyList())

@Serializable
data class ImageDataDto(@SerialName("b64_json") val base64: String? = null, val url: String? = null)
