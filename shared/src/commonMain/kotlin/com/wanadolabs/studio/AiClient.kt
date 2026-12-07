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

/**
 * One request, one text answer, through the person's own AI. The lab author drives the
 * conversation; this only talks to the provider. Failures throw [AiException] naming the problem.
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
                    // WanadoLabs AI sends no key: its Worker adds one.
                    if (settings.apiKey.isNotBlank()) header("x-api-key", settings.apiKey)
                    header("anthropic-version", "2026-10-21")
                    header("anthropic-beta", "server-side-fallback-2026-07-01")
                    // Required for calls made straight from a web page. The key is the person's
                    // own and never leaves their browser except to Anthropic.
                    header("anthropic-dangerous-direct-browser-access", "true")
                }
                .reply<ClaudeReplyDto>()
        when (reply.stopReason) {
            "refusal" -> throw AiException(AiProblem.CLAUDE_DECLINED)
            "max_tokens" -> throw AiException(AiProblem.CUT_OFF)
        }
        return reply.text.ifBlank { throw AiException(AiProblem.CLAUDE_EMPTY_ANSWER) }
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
        val choice = reply.choices.firstOrNull() ?: throw AiException(AiProblem.NO_ANSWER)
        if (choice.finishReason == "length") throw AiException(AiProblem.CUT_OFF)
        return choice.message?.content.orEmpty().ifBlank {
            throw AiException(AiProblem.EMPTY_ANSWER)
        }
    }

    /**
     * Draws a picture with the person's own AI, through the OpenAI-style images endpoint. Returns
     * the image file's bytes (PNG or JPEG), whether the service sends them inline or as a link. Lab
     * Studio offers drawing only where [AiSettings.canDraw].
     */
    suspend fun draw(settings: AiSettings, pictureModel: String, prompt: String): ByteArray {
        require(settings.canDraw) { "${settings.preset} has no images endpoint" }
        // Gemini's compatible endpoint is documented with response_format; OpenAI's GPT Image
        // models always answer in base64 and don't list the parameter, so it is only sent where it
        // is documented.
        val request =
            if (settings.preset == AiPreset.GEMINI || settings.preset == AiPreset.WANADOLABS)
                ImageRequestDto(pictureModel, prompt, responseFormat = "b64_json")
            else ImageRequestDto(pictureModel, prompt, size = "1024x1024")
        val picture =
            post(settings, IMAGES_PATH, request) { bearer(settings) }
                .reply<ImageReplyDto>()
                .data
                .firstOrNull()
        return when {
            !picture?.base64.isNullOrEmpty() -> Base64.decode(picture.base64)
            !picture?.url.isNullOrEmpty() -> download(settings, picture.url)
            else -> throw AiException(AiProblem.NO_PICTURE)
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
            throw failure(settings, path, response.errorMessage(), response.status)
        return response
    }

    private suspend inline fun <reified T> HttpResponse.reply(): T = bodyOr {
        AiException(AiProblem.REQUEST_FAILED, status.value)
    }

    /** A picture the provider sent as a link. */
    private suspend fun download(settings: AiSettings, url: String): ByteArray {
        val response = reach(settings) { http.send(url) { method = HttpMethod.Get } }
        if (!response.status.isSuccess()) throw AiException(AiProblem.NO_PICTURE)
        return response.bodyAsBytes()
    }

    /** Runs [call], turning an unreachable server into a problem about the provider. */
    private inline fun <T> reach(settings: AiSettings, call: () -> T): T =
        try {
            call()
        } catch (_: NetworkException) {
            throw AiException(
                if (settings.preset == AiPreset.OLLAMA) AiProblem.OLLAMA_UNREACHABLE
                else AiProblem.UNREACHABLE
            )
        }

    /**
     * The problem behind a failed reply. The provider's own [message] travels with it, because it
     * is often the only useful explanation (an unavailable model, an account limit, a capacity
     * issue).
     */
    private fun failure(
        settings: AiSettings,
        path: String,
        message: String,
        status: HttpStatusCode,
    ): AiException {
        // Some Anthropic organizations (zero data retention, Compliance API) refuse any call made
        // from a browser.
        if (message.contains("CORS requests are not allowed", ignoreCase = true))
            return AiException(AiProblem.BROWSER_CALLS_BLOCKED, status.value)
        val problem =
            when (status.value) {
                401,
                403 -> AiProblem.KEY_REJECTED
                404 -> AiProblem.MODEL_NOT_FOUND
                429 ->
                    when {
                        settings.preset != AiPreset.WANADOLABS -> AiProblem.TOO_MANY_REQUESTS
                        // The Worker's one-minute limit per visitor, not the day's credit.
                        !message.contains("used up", ignoreCase = true) ->
                            AiProblem.TOO_MANY_REQUESTS
                        path == IMAGES_PATH -> AiProblem.FREE_PICTURES_USED_UP
                        else -> AiProblem.FREE_LIMIT_REACHED
                    }
                in 500..599 -> AiProblem.SERVICE_FAILED
                else -> AiProblem.REQUEST_FAILED
            }
        return AiException(problem, status.value, message)
    }

    private companion object {
        const val CLAUDE_MAX_TOKENS = 16_000
        const val IMAGES_PATH = "/images/generations"
    }
}
