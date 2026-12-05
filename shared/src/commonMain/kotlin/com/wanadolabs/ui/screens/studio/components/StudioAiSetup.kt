package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import com.wanadolabs.data.isWeb
import com.wanadolabs.studio.AiPreset
import com.wanadolabs.studio.AiSettings
import com.wanadolabs.studio.pictureModel
import com.wanadolabs.ui.components.Chip
import com.wanadolabs.ui.components.Eyebrow
import com.wanadolabs.ui.components.InputKind
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.NumberBadge
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.action_close
import wanadolabs.shared.generated.resources.studio_ai_connected
import wanadolabs.shared.generated.resources.studio_ai_not_connected
import wanadolabs.shared.generated.resources.studio_ai_setup
import wanadolabs.shared.generated.resources.studio_api_address
import wanadolabs.shared.generated.resources.studio_change
import wanadolabs.shared.generated.resources.studio_connect_and_create
import wanadolabs.shared.generated.resources.studio_forget_key_browser
import wanadolabs.shared.generated.resources.studio_forget_key_device
import wanadolabs.shared.generated.resources.studio_key_hint
import wanadolabs.shared.generated.resources.studio_key_kept_browser
import wanadolabs.shared.generated.resources.studio_key_kept_device
import wanadolabs.shared.generated.resources.studio_model_best
import wanadolabs.shared.generated.resources.studio_model_name
import wanadolabs.shared.generated.resources.studio_model_names
import wanadolabs.shared.generated.resources.studio_ollama_local
import wanadolabs.shared.generated.resources.studio_open_keys
import wanadolabs.shared.generated.resources.studio_set_up
import wanadolabs.shared.generated.resources.studio_setup_first
import wanadolabs.shared.generated.resources.studio_setup_intro
import wanadolabs.shared.generated.resources.studio_step_key
import wanadolabs.shared.generated.resources.studio_step_key_detail
import wanadolabs.shared.generated.resources.studio_step_key_detail_generic
import wanadolabs.shared.generated.resources.studio_step_model
import wanadolabs.shared.generated.resources.studio_step_paste
import wanadolabs.shared.generated.resources.studio_use_ai

/** What a Claude key starts with, shown as its placeholder. */
private const val CLAUDE_KEY_HINT = "sk-ant-…"

/** The shape of an OpenAI-compatible address, shown as its placeholder. */
private const val API_ADDRESS_HINT = "https://…/v1"

/** The provider's name without the note in brackets: "Gemini (Google)" is "Gemini". */
internal val AiPreset.providerName: String
    get() = label.substringBefore(" (")

/**
 * Connecting the person's own AI. Folded, it is one quiet line; open, a short numbered guide:
 * choose a provider, get and paste a key, choose a model.
 */
