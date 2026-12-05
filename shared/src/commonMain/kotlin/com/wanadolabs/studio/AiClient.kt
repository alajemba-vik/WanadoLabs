package com.wanadolabs.studio

import com.wanadolabs.data.remote.NetworkException
import com.wanadolabs.data.remote.bodyOr
import com.wanadolabs.data.remote.errorMessage
import com.wanadolabs.data.remote.send
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.io.encoding.Base64
import org.jetbrains.compose.resources.getString

/** An AI call failed; the message is a sentence to show as is. */
class AiException(message: String) : Exception(message)

/**
 * One request, one text answer, through the person's own AI. The lab author drives the
 * conversation; this only talks to the provider. Failures throw [AiException] with a sentence
 * people can read.
 */
class AiClient(private val http: HttpClient) {
    suspend fun complete(settings: AiSettings, system: String, user: String): String =
        when (settings.provider) {
            AiProvider.CLAUDE -> claude(settings, system, user)
            AiProvider.OPENAI_COMPATIBLE -> openAiCompatible(settings, system, user)
        }

    private suspend fun claude(settings: AiSettings, system: String, user: String): String {
        val request =
            ClaudeRequestDto(
                model = settings.model,
                maxTokens = CLAUDE_MAX_TOKENS,
                // The system prompt (format guide + every example lab of the field) is identical
                // between requests for a field, so it is cached and later requests only pay for
                // the new part.
                system = listOf(ClaudeTextBlockDto(system)),
                outputConfig = ClaudeOutputConfigDto(effort = "medium"),
                fallbacks = "default",
                messages = listOf(ChatMessageDto(ChatRole.USER, user)),
            )
        val reply =
            post(settings, "/v1/messages", request) {
                    header("x-api-key", settings.apiKey)
                    header("anthropic-version", "2026-10-21")
                    header("anthropic-beta", "server-side-fallback-2026-07-01")
                    // Required for calls made straight from a web page. The key is the person's
                    // own and never leaves their browser except to Anthropic.
                    header("anthropic-dangerous-direct-browser-access", "true")
                }
                .reply<ClaudeReplyDto>()
        when (reply.stopReason) {
            "refusal" ->
                throw AiException(
                    "Claude declined this request. Try describing the lab differently."
                )
            "max_tokens" -> throw AiException(CUT_OFF)
        }
        return reply.text.ifBlank {
            throw AiException("Claude sent back an empty answer. Try again.")
        }
    }

    private suspend fun openAiCompatible(
        settings: AiSettings,
        system: String,
        user: String,
    ): String {
        val request =
            ChatRequestDto(
                settings.model,
                listOf(
                    ChatMessageDto(ChatRole.SYSTEM, system),
                    ChatMessageDto(ChatRole.USER, user),
                ),
            )
        val reply =
            post(settings, "/chat/completions", request) { bearer(settings) }.reply<ChatReplyDto>()
        val choice = reply.choices.firstOrNull() ?: throw AiException("The AI sent back no answer.")
        if (choice.finishReason == "length") throw AiException(CUT_OFF)
        return choice.message?.content.orEmpty().ifBlank {
            throw AiException("The AI sent back an empty answer. Try again.")
        }
    }

    /**
     * Draws a picture with the person's own AI, through the OpenAI-style images endpoint. Returns
     * the image file's bytes (PNG or JPEG), whether the service sends them inline or as a link.
     */
    suspend fun draw(settings: AiSettings, pictureModel: String, prompt: String): ByteArray {
        if (!settings.canDraw)
            throw AiException(
                "${getString(settings.preset.providerName)} can't draw pictures. Add a photo instead."
            )
        // Gemini's compatible endpoint is documented with response_format; OpenAI's GPT Image
        // models always answer in base64 and don't list the parameter, so it is only sent where it
        // is documented.
        val request =
            if (settings.preset == AiPreset.GEMINI)
                ImageRequestDto(pictureModel, prompt, responseFormat = "b64_json")
            else ImageRequestDto(pictureModel, prompt, size = "1024x1024")
        val picture =
            post(settings, "/images/generations", request) { bearer(settings) }
                .reply<ImageReplyDto>()
                .data
                .firstOrNull()
        return when {
            !picture?.base64.isNullOrEmpty() -> Base64.decode(picture.base64)
            !picture?.url.isNullOrEmpty() -> download(settings, picture.url)
            else -> throw AiException(NO_PICTURE)
        }
    }

    private fun HttpRequestBuilder.bearer(settings: AiSettings) {
        if (settings.apiKey.isNotBlank()) bearerAuth(settings.apiKey)
    }

    /** Sends [request] as JSON to [path] under the provider's address; a failure throws. */
    private suspend inline fun <reified B : Any> post(
        settings: AiSettings,
        path: String,
        request: B,
        crossinline headers: HttpRequestBuilder.() -> Unit,
    ): HttpResponse {
        val url = settings.baseUrl.trimEnd('/') + "/" + path.trimStart('/')
        val response =
            reach(settings) {
                http.send(url) {
                    method = HttpMethod.Post
                    contentType(ContentType.Application.Json)
                    headers()
                    setBody(request)
                }
            }
        if (!response.status.isSuccess())
            throw AiException(errorText(response.errorMessage(), response.status))
        return response
    }

    private suspend inline fun <reified T> HttpResponse.reply(): T = bodyOr {
        AiException("The AI request failed (${status.value}).")
    }

    /** A picture the provider sent as a link. */
    private suspend fun download(settings: AiSettings, url: String): ByteArray {
        val response = reach(settings) { http.send(url) { method = HttpMethod.Get } }
        if (!response.status.isSuccess()) throw AiException(NO_PICTURE)
        return response.bodyAsBytes()
    }

    /** Runs [call], turning an unreachable server into a sentence about the provider. */
    private inline fun <T> reach(settings: AiSettings, call: () -> T): T =
        try {
            call()
        } catch (e: NetworkException) {
            throw AiException(
                if (settings.preset == AiPreset.OLLAMA)
                    "Couldn't reach Ollama. Check it's running, and that OLLAMA_ORIGINS allows this website."
                else "Could not reach the AI. Check the address and your connection."
            )
        }

    private fun errorText(message: String, status: HttpStatusCode): String {
        // Some Anthropic organizations (zero data retention, Compliance API) refuse any call made
        // from a browser.
        if (message.contains("CORS requests are not allowed", ignoreCase = true))
            return "Your Anthropic organization doesn't allow use from a web page. Create a key in a personal Anthropic account, or use another provider."
        return when (status.value) {
            401,
            403 -> "The AI rejected the key. Check that it is correct and active."
            404 -> "The AI couldn't find that model or address. $message".trim()
            429 ->
                "The AI says you're sending too many requests or are out of credit. Wait a moment and try again."
            // The provider's own message is often the only useful explanation: for example,
            // an unavailable model, account entitlement, or temporary capacity issue. It is
            // already a response to the user's own request, so retain it instead of masking it.
            in 500..599 ->
                "The AI service returned ${status.value}. ${message.ifBlank { "Try again in a minute." }}"
            else -> message.ifBlank { "The AI request failed (${status.value})." }
        }
    }

    private companion object {
        const val CLAUDE_MAX_TOKENS = 16_000
        const val CUT_OFF = "The answer was cut off because it got too long. Ask for a smaller lab."
        const val NO_PICTURE = "The AI sent back no picture. Try again."
    }
}
