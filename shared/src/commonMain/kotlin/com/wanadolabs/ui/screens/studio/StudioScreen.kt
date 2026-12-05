package com.wanadolabs.ui.screens.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.AppConfig
import com.wanadolabs.data.isWeb
import com.wanadolabs.data.model.USER_LAB_PREFIX
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.pictureFrom
import com.wanadolabs.data.rememberPicturePicker
import com.wanadolabs.studio.AiPreset
import com.wanadolabs.studio.AiSettings
import com.wanadolabs.studio.canDraw
import com.wanadolabs.studio.pictureModel
import com.wanadolabs.ui.components.BenchLook
import com.wanadolabs.ui.components.Chip
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/**
 * Lab Studio, on every platform: describe a lab, your own AI writes it, the app checks it can be
 * completed, you try it on the bench, refine it by chatting, give it your own title, description
 * and picture, and save it to your account.
 */
@Composable
fun StudioScreen(
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
    viewModel: StudioViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = viewModel.session
    val fields = state.fields
    val wide = LocalExpanded.current
    val names = fields.map {
        it.id to
            BenchLook.forField(it.id).let {
                org.jetbrains.compose.resources.stringResource(it.title)
            }
    }
    // Desktop: the lab being made is the page's centre (request, then the lab itself as a large
    // stage), and
    // the AI connection and saved labs sit in the rail, like the inspector of an authoring tool.
    WorkshopPage(
        header = { WorkshopHeader("Lab Studio", onBack) },
        aside =
            if (wide)
                ({
                    AiCard(session)
                    MyLabsCard(session, state, viewModel::delete, onOpenLab, onOpenAccount)
                })
            else null,
    ) {
        if (wide) {
            Conversation(session, names)
            ResultCard(session, state.signedIn, { viewModel.save() }, onOpenLab, onOpenAccount)
        } else {
            Conversation(session, names)
            AiCard(session)
            ResultCard(session, state.signedIn, { viewModel.save() }, onOpenLab, onOpenAccount)
            MyLabsCard(session, state, viewModel::delete, onOpenLab, onOpenAccount)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiCard(session: StudioSession) {
    val s = session.settings
    val scope = rememberCoroutineScope()
    Card {
        if (!session.editingSettings) {
            // Folded: one quiet line. Open it to change providers, keys or models.
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm)).clickable {
                    session.editingSettings = true
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    Txt("AI SETUP", Type.label, Ink.muted)
                    Txt(
                        if (s.ready) "${s.preset.label} · ${s.model}"
                        else "Not connected yet. You'll connect your own AI once.",
                        Type.caption,
                        Ink.ink2,
                        maxLines = 2,
                    )
                }
                Txt(
                    if (s.ready) "Change" else "Set up",
                    Type.bodyStrong,
                    Ink.brand,
                    Modifier.padding(Space.sm),
                )
            }
            return@Card
        }
        var preset by remember { mutableStateOf(s.preset) }
        var key by remember { mutableStateOf(s.apiKey) }
        var model by remember { mutableStateOf(s.model) }
        var baseUrl by remember { mutableStateOf(s.baseUrl) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("AI SETUP", Type.label, Ink.muted, Modifier.weight(1f))
            Txt(
                "Close",
                Type.bodyStrong,
                Ink.brand,
                Modifier.clip(RoundedCornerShape(Dim.radiusSm))
                    .clickable {
                        session.editingSettings = false
                        session.createAfterSetup = false
                    }
                    .padding(Space.sm),
            )
        }
        if (session.createAfterSetup)
            Txt(
                "One-time step: connect an AI, and your lab starts building right after.",
                Type.bodyStrong,
                Ink.ink,
            )
        Txt(
            "Lab Studio uses an AI account you already have, or a free model on your computer. You pay your provider directly for what you use.",
            Type.caption,
            Ink.ink2,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            // Ollama runs on a computer; a phone has no local model to reach.
            AiPreset.entries
                .filter { isWeb || it != AiPreset.OLLAMA }
                .forEach { p ->
                    Chip(
                        p.label,
                        preset == p,
                        {
                            if (preset != p) {
                                preset = p
                                model = p.models.firstOrNull().orEmpty()
                                baseUrl = p.baseUrl
                                if (!p.needsKey) key = ""
                            }
                        },
                    )
                }
        }
        if (preset.note.isNotEmpty()) Txt(preset.note, Type.caption, Ink.ink2)

        if (preset.needsKey) {
            Step(
                1,
                "Get an API key",
                if (preset.keyUrl.isNotEmpty())
                    "Sign in (or sign up) on ${preset.label}'s site, create a key, and copy it. New accounts may need to add a little credit first."
                else "Create a key in your provider's dashboard and copy it.",
            ) {
                if (preset.keyUrl.isNotEmpty())
                    DocLink("Open ${preset.label}'s API keys page", preset.keyUrl)
            }
            Step(2, "Paste it here", "") {
                TextInput(
                    "",
                    key,
                    { key = it.trim() },
                    Modifier.fillMaxWidth(),
                    password = true,
                    placeholder =
                        if (preset == AiPreset.CLAUDE) "sk-ant-…"
                        else "Your ${preset.label} API key",
                )
            }
        }
        Step(
            if (preset.needsKey) 3 else 1,
            "Choose a model",
            if (preset.models.isEmpty()) preset.modelHint else "",
        ) {
            if (preset.models.isNotEmpty())
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    verticalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    preset.models.forEachIndexed { i, m ->
                        Chip(if (i == 0) "$m (best)" else m, model == m, { model = m })
                    }
                }
            TextInput(
                "",
                model,
                { model = it.trim() },
                Modifier.fillMaxWidth(),
                placeholder = preset.modelHint.ifBlank { "Model name" },
            )
            if (preset.modelsUrl.isNotEmpty())
                DocLink("See ${preset.label}'s model names", preset.modelsUrl)
        }
        if (preset == AiPreset.CUSTOM || preset == AiPreset.OLLAMA) {
            TextInput(
                "API address",
                baseUrl,
                { baseUrl = it.trim() },
                Modifier.fillMaxWidth(),
                placeholder = "https://…/v1",
            )
        }
        Txt(
            if (preset.needsKey)
                "Your key is kept only on this ${if (isWeb) "browser" else "device"} and sent only to ${preset.label.substringBefore(" (")}. It never goes to WanadoLabs."
            else "Nothing leaves your computer: requests go straight to Ollama.",
            Type.caption,
            Ink.mintDark,
        )
        val next = AiSettings(preset, key, model, baseUrl)
        PushButton(
            if (session.createAfterSetup) "Connect and create my lab" else "Use this AI",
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
                "Forget my key on this ${if (isWeb) "browser" else "device"}",
                {
                    key = ""
                    session.forgetKey()
                },
            )
    }
}

