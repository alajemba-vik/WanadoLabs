package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import com.wanadolabs.ui.components.Chip
import com.wanadolabs.ui.components.Eyebrow
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.InputKind
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.NumberBadge
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.screens.studio.AiConnection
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

/** The services whose address the person types (the others have it filled in). */
private val ADDRESS_TYPED = setOf(AiPreset.CUSTOM, AiPreset.OLLAMA)

/**
 * Connecting the person's own AI. Folded, it is one quiet line; open, a short numbered guide:
 * choose a provider, get and paste a key, choose a model.
 */
@Composable
fun StudioAiSetup(
    session: StudioSession,
    onCreate: (() -> Unit)? = null,
    inDialog: Boolean = false,
) {
    val connection = session.connection
    if (!connection.panelOpen) {
        FoldedSetup(connection)
        return
    }
    val saved = connection.settings
    val scope = rememberCoroutineScope()
    var preset by remember { mutableStateOf(saved.preset) }
    var key by remember { mutableStateOf(saved.apiKey) }
    var model by remember { mutableStateOf(saved.model) }
    var baseUrl by remember { mutableStateOf(saved.baseUrl) }
    val body: @Composable ColumnScope.() -> Unit = {
        if (!inDialog) SetupHeader(connection)
        else {
            if (connection.createAfterSetup)
                Txt(stringResource(Res.string.studio_setup_first), Type.bodyStrong)
            Txt(stringResource(Res.string.studio_setup_intro), Type.caption, Ink.ink2)
        }
        PresetChoice(preset) { chosen ->
            preset = chosen
            model = chosen.models.firstOrNull().orEmpty()
            baseUrl = chosen.baseUrl
            if (!chosen.needsKey) key = ""
        }
        preset.note?.let { Txt(stringResource(it), Type.caption, Ink.ink2) }
        if (preset.needsKey) KeySteps(preset, key) { key = it }
        ModelStep(preset, model, number = if (preset.needsKey) KEY_STEPS + 1 else 1) { model = it }
        if (preset in ADDRESS_TYPED)
            TextInput(
                stringResource(Res.string.studio_api_address),
                baseUrl,
                { baseUrl = it.trim() },
                Modifier.fillMaxWidth(),
                placeholder = API_ADDRESS_HINT,
            )
        Txt(whereTheKeyGoes(preset), Type.caption, Ink.mintDark)
        val next = AiSettings(preset, key, model, baseUrl)
        PushButton(
            stringResource(
                if (connection.createAfterSetup) Res.string.studio_connect_and_create
                else Res.string.studio_use_ai
            ),
            {
                val createNow = connection.createAfterSetup
                connection.save(next)
                if (createNow) {
                    if (onCreate != null) onCreate() else scope.launch { session.send() }
                }
            },
            enabled = next.ready,
        )
        if (saved.apiKey.isNotBlank())
            QuietButton(
                stringResource(
                    if (isWeb) Res.string.studio_forget_key_browser
                    else Res.string.studio_forget_key_device
                ),
                {
                    key = ""
                    connection.forgetKey()
                },
            )
    }
    if (inDialog)
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Space.md),
            content = body,
        )
    else PaddedCard(content = body)
}

/** The panel's title and the way to close it; when creating waits on it, why it opened. */
@Composable
private fun SetupHeader(connection: AiConnection) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Eyebrow(stringResource(Res.string.studio_ai_setup), Modifier.weight(1f))
        LinkButton(
            stringResource(Res.string.action_close),
            connection::closePanel,
        )
    }
    if (connection.createAfterSetup)
        Txt(stringResource(Res.string.studio_setup_first), Type.bodyStrong, Ink.ink)
    Txt(stringResource(Res.string.studio_setup_intro), Type.caption, Ink.ink2)
}

/** How many steps [KeySteps] adds before choosing a model. */
private const val KEY_STEPS = 2

/** Steps 1 and 2 for a service that needs a key: where to get one, and where to paste it. */
@Composable
private fun KeySteps(preset: AiPreset, key: String, onKey: (String) -> Unit) {
    val label = stringResource(preset.label)
    val hasKeyPage = preset.keyUrl.isNotEmpty()
    Step(
        1,
        stringResource(Res.string.studio_step_key),
        if (hasKeyPage) stringResource(Res.string.studio_step_key_detail, label)
        else stringResource(Res.string.studio_step_key_detail_generic),
    ) {
        if (hasKeyPage) DocLink(stringResource(Res.string.studio_open_keys, label), preset.keyUrl)
    }
    Step(2, stringResource(Res.string.studio_step_paste)) {
        TextInput(
            "",
            key,
            { onKey(it.trim()) },
            Modifier.fillMaxWidth(),
            kind = InputKind.Password,
            placeholder =
                if (preset == AiPreset.CLAUDE) CLAUDE_KEY_HINT
                else stringResource(Res.string.studio_key_hint, label),
        )
    }
}

/** Choosing a model: one-tap choices where there are some, a name field, and where to look. */
@Composable
private fun ModelStep(
    preset: AiPreset,
    model: String,
    number: Int,
    onModel: (String) -> Unit,
) {
    val hint = preset.modelHint?.let { stringResource(it) }
    Step(
        number,
        stringResource(Res.string.studio_step_model),
        if (preset.models.isEmpty()) hint.orEmpty() else "",
    ) {
        ModelChoice(preset, model, onModel)
        TextInput(
            "",
            model,
            { onModel(it.trim()) },
            Modifier.fillMaxWidth(),
            placeholder = hint ?: stringResource(Res.string.studio_model_name),
        )
        if (preset.modelsUrl.isNotEmpty())
            DocLink(
                stringResource(Res.string.studio_model_names, stringResource(preset.label)),
                preset.modelsUrl,
            )
    }
}

/** Where the person's key is kept and sent, or that nothing leaves their computer. */
@Composable
private fun whereTheKeyGoes(preset: AiPreset): String {
    val provider = stringResource(preset.providerName)
    return when {
        !preset.needsKey -> stringResource(Res.string.studio_ollama_local)
        isWeb -> stringResource(Res.string.studio_key_kept_browser, provider)
        else -> stringResource(Res.string.studio_key_kept_device, provider)
    }
}

/** The setup folded to one line: which AI is connected, and the way to change it. */
@Composable
private fun FoldedSetup(connection: AiConnection) {
    val settings = connection.settings
    PaddedCard {
        Row(
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(Dim.radiusSm))
                .clickable(role = Role.Button, onClick = connection::openPanel),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Eyebrow(stringResource(Res.string.studio_ai_setup))
                Txt(
                    if (settings.ready)
                        stringResource(
                            Res.string.studio_ai_connected,
                            stringResource(settings.preset.label),
                            settings.model,
                        )
                    else stringResource(Res.string.studio_ai_not_connected),
                    Type.caption,
                    Ink.ink2,
                    maxLines = 2,
                )
            }
            Txt(
                stringResource(
                    if (settings.ready) Res.string.studio_change else Res.string.studio_set_up
                ),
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
            .forEach { option ->
                Chip(
                    stringResource(option.label),
                    preset == option,
                    { if (preset != option) onChoose(option) },
                )
            }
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
        preset.models.forEachIndexed { index, name ->
            Chip(
                if (index == 0) stringResource(Res.string.studio_model_best, name) else name,
                model == name,
                { onChoose(name) },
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
        text,
        // A device with no browser to open it in throws; the link then does nothing, and the
        // provider's name in the text still says where to look.
        { runCatching { uri.openUri(url) } },
        color = Ink.electricDark,
        style = Type.caption,
        trailing = Glyph.External,
    )
}
