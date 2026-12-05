package com.wanadolabs.studio

import com.wanadolabs.data.local.PreferencesManager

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
    /**
     * Whether the service offers the OpenAI-style images endpoint. Claude writes but doesn't draw,
     * and OpenRouter and Ollama don't offer the endpoint.
     */
    val canDraw: Boolean = false,
    /**
     * A picture model to suggest; the person can type another from their provider's list. Checked
     * against the providers' docs on 1 Dec 2026: OpenAI documents gpt-image-2.5-flare for fast
     * everyday pictures (gpt-image-1 was shut down in October 2026); Google documents
     * gemini-2.5-flash-image for its OpenAI-compatible images endpoint (the Imagen models were shut
     * down in August 2026).
     */
    val pictureModel: String = "",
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
        canDraw = true,
        pictureModel = "gpt-image-2.5-flare",
    ),
    GEMINI(
        "Gemini",
        AiProvider.OPENAI_COMPATIBLE,
        "https://generativelanguage.googleapis.com/v1beta/openai",
        keyUrl = "https://aistudio.google.com/apikey",
        modelsUrl = "https://aistudio.google.com/docs/models",
        modelHint = "Copy a Gemini model name from Google's guide",
        canDraw = true,
        pictureModel = "gemini-2.5-flash-image",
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
        canDraw = true,
    ),
}

/**
 * The person's own AI connection. It is stored only on this device and sent only to the AI provider
 * they chose, never to our servers.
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
        prefs.putString(PREF_PRESET, preset.name)
        prefs.putString(PREF_KEY, apiKey)
        prefs.putString(PREF_MODEL, model)
        prefs.putString(PREF_BASE_URL, baseUrl)
    }

    companion object {
        private const val PREF_PRESET = "ai.preset"
        private const val PREF_KEY = "ai.key"
        private const val PREF_MODEL = "ai.model"
        private const val PREF_BASE_URL = "ai.baseUrl"

        /** The saved connection; a first visit starts on Claude with its first suggested model. */
        fun load(prefs: PreferencesManager): AiSettings {
            val savedPreset = prefs.getString(PREF_PRESET)
            val preset = AiPreset.entries.firstOrNull { it.name == savedPreset } ?: AiPreset.CLAUDE
            return AiSettings(
                preset,
                prefs.getString(PREF_KEY).orEmpty(),
                prefs.getString(PREF_MODEL)?.takeIf { it.isNotBlank() }
                    ?: preset.models.firstOrNull().orEmpty(),
                prefs.getString(PREF_BASE_URL)?.takeIf { it.isNotBlank() } ?: preset.baseUrl,
            )
        }

        /** Removes the saved key and keeps the rest of the connection. */
        fun forget(prefs: PreferencesManager) {
            prefs.putString(PREF_KEY, "")
        }
    }
}

/** Whether the connected AI can draw a lab's picture. */
val AiSettings.canDraw: Boolean
    get() = preset.canDraw