/** One numbered step of the connection guide. */
@Composable
private fun Step(number: Int, title: String, detail: String, content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Box(
            Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(Ink.brandLight),
            contentAlignment = Alignment.Center,
        ) {
            Txt("$number", Type.label, Ink.brandDark)
        }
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
    Txt(
        "$text ↗",
        Type.caption,
        Ink.electricDark,
        Modifier.clip(RoundedCornerShape(Dim.radiusSm))
            .clickable { runCatching { uri.openUri(url) } }
            .padding(vertical = Space.xs),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Conversation(session: StudioSession, fields: List<Pair<String, String>>) {
    val scope = rememberCoroutineScope()
    val editing = session.lab != null
    Card(tint = Ink.brandLight) {
        Txt(if (editing) "Refine your experiment" else "What will you build?", Type.displayLg)
        if (!editing) {
            Txt("Turn your curiosity into an experiment.", Type.caption, Ink.ink2)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                fields.forEach { (id, title) ->
                    Chip(title, session.fieldId == id, { session.fieldId = id })
                }
            }
        }
        session.messages.forEach { m -> Bubble(m) }
        if (session.busy)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Mascot("focus", 40.dp)
                Txt(session.status.ifBlank { "Working…" }, Type.body, Ink.ink2)
            }
        TextInput(
            "",
            session.request,
            { session.request = it },
            Modifier.fillMaxWidth(),
            minLines = if (LocalExpanded.current) 5 else 3,
            enabled = !session.busy,
            placeholder =
                if (editing)
                    "e.g. Make the fault harder to find, or add a question about why it happened."
                else if (session.fieldId == "hardware")
                    "e.g. A lab where the PC boots but there's no picture, and the child has to find out why."
                else "e.g. A lab about why two LEDs in a row are dimmer than one.",
        )
        if (!editing && session.messages.isEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                ideas(session.fieldId).forEach { idea ->
                    Chip(idea, false, { session.request = idea })
                }
            }
        }
        // No AI yet? Watch one being made first, from a recorded run, before setting anything up.
        if (!editing && session.messages.isEmpty() && !session.busy) {
            val play = {
                scope.launch { session.playExample() }
                Unit
            }
            val words: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                    Txt("See how it works", Type.bodyStrong, Ink.ink)
                    Txt(
                        "Watch a recorded experiment come together. No setup needed.",
                        Type.caption,
                        Ink.ink2,
                    )
                }
            }
            val box =
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(Dim.radiusMd))
                    .background(Ink.canvasWarm)
                    .padding(Space.md)
            // A phone stacks the words over a full-width button; wider screens keep them side by
            // side.
            if (LocalCompact.current)
                Column(box, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    words(Modifier.fillMaxWidth())
                    QuietButton("See an example", play, Modifier.fillMaxWidth())
                }
            else
                Row(
                    box,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    words(Modifier.weight(1f))
                    QuietButton("See an example", play, fillOnCompact = false)
                }
        }
        PushButton(
            when {
                session.busy -> "Working…"
                editing -> "Change the lab"
                // Say up front that the first lab needs an AI, rather than only after the press.
                !session.settings.ready -> "Connect AI to create"
                else -> "Create the lab"
            },
            {
                if (session.settings.ready) scope.launch { session.send() }
                else {
                    session.createAfterSetup = true
                    session.editingSettings = true
                }
            },
            enabled = !session.busy && session.request.isNotBlank() && session.fieldId.isNotEmpty(),
        )
    }
}

