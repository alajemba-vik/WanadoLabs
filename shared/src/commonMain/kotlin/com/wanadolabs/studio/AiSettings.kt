package com.wanadolabs.studio

import com.wanadolabs.BuildKonfig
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
import wanadolabs.shared.generated.resources.ai_wanadolabs
import wanadolabs.shared.generated.resources.ai_wanadolabs_note
import wanadolabs.shared.generated.resources.ai_wanadolabs_provider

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
    /**
     * Free Claude with no key, through the Cloudflare Worker in ai-proxy/
     * ([BuildKonfig.AI_PROXY_URL]). The Worker adds the key, accepts only these models and answers
     * 429 once a visitor's or the day's limit is reached. Writing is called exactly like [CLAUDE],
     * at the Worker's address; pictures go to its OpenAI-style images endpoint, which the Worker
     * sends to Gemini.
     */
    WANADOLABS(
        Res.string.ai_wanadolabs,
        AiProvider.CLAUDE,
        BuildKonfig.AI_PROXY_URL.trimEnd('/'),
        keyUrl = "",
        modelsUrl = "",
        needsKey = false,
        models = listOf("claude-sonnet-5-5", "claude-haiku-5-5"),
        note = Res.string.ai_wanadolabs_note,
        canDraw = true,
        pictureModel = "gemini-2.5-flash-image",
        providerName = Res.string.ai_wanadolabs_provider,
    ),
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
         * The services Lab Studio offers: only WanadoLabs AI in this release, and none when the
         * build has no Worker address. The learner's own key ([OWN_KEY]) is hidden, as are
         * OpenRouter, Ollama and Other until they have been tested end to end; their presets stay
         * so they can come back by editing [offeredFor].
         */
        val offered: List<AiPreset> = offeredFor(BuildKonfig.AI_PROXY_URL)

        /** The learner's own Claude, OpenAI or Gemini key: built, hidden for this release. */
        val OWN_KEY: List<AiPreset> = listOf(CLAUDE, OPENAI, GEMINI)

        /**
         * Where a learner starts: WanadoLabs AI when offered. Without it, Claude with no key, which
         * is never ready, so Lab Studio works as it does without an AI.
         */
        val default: AiPreset = offered.firstOrNull() ?: CLAUDE

        /** The offered services when WanadoLabs AI's Worker is at [proxyUrl]; blank offers none. */
        internal fun offeredFor(proxyUrl: String): List<AiPreset> =
            if (proxyUrl.isBlank()) emptyList() else listOf(WANADOLABS)
    }
}

/**
 * The AI connection Lab Studio uses, stored only on this device. WanadoLabs AI has no key; an own
 * key (hidden for this release) is sent only to the provider chosen, never to our servers.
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

        /**
         * The saved connection; a first visit starts on [AiPreset.default] (WanadoLabs AI when
         * offered) with its first suggested model. A saved service no longer offered (an own key)
         * moves to the default, and its key is left unused.
         */
        fun load(prefs: PreferencesManager): AiSettings {
            val savedPreset = prefs.getString(PREF_PRESET)
            val preset = AiPreset.offered.firstOrNull { it.name == savedPreset }
            if (preset == null) return fresh(AiPreset.default)
            return AiSettings(
                preset,
                if (preset.needsKey) prefs.getString(PREF_KEY).orEmpty() else "",
                prefs.getString(PREF_MODEL)?.takeIf {
                    it.isNotBlank() && (preset != AiPreset.WANADOLABS || it in preset.models)
                } ?: preset.models.firstOrNull().orEmpty(),
                // WanadoLabs AI's address comes from the build, so a moved Worker is followed.
                prefs.getString(PREF_BASE_URL)?.takeIf {
                    it.isNotBlank() && preset != AiPreset.WANADOLABS
                } ?: preset.baseUrl,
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
