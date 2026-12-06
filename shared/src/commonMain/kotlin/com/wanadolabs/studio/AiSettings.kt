package com.wanadolabs.studio

import com.wanadolabs.data.local.PreferencesManager
import org.jetbrains.compose.resources.StringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.ai_claude
import wanadolabs.shared.generated.resources.ai_claude_note
import wanadolabs.shared.generated.resources.ai_gemini
import wanadolabs.shared.generated.resources.ai_gemini_model_hint
import wanadolabs.shared.generated.resources.ai_ollama
import wanadolabs.shared.generated.resources.ai_ollama_local
import wanadolabs.shared.generated.resources.ai_ollama_model_hint
import wanadolabs.shared.generated.resources.ai_ollama_note
import wanadolabs.shared.generated.resources.ai_openai
import wanadolabs.shared.generated.resources.ai_openai_model_hint
import wanadolabs.shared.generated.resources.ai_openrouter
import wanadolabs.shared.generated.resources.ai_openrouter_model_hint
import wanadolabs.shared.generated.resources.ai_openrouter_note
import wanadolabs.shared.generated.resources.ai_other
import wanadolabs.shared.generated.resources.ai_other_model_hint
import wanadolabs.shared.generated.resources.ai_other_note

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
 * provider's docs. Words people read ([label], [providerName], [modelHint], [note]) are string
 * resources in strings_studio.xml.
 */
enum class AiPreset(
    /** The name on the provider's chip. */
    val label: StringResource,
    val provider: AiProvider,
    val baseUrl: String,
    val keyUrl: String,
    val modelsUrl: String,
    val needsKey: Boolean = true,
    /**
     * Model names offered as one-tap choices, the strongest first, then a cheaper one. OpenAI's and
     * Gemini's were checked against their models pages on 6 Dec 2026.
     */
    val models: List<String> = emptyList(),
    /** Where to find a model name, shown when there are no one-tap choices. */
    val modelHint: StringResource? = null,
    /** A word about the service under its chip. */
    val note: StringResource? = null,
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
    /** The provider's own name in sentences ("sent only to Ollama"); the label by default. */
    val providerName: StringResource = label,
) {
    CLAUDE(
        Res.string.ai_claude,
        AiProvider.CLAUDE,
        "https://api.anthropic.com",
        keyUrl = "https://platform.claude.com/settings/keys",
        modelsUrl = "https://platform.claude.com/docs/en/about-claude/models/overview",
        models = listOf("claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5"),
        note = Res.string.ai_claude_note,
    ),
    OPENAI(
        Res.string.ai_openai,
        AiProvider.OPENAI_COMPATIBLE,
        "https://api.openai.com/v1",
        keyUrl = "https://platform.openai.com/api-keys",
        modelsUrl = "https://developers.openai.com/api/docs/models",
        models = listOf("gpt-6.2-astra", "gpt-6-luna"),
        modelHint = Res.string.ai_openai_model_hint,
        canDraw = true,
        pictureModel = "gpt-image-2.5-flare",
    ),
    GEMINI(
        Res.string.ai_gemini,
        AiProvider.OPENAI_COMPATIBLE,
        "https://generativelanguage.googleapis.com/v1beta/openai",
        keyUrl = "https://aistudio.google.com/apikey",
        modelsUrl = "https://aistudio.google.com/docs/models",
        models = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite"),
        modelHint = Res.string.ai_gemini_model_hint,
        canDraw = true,
        pictureModel = "gemini-2.5-flash-image",
    ),
    OPENROUTER(
        Res.string.ai_openrouter,
        AiProvider.OPENAI_COMPATIBLE,
        "https://openrouter.ai/api/v1",
        keyUrl = "https://openrouter.ai/settings/keys",
        modelsUrl = "https://openrouter.ai/models",
        modelHint = Res.string.ai_openrouter_model_hint,
        note = Res.string.ai_openrouter_note,
    ),
    OLLAMA(
        Res.string.ai_ollama_local,
        AiProvider.OPENAI_COMPATIBLE,
        "http://localhost:11434/v1",
        keyUrl = "",
        modelsUrl = "https://ollama.com/search",
        needsKey = false,
        modelHint = Res.string.ai_ollama_model_hint,
        note = Res.string.ai_ollama_note,
        providerName = Res.string.ai_ollama,
    ),
    CUSTOM(
        Res.string.ai_other,
        AiProvider.OPENAI_COMPATIBLE,
        "",
        keyUrl = "",
        modelsUrl = "",
        modelHint = Res.string.ai_other_model_hint,
        note = Res.string.ai_other_note,
        canDraw = true,
    ),
    ;

    companion object {
        /**
         * The services Lab Studio offers. OpenRouter, Ollama and Other (any OpenAI-style address)
         * are hidden until they have been tested end to end; their presets stay so they can come
         * back by editing this list.
         */
        val offered: List<AiPreset> = entries - setOf(OPENROUTER, OLLAMA, CUSTOM)
    }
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

    /** Whether the connected AI can draw a lab's picture. */
    val canDraw: Boolean
        get() = preset.canDraw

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
            val preset = AiPreset.offered.firstOrNull { it.name == savedPreset }
            if (preset == null) return fresh(AiPreset.CLAUDE)
            return AiSettings(
                preset,
                prefs.getString(PREF_KEY).orEmpty(),
                prefs.getString(PREF_MODEL)?.takeIf { it.isNotBlank() }
                    ?: preset.models.firstOrNull().orEmpty(),
                prefs.getString(PREF_BASE_URL)?.takeIf { it.isNotBlank() } ?: preset.baseUrl,
            )
        }

        /** A new connection to [preset] with nothing typed yet. */
        private fun fresh(preset: AiPreset) =
            AiSettings(preset, "", preset.models.firstOrNull().orEmpty(), preset.baseUrl)

        /** Removes the saved key and keeps the rest of the connection. */
        fun forget(prefs: PreferencesManager) {
            prefs.putString(PREF_KEY, "")
        }
    }
}