private fun ideas(fieldId: String) =
    when (fieldId) {
        "hardware" ->
            listOf(
                "Find out why the PC won't boot",
                "Choose memory for a gaming PC",
                "Cool down an overheating CPU",
            )
        else ->
            listOf(
                "Make an LED fade with a knob",
                "Spot the burned-out part",
                "Why does a resistor matter?",
            )
    }

@Composable
private fun Bubble(m: StudioMessage) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    Box(
        Modifier.fillMaxWidth(),
        contentAlignment = if (m.fromPerson) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier.widthIn(max = 460.dp)
                .clip(shape)
                .background(
                    if (m.isError) Ink.badLight
                    else if (m.fromPerson) Ink.brandLight else Ink.canvasWarm
                )
                .padding(Space.md)
        ) {
            Txt(m.text, Type.body, Ink.ink)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultCard(
    session: StudioSession,
    signedIn: Boolean,
    onSave: () -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val lab = session.lab
    Card {
        Txt("YOUR LAB", Type.label, Ink.muted)
        if (lab == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                Mascot("point", 64.dp)
                Txt(
                    "Describe a lab and it will appear here. Every lab is tested on the bench before you see it.",
                    Type.body,
                    Ink.ink2,
                    Modifier.weight(1f),
                )
            }
            if (LocalExpanded.current) {
                // On a wide screen the empty stage shows how a lab gets made, instead of a blank
                // box.
                val look = BenchLook.forField(session.fieldId)
                Box(
                    Modifier.fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(Dim.radiusMd))
                        .background(look.tint),
                    contentAlignment = Alignment.Center,
                ) {
                    WorkshopArt(
                        look.objectArt,
                        Modifier.fillMaxWidth().height(196.dp).padding(horizontal = Space.xxl),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                    listOf(
                            "Describe it" to "Say what you want to teach, in your own words.",
                            "Your AI writes it" to "Steps, parts and questions for the bench.",
                            "WanadoLabs tests it" to "A simulated run checks it can be finished.",
                            "Play and share" to "Try it, give it a picture, save it to your labs.",
                        )
                        .forEachIndexed { i, (title, detail) ->
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(Space.xs),
                            ) {
                                Box(
                                    Modifier.size(26.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Ink.goodLight),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Txt("${i + 1}", Type.label, Ink.brand)
                                }
                                Txt(title, Type.bodyStrong)
                                Txt(detail, Type.caption, Ink.ink2)
                            }
                        }
                }
            }
            return@Card
        }
        val spec = lab.spec
        LabCardEditor(session)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Tag("${spec.steps.size} steps")
            Tag(spec.activity.replaceFirstChar { it.uppercase() })
            Tag("Tested: it can be finished", good = true)
            if (session.example) Tag("Example")
            if (session.unsaved) Tag("Not saved")
        }
        spec.steps.forEachIndexed { i, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Txt("${i + 1}", Type.label, Ink.brandDark)
                Txt(
                    step.label.ifBlank { step.kind } +
                        (if (step.say.isNotBlank()) ": " + step.say else ""),
                    Type.caption,
                    Ink.ink2,
                    maxLines = 2,
                )
            }
        }
        PushButton("Try it", { onOpenLab(USER_LAB_PREFIX + StudioSession.DRAFT_ID) })
        if (signedIn) {
            PushButton(
                if (session.savedId.isEmpty()) "Save to my labs"
                else if (session.unsaved) "Save changes" else "Saved",
                onSave,
                enabled = !session.busy && (session.unsaved || session.savedId.isEmpty()),
            )
        } else if (AppConfig.accountsEnabled) {
            PushButton("Sign in to save it", onOpenAccount)
        }
        if (session.saveMessage.isNotEmpty()) {
            Txt(session.saveMessage, Type.caption, if (session.unsaved) Ink.bad else Ink.mintDark)
        }
        QuietButton("Start a new lab", { session.startOver() })
    }
}