@Composable
fun StudioAiSetup(session: StudioSession) {
    if (!session.editingSettings) return FoldedSetup(session)
    val s = session.settings
    val scope = rememberCoroutineScope()
    var preset by remember { mutableStateOf(s.preset) }
    var key by remember { mutableStateOf(s.apiKey) }
    var model by remember { mutableStateOf(s.model) }
    var baseUrl by remember { mutableStateOf(s.baseUrl) }
    PaddedCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eyebrow(stringResource(Res.string.studio_ai_setup), Modifier.weight(1f))
            LinkButton(
                stringResource(Res.string.action_close),
                {
                    session.editingSettings = false
                    session.createAfterSetup = false
                },
            )
        }
        if (session.createAfterSetup)
            Txt(stringResource(Res.string.studio_setup_first), Type.bodyStrong, Ink.ink)
        Txt(stringResource(Res.string.studio_setup_intro), Type.caption, Ink.ink2)
        PresetChoice(preset) { p ->
            preset = p
            model = p.models.firstOrNull().orEmpty()
            baseUrl = p.baseUrl
            if (!p.needsKey) key = ""
        }
        if (preset.note.isNotEmpty()) Txt(preset.note, Type.caption, Ink.ink2)
        if (preset.needsKey) {
            Step(
                1,
                stringResource(Res.string.studio_step_key),
                if (preset.keyUrl.isNotEmpty())
                    stringResource(Res.string.studio_step_key_detail, preset.label)
                else stringResource(Res.string.studio_step_key_detail_generic),
            ) {
                if (preset.keyUrl.isNotEmpty())
                    DocLink(
                        stringResource(Res.string.studio_open_keys, preset.label),
                        preset.keyUrl,
                    )
            }
            Step(2, stringResource(Res.string.studio_step_paste)) {
                TextInput(
                    "",
                    key,
                    { key = it.trim() },
                    Modifier.fillMaxWidth(),
                    kind = InputKind.Password,
                    placeholder =
                        if (preset == AiPreset.CLAUDE) CLAUDE_KEY_HINT
                        else stringResource(Res.string.studio_key_hint, preset.label),
                )
            }
        }
        Step(
            if (preset.needsKey) 3 else 1,
            stringResource(Res.string.studio_step_model),
            if (preset.models.isEmpty()) preset.modelHint else "",
        ) {
            ModelChoice(preset, model) { model = it }
            TextInput(
                "",
                model,
                { model = it.trim() },
                Modifier.fillMaxWidth(),
                placeholder =
                    preset.modelHint.ifBlank { stringResource(Res.string.studio_model_name) },
            )
            if (preset.modelsUrl.isNotEmpty())
                DocLink(
                    stringResource(Res.string.studio_model_names, preset.label),
                    preset.modelsUrl,
                )
        }
        if (preset == AiPreset.CUSTOM || preset == AiPreset.OLLAMA)
            TextInput(
                stringResource(Res.string.studio_api_address),
                baseUrl,
                { baseUrl = it.trim() },
                Modifier.fillMaxWidth(),
                placeholder = API_ADDRESS_HINT,
            )
        Txt(
            when {
                !preset.needsKey -> stringResource(Res.string.studio_ollama_local)
                isWeb -> stringResource(Res.string.studio_key_kept_browser, preset.providerName)
                else -> stringResource(Res.string.studio_key_kept_device, preset.providerName)
            },
            Type.caption,
            Ink.mintDark,
        )
        val next = AiSettings(preset, key, model, baseUrl)
        PushButton(
            stringResource(
                if (session.createAfterSetup) Res.string.studio_connect_and_create
                else Res.string.studio_use_ai
            ),
            {
                if (next.preset != s.preset) session.pictureModel = next.preset.pictureModel
                session.saveSettings(next)
                if (session.createAfterSetup) {
                    session.createAfterSetup = false
                    scope.launch { session.send() }
                }
            },
            enabled = next.ready,
        )
        if (s.apiKey.isNotBlank())
            QuietButton(
                stringResource(
                    if (isWeb) Res.string.studio_forget_key_browser
                    else Res.string.studio_forget_key_device
                ),
                {
                    key = ""
                    session.forgetKey()
                },
            )
    }
}

/** The setup folded to one line: which AI is connected, and the way to change it. */
@Composable
private fun FoldedSetup(session: StudioSession) {
    val s = session.settings
    PaddedCard {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm)).clickable(
                role = Role.Button
            ) {
                session.editingSettings = true
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Eyebrow(stringResource(Res.string.studio_ai_setup))
                Txt(
                    if (s.ready)
                        stringResource(Res.string.studio_ai_connected, s.preset.label, s.model)
                    else stringResource(Res.string.studio_ai_not_connected),
                    Type.caption,
                    Ink.ink2,
                    maxLines = 2,
                )
            }
            Txt(
                stringResource(if (s.ready) Res.string.studio_change else Res.string.studio_set_up),
                Type.bodyStrong,
                Ink.brand,
                Modifier.padding(Space.sm),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetChoice(preset: AiPreset, onChoose: (AiPreset) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        // Ollama runs on a computer; a phone has no local model to reach.
        AiPreset.entries
            .filter { isWeb || it != AiPreset.OLLAMA }
            .forEach { p -> Chip(p.label, preset == p, { if (preset != p) onChoose(p) }) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelChoice(preset: AiPreset, model: String, onChoose: (String) -> Unit) {
    if (preset.models.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        preset.models.forEachIndexed { i, m ->
            Chip(
                if (i == 0) stringResource(Res.string.studio_model_best, m) else m,
                model == m,
                { onChoose(m) },
            )
        }
    }
}

/** One numbered step of the connection guide. */
@Composable
private fun Step(
    number: Int,
    title: String,
    detail: String = "",
    content: @Composable () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        NumberBadge(number.toString())
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Txt(title, Type.bodyStrong, Ink.ink)
            if (detail.isNotEmpty()) Txt(detail, Type.caption, Ink.ink2)
            content()
        }
    }
}

/** Opens a provider's page in a new browser tab. */
@Composable
private fun DocLink(text: String, url: String) {
    val uri = LocalUriHandler.current
    LinkButton(
        "$text ↗",
        { runCatching { uri.openUri(url) } },
        color = Ink.electricDark,
        style = Type.caption,
    )
}
