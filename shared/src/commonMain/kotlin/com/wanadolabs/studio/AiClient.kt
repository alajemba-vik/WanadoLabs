package com.wanadolabs.studio

import com.wanadolabs.data.base64Decode
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.remote.NetworkException
import com.wanadolabs.data.remote.errorMessage
import com.wanadolabs.data.remote.send
import io.ktor.client.HttpClient
import io.ktor.client.call.body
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

/**
 * How a request is sent: Claude's own API, or the common OpenAI-style chat API most other services
 * offer.
 */
enum class AiProvider {
    CLAUDE,
    OPENAI_COMPATIBLE,
}

/**
 * The services people can pick in Lab Studio, with everything a newcomer needs: where to get a key,
 * where to find model names, and the API address filled in. Links were checked against each
 * provider's docs.
 */
enum class AiPreset(
    val label: String,
    val provider: AiProvider,
    val baseUrl: String,
    val keyUrl: String,
    val modelsUrl: String,
    val needsKey: Boolean = true,
    /** Model names offered as one-tap choices (only where we can name them reliably). */
    val models: List<String> = emptyList(),
    val modelHint: String = "",
    val note: String = "",
) {
    CLAUDE(
        "Claude",
        AiProvider.CLAUDE,
        "https://api.anthropic.com",
        keyUrl = "https://platform.claude.com/settings/keys",
        modelsUrl = "https://platform.claude.com/docs/en/about-claude/models/overview",
        models = listOf("claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5"),
        note = "Opus writes the best labs. Sonnet and Haiku are faster and cost less.",
    ),
    OPENAI(
        "OpenAI",
        AiProvider.OPENAI_COMPATIBLE,
        "https://api.openai.com/v1",
        keyUrl = "https://platform.openai.com/api-keys",
        modelsUrl = "https://developers.openai.com/api/docs/models",
        modelHint = "Copy a model name from OpenAI's models page",
    ),
    GEMINI(
        "Gemini",
        AiProvider.OPENAI_COMPATIBLE,
        "https://generativelanguage.googleapis.com/v1beta/openai",
        keyUrl = "https://aistudio.google.com/apikey",
        modelsUrl = "https://aistudio.google.com/docs/models",
        modelHint = "Copy a Gemini model name from Google's guide",
    ),
    OPENROUTER(
        "OpenRouter",
        AiProvider.OPENAI_COMPATIBLE,
        "https://openrouter.ai/api/v1",
        keyUrl = "https://openrouter.ai/settings/keys",
        modelsUrl = "https://openrouter.ai/models",
        modelHint = "Copy a model's name from the OpenRouter models page",
        note = "One key for models from many companies.",
    ),
    OLLAMA(
        "Ollama (this computer)",
        AiProvider.OPENAI_COMPATIBLE,
        "http://localhost:11434/v1",
        keyUrl = "",
        modelsUrl = "https://ollama.com/search",
        needsKey = false,
        modelHint = "The name you used with ollama pull, e.g. llama3.2",
        note =
            "Runs a free model on your own computer. Ollama must be running, and it must allow this website (set OLLAMA_ORIGINS).",
    ),
    CUSTOM(
        "Other",
        AiProvider.OPENAI_COMPATIBLE,
        "",
        keyUrl = "",
        modelsUrl = "",
        modelHint = "The model name from your provider",
        note =
            "Any service with an OpenAI-style chat API. Enter its address, ending in /v1 or similar.",
    ),
}

/**
 * The person's own AI connection. It is stored only in this browser (localStorage) and sent only to
 * the AI provider they chose, never to our servers.
 */
data class AiSettings(
    val preset: AiPreset,
    val apiKey: String,
    val model: String,
    val baseUrl: String,
) {
    val provider: AiProvider
        get() = preset.provider

    val ready: Boolean
        get() =
            (apiKey.isNotBlank() || !preset.needsKey) && model.isNotBlank() && baseUrl.isNotBlank()

    fun save(prefs: PreferencesManager) {
        prefs.putString("ai.preset", preset.name)
        prefs.putString("ai.key", apiKey)
        prefs.putString("ai.model", model)
        prefs.putString("ai.baseUrl", baseUrl)
    }

    companion object {
        fun load(prefs: PreferencesManager): AiSettings {
            val p = runCatching {
                AiPreset.valueOf(prefs.getString("ai.preset") ?: "")
            }
                .getOrDefault(AiPreset.CLAUDE)
            return AiSettings(
                p,
                prefs.getString("ai.key").orEmpty(),
                prefs.getString("ai.model")?.takeIf { it.isNotBlank() }
                    ?: p.models.firstOrNull().orEmpty(),
                prefs.getString("ai.baseUrl")?.takeIf { it.isNotBlank() } ?: p.baseUrl,
            )
        }

        fun forget(prefs: PreferencesManager) {
            prefs.putString("ai.key", "")
        }
    }
}

class AiException(message: String) : Exception(message)

/**
 * Whether the connected AI can draw a lab's picture. Claude writes but doesn't draw, and OpenRouter
 * and Ollama don't offer the standard picture endpoint; OpenAI, Gemini and other OpenAI-style
 * services do.
 */
val AiSettings.canDraw: Boolean
    get() = preset == AiPreset.OPENAI || preset == AiPreset.GEMINI || preset == AiPreset.CUSTOM

/**
 * A picture model to suggest for the connected AI; the person can type another from their
 * provider's list. Checked against the providers' docs on 1 Dec 2026: OpenAI documents
 * gpt-image-2.5-flare for fast everyday pictures (gpt-image-1 was shut down in October 2026);
 * Google documents gemini-2.5-flash-image for its OpenAI-compatible images endpoint (the Imagen
 * models were shut down in August 2026).
 */
val AiPreset.pictureModel: String
    get() =
        when (this) {
            AiPreset.OPENAI -> "gpt-image-2.5-flare"
            AiPreset.GEMINI -> "gemini-2.5-flash-image"
            else -> ""
        }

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
                .body<ClaudeReplyDto>()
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
            post(settings, "/chat/completions", request) { bearer(settings) }.body<ChatReplyDto>()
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
            throw AiException("${settings.preset.label} can't draw pictures. Add a photo instead.")
        // Gemini's compatible endpoint is documented with response_format; OpenAI's GPT Image
        // models always answer in base64 and don't list the parameter, so it is only sent where it
        // is documented.
        val request =
            if (settings.preset == AiPreset.GEMINI)
                ImageRequestDto(pictureModel, prompt, responseFormat = "b64_json")
            else ImageRequestDto(pictureModel, prompt, size = "1024x1024")
        val picture =
            post(settings, "/images/generations", request) { bearer(settings) }
                .body<ImageReplyDto>()
                .data
                .firstOrNull()
        return when {
            !picture?.base64.isNullOrEmpty() -> base64Decode(picture.base64)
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