/**
 * The lab's card, made the person's own: a picture (a photo from the device, or one drawn by their
 * AI), a title and a short description. The card on Home and Profile shows exactly this.
 */
@Composable
private fun LabCardEditor(session: StudioSession) {
    val scope = rememberCoroutineScope()
    val pick = rememberPicturePicker { session.usePicture(it) }
    val look = BenchLook.forField(session.fieldId)
    val image = remember(session.picture) { pictureFrom(session.picture) }
    var changingModel by remember { mutableStateOf(false) }
    val canDraw = session.settings.canDraw
    Row(
        horizontalArrangement = Arrangement.spacedBy(Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(112.dp, 92.dp)
                .clip(RoundedCornerShape(Dim.radiusMd))
                .background(look.tint),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null)
                Image(
                    image,
                    "The lab's picture",
                    Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            else WorkshopArt(look.objectArt, Modifier.size(92.dp, 72.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            QuietButton(
                if (image == null) "Add a photo" else "Change photo",
                pick,
                Modifier.fillMaxWidth(),
            )
            if (canDraw)
                QuietButton(
                    if (session.drawing) "Drawing…" else "Draw one with AI",
                    { scope.launch { session.drawPicture() } },
                    Modifier.fillMaxWidth(),
                    enabled = !session.drawing && session.pictureModel.isNotBlank(),
                )
            if (image != null) Link("Remove picture", danger = true) { session.removePicture() }
        }
    }
    if (canDraw) {
        if (changingModel || session.pictureModel.isBlank()) {
            TextInput(
                "Picture model",
                session.pictureModel,
                { session.pictureModel = it.trim() },
                Modifier.fillMaxWidth(),
                placeholder = "A picture model from ${session.settings.preset.label}",
            )
        } else
            Row(verticalAlignment = Alignment.CenterVertically) {
                Txt(
                    "Drawn by ${session.pictureModel}",
                    Type.caption,
                    Ink.ink2,
                    Modifier.weight(1f),
                    maxLines = 1,
                )
                Link("Change") { changingModel = true }
            }
    } else {
        Txt(
            if (!session.settings.ready)
                "Add a photo, or connect OpenAI or Gemini and your AI can draw one."
            else
                "${session.settings.preset.label.substringBefore(" (")} writes labs but can't draw. Add a photo, or connect OpenAI or Gemini to draw one.",
            Type.caption,
            Ink.ink2,
        )
    }
    if (session.pictureError.isNotEmpty()) Txt(session.pictureError, Type.caption, Ink.bad)
    TextInput(
        "Title",
        session.title,
        session::rename,
        Modifier.fillMaxWidth(),
        placeholder = session.lab?.spec?.title.orEmpty(),
    )
    TextInput(
        "Description",
        session.blurb,
        session::describe,
        Modifier.fillMaxWidth(),
        minLines = 2,
        placeholder = "What someone will learn or do in this lab",
    )
}

@Composable
private fun MyLabsCard(
    session: StudioSession,
    state: StudioUiState,
    onDelete: (UserLab) -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
) {
    if (!AppConfig.accountsEnabled) return
    var confirmDelete by remember { mutableStateOf("") }
    Card {
        Txt("MY LABS", Type.label, Ink.muted)
        if (!state.signedIn) {
            Txt("Sign in to keep your labs and play them on your phone.", Type.body, Ink.ink2)
            QuietButton("Sign in or create an account", onOpenAccount, Modifier.fillMaxWidth())
            return@Card
        }
        if (state.myLabsError.isNotEmpty()) Txt(state.myLabsError, Type.caption, Ink.bad)
        if (state.myLabs.isEmpty())
            Txt(if (state.myLabsSyncing) "Loading…" else "Nothing saved yet.", Type.body, Ink.ink2)
        state.myLabs.forEach { lab ->
            Column(
                Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(Dim.radiusMd))
                    .background(if (lab.id == session.savedId) Ink.brandLight else Ink.canvasWarm)
                    .padding(Space.md),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Txt(lab.title, Type.bodyStrong, Ink.ink)
                    Txt(
                        BenchLook.forField(lab.field)
                            .let { org.jetbrains.compose.resources.stringResource(it.title) }
                            .uppercase(),
                        Type.label,
                        Ink.muted,
                        maxLines = 1,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    Link("Play") { onOpenLab(USER_LAB_PREFIX + lab.id) }
                    Link("Edit") { session.edit(lab) }
                    Link(
                        if (confirmDelete == lab.id) "Really delete?" else "Delete",
                        danger = true,
                    ) {
                        if (confirmDelete != lab.id) confirmDelete = lab.id
                        else {
                            onDelete(lab)
                            confirmDelete = ""
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Link(text: String, danger: Boolean = false, onClick: () -> Unit) =
    Txt(
        text,
        Type.caption,
        if (danger) Ink.bad else Ink.brand,
        Modifier.clip(RoundedCornerShape(Dim.radiusSm))
            .clickable(onClick = onClick)
            .heightIn(min = Dim.touch)
            .padding(horizontal = Space.sm, vertical = Space.sm),
        maxLines = 1,
    )

@Composable
private fun Tag(text: String, good: Boolean = false) =
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (good) Ink.goodLight else Ink.surfaceMuted)
            .padding(horizontal = Space.md, vertical = Space.xs)
    ) {
        Txt(text, Type.label, Ink.ink, maxLines = 1)
    }

@Composable
private fun Card(
    tint: androidx.compose.ui.graphics.Color = Ink.surface,
    content: @Composable () -> Unit,
) {
    WorkshopCard(Modifier.fillMaxWidth(), tint = tint) {
        Column(Modifier.padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            content()
        }
    }
}
