package com.wanadolabs.ui.screens.studio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.wanadolabs.AppConfig
import com.wanadolabs.data.isWeb
import com.wanadolabs.di.AppModule
import com.wanadolabs.studio.AiPreset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.layout.size
import com.wanadolabs.studio.AiSettings
import com.wanadolabs.ui.components.Chip
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.screens.lab.USER_LAB_PREFIX
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.raisedShadow
import kotlinx.coroutines.launch

/**
 * Lab Studio (web only): describe a lab, your own AI writes it, the app checks it can be completed,
 * you try it on the bench, refine it by chatting, and save it to your account.
 */
@Composable
fun StudioScreen(onBack: () -> Unit, onOpenLab: (String) -> Unit, onOpenAccount: () -> Unit) {
    val session = AppModule.studio
    val fields = AppModule.content.catalog?.fields.orEmpty().filter { it.active }
    LaunchedEffect(Unit) {
        if (session.fieldId.isEmpty()) session.fieldId = fields.firstOrNull()?.id.orEmpty()
        if (AppModule.auth.signedIn) AppModule.userLabs.refresh()
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.canvas)) {
        val wide = maxWidth >= 900.dp
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = 1180.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Header(onBack)
                if (!isWeb) {
                    Card { Txt("Lab Studio works on the web, where there's a keyboard and room to work. Open ${AppConfig.WEB_APP_URL.ifBlank { "WanaDoLabs on a computer" }} to create labs; they'll appear in My labs here.", Type.body, Ink.ink2) }
                    return@Column
                }
                // Creation comes first; the AI connection is an "AI setup" area that opens only when
                // it's needed (or asked for), so the first impression is an idea, not an API key.
                if (wide) Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        Conversation(session, fields.map { it.id to it.title })
                        AiCard(session)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        ResultCard(session, onOpenLab, onOpenAccount)
                        MyLabsCard(session, onOpenLab, onOpenAccount)
                    }
                } else {
                    Conversation(session, fields.map { it.id to it.title })
                    AiCard(session)
                    ResultCard(session, onOpenLab, onOpenAccount)
                    MyLabsCard(session, onOpenLab, onOpenAccount)
                }
            }
        }
    }
}

@Composable
private fun Header(onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircleButton("Back", Glyph.Back, onBack, fill = Ink.surfaceMuted, color = Ink.ink)
        Column(Modifier.weight(1f)) {
            Txt("LAB STUDIO", Type.label, Ink.brandDark)
            Txt("Invent a lab", Type.displayLg, Ink.ink)
        }
        Mascot("thinking", 54.dp)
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
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { session.editingSettings = true }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt("AI SETUP", Type.label, Ink.muted)
                    Txt(if (s.ready) "${s.preset.label} · ${s.model}" else "Not connected yet. You'll connect your own AI once.", Type.caption, Ink.ink2, maxLines = 2)
                }
                Txt(if (s.ready) "Change" else "Set up", Type.caption, Ink.brandDark, Modifier.padding(6.dp))
            }
            return@Card
        }
        var preset by remember { mutableStateOf(s.preset) }
        var key by remember { mutableStateOf(s.apiKey) }
        var model by remember { mutableStateOf(s.model) }
        var baseUrl by remember { mutableStateOf(s.baseUrl) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("AI SETUP", Type.label, Ink.muted, Modifier.weight(1f))
            Txt("Close", Type.caption, Ink.brandDark, Modifier.clip(RoundedCornerShape(8.dp)).clickable { session.editingSettings = false; session.createAfterSetup = false }.padding(6.dp))
        }
        if (session.createAfterSetup) Txt("One-time step: connect an AI, and your lab starts building right after.", Type.bodyStrong, Ink.ink)
        Txt("Lab Studio uses an AI account you already have, or a free model on your computer. You pay your provider directly for what you use.", Type.caption, Ink.ink2)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AiPreset.entries.forEach { p ->
                Chip(p.label, preset == p, {
                    if (preset != p) { preset = p; model = p.models.firstOrNull().orEmpty(); baseUrl = p.baseUrl; if (!p.needsKey) key = "" }
                })
            }
        }
        if (preset.note.isNotEmpty()) Txt(preset.note, Type.caption, Ink.ink2)

        if (preset.needsKey) {
            Step(1, "Get an API key", if (preset.keyUrl.isNotEmpty()) "Sign in (or sign up) on ${preset.label}'s site, create a key, and copy it. New accounts may need to add a little credit first." else "Create a key in your provider's dashboard and copy it.") {
                if (preset.keyUrl.isNotEmpty()) DocLink("Open ${preset.label}'s API keys page", preset.keyUrl)
            }
            Step(2, "Paste it here", "") {
                TextInput("", key, { key = it.trim() }, Modifier.fillMaxWidth(), password = true,
                    placeholder = if (preset == AiPreset.CLAUDE) "sk-ant-…" else "Your ${preset.label} API key")
            }
        }
        Step(if (preset.needsKey) 3 else 1, "Choose a model", if (preset.models.isEmpty()) preset.modelHint else "") {
            if (preset.models.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                preset.models.forEachIndexed { i, m -> Chip(if (i == 0) "$m (best)" else m, model == m, { model = m }) }
            }
            TextInput("", model, { model = it.trim() }, Modifier.fillMaxWidth(), placeholder = preset.modelHint.ifBlank { "Model name" })
            if (preset.modelsUrl.isNotEmpty()) DocLink("See ${preset.label}'s model names", preset.modelsUrl)
        }
        if (preset == AiPreset.CUSTOM || preset == AiPreset.OLLAMA) {
            TextInput("API address", baseUrl, { baseUrl = it.trim() }, Modifier.fillMaxWidth(), placeholder = "https://…/v1")
        }
        Txt(
            if (preset.needsKey) "Your key is kept only in this browser and sent only to ${preset.label.substringBefore(" (")}. It never goes to WanaDoLabs."
            else "Nothing leaves your computer: requests go straight to Ollama.",
            Type.caption, Ink.mintDark
        )
        val next = AiSettings(preset, key, model, baseUrl)
        PushButton(if (session.createAfterSetup) "Connect and create my lab" else "Use this AI", {
            next.save(); session.settings = next; session.editingSettings = false
            if (session.createAfterSetup) { session.createAfterSetup = false; scope.launch { session.send() } }
        }, Modifier.fillMaxWidth(), enabled = next.ready)
        if (s.apiKey.isNotBlank()) QuietButton("Forget my key on this browser", {
            AiSettings.forget(); key = ""; session.settings = AiSettings.load(); session.editingSettings = true
        }, Modifier.fillMaxWidth())
    }
}

/** One numbered step of the connection guide. */
@Composable
private fun Step(number: Int, title: String, detail: String, content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(50)).background(Ink.brandLight), contentAlignment = Alignment.Center) {
            Txt("$number", Type.label, Ink.brandDark)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
    Txt("$text ↗", Type.caption, Ink.electricDark, Modifier.clip(RoundedCornerShape(8.dp)).clickable { runCatching { uri.openUri(url) } }.padding(vertical = 4.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Conversation(session: StudioSession, fields: List<Pair<String, String>>) {
    val scope = rememberCoroutineScope()
    val editing = session.lab != null
    Card {
        Txt(if (editing) "CHANGE YOUR LAB" else "WHAT DO YOU WANT TO TEACH?", Type.label, Ink.muted)
        if (!editing) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                fields.forEach { (id, title) -> Chip(title, session.fieldId == id, { session.fieldId = id }) }
            }
        }
        session.messages.forEach { m -> Bubble(m) }
        if (session.busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Mascot("focus", 40.dp)
            Txt(session.status.ifBlank { "Working…" }, Type.body, Ink.ink2)
        }
        TextInput(
            "", session.request, { session.request = it }, Modifier.fillMaxWidth(), minLines = 3, enabled = !session.busy,
            placeholder = if (editing) "e.g. Make the fault harder to find, or add a question about why it happened."
            else if (session.fieldId == "hardware") "e.g. A lab where the PC boots but there's no picture, and the child has to find out why."
            else "e.g. A lab about why two LEDs in a row are dimmer than one."
        )
        if (!editing && session.messages.isEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ideas(session.fieldId).forEach { idea -> Chip(idea, false, { session.request = idea }) }
            }
        }
        PushButton(
            if (session.busy) "Working…" else if (editing) "Change the lab" else "Create the lab",
            {
                if (session.settings.ready) scope.launch { session.send() }
                else { session.createAfterSetup = true; session.editingSettings = true }
            }, Modifier.fillMaxWidth(),
            enabled = !session.busy && session.request.isNotBlank() && session.fieldId.isNotEmpty()
        )
    }
}

private fun ideas(fieldId: String) = when (fieldId) {
    "hardware" -> listOf("Find out why the PC won't boot", "Choose memory for a gaming PC", "Cool down an overheating CPU")
    else -> listOf("Make an LED fade with a knob", "Spot the burned-out part", "Why does a resistor matter?")
}

@Composable
private fun Bubble(m: StudioMessage) {
    val shape = RoundedCornerShape(Dim.radiusMd)
    Box(Modifier.fillMaxWidth(), contentAlignment = if (m.fromPerson) Alignment.CenterEnd else Alignment.CenterStart) {
        Box(
            Modifier.widthIn(max = 460.dp).clip(shape)
                .background(if (m.isError) Ink.badLight else if (m.fromPerson) Ink.brandLight else Ink.canvasWarm).padding(12.dp)
        ) { Txt(m.text, Type.body, Ink.ink) }
    }
}

@Composable
private fun ResultCard(session: StudioSession, onOpenLab: (String) -> Unit, onOpenAccount: () -> Unit) {
    val scope = rememberCoroutineScope()
    val lab = session.lab
    Card {
        Txt("YOUR LAB", Type.label, Ink.muted)
        if (lab == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Mascot("point", 64.dp)
                Txt("Describe a lab and it will appear here. Every lab is tested on the bench before you see it.", Type.body, Ink.ink2, Modifier.weight(1f))
            }
            return@Card
        }
        val spec = lab.spec
        Txt(spec.title, Type.displayLg, Ink.ink)
        Txt(spec.learned, Type.body, Ink.ink2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tag("${spec.steps.size} steps")
            Tag(spec.activity.replaceFirstChar { it.uppercase() })
            Tag("✓ Tested: it can be finished", good = true)
            if (session.unsaved) Tag("Not saved")
        }
        spec.steps.forEachIndexed { i, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Txt("${i + 1}", Type.label, Ink.brandDark)
                Txt(step.label.ifBlank { step.kind } + (if (step.say.isNotBlank()) ": " + step.say else ""), Type.caption, Ink.ink2, maxLines = 2)
            }
        }
        PushButton("Try it on the bench", { onOpenLab(USER_LAB_PREFIX + StudioSession.DRAFT_ID) }, Modifier.fillMaxWidth(), fill = Ink.electric, edge = Ink.electricDark, textColor = Ink.ink)
        if (AppModule.auth.signedIn) {
            PushButton(if (session.savedId.isEmpty()) "Save to my labs" else if (session.unsaved) "Save changes" else "Saved", {
                scope.launch { session.save() }
            }, Modifier.fillMaxWidth(), enabled = !session.busy && (session.unsaved || session.savedId.isEmpty()))
        } else if (AppConfig.accountsEnabled) {
            PushButton("Sign in to save it", onOpenAccount, Modifier.fillMaxWidth())
        }
        if (session.saveMessage.isNotEmpty()) Txt(session.saveMessage, Type.caption, if (session.unsaved) Ink.bad else Ink.mintDark)
        QuietButton("Start a new lab", { session.startOver() }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun MyLabsCard(session: StudioSession, onOpenLab: (String) -> Unit, onOpenAccount: () -> Unit) {
    if (!AppConfig.accountsEnabled) return
    val scope = rememberCoroutineScope()
    val repo = AppModule.userLabs
    var confirmDelete by remember { mutableStateOf("") }
    Card {
        Txt("MY LABS", Type.label, Ink.muted)
        if (!AppModule.auth.signedIn) {
            Txt("Sign in to keep your labs and play them on your phone.", Type.body, Ink.ink2)
            QuietButton("Sign in or create an account", onOpenAccount, Modifier.fillMaxWidth())
            return@Card
        }
        if (repo.error.isNotEmpty()) Txt(repo.error, Type.caption, Ink.bad)
        if (repo.labs.isEmpty()) Txt(if (repo.syncing) "Loading…" else "Nothing saved yet.", Type.body, Ink.ink2)
        repo.labs.forEach { lab ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusMd)).background(if (lab.id == session.savedId) Ink.brandLight else Ink.canvasWarm).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Txt(lab.title, Type.bodyStrong, Ink.ink, maxLines = 1)
                    Txt((AppModule.content.catalog?.field(lab.field)?.title ?: lab.field).uppercase(), Type.label, Ink.muted, maxLines = 1)
                }
                Link("Play") { onOpenLab(USER_LAB_PREFIX + lab.id) }
                Link("Edit") { session.edit(lab) }
                Link(if (confirmDelete == lab.id) "Really delete?" else "Delete", danger = true) {
                    if (confirmDelete != lab.id) confirmDelete = lab.id
                    else scope.launch {
                        runCatching { repo.delete(lab.id) }
                        if (session.savedId == lab.id) session.startOver()
                        confirmDelete = ""
                    }
                }
            }
        }
    }
}

@Composable
private fun Link(text: String, danger: Boolean = false, onClick: () -> Unit) =
    Txt(text, Type.caption, if (danger) Ink.bad else Ink.brandDark, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp), maxLines = 1)

@Composable
private fun Tag(text: String, good: Boolean = false) =
    Box(Modifier.clip(RoundedCornerShape(50)).background(if (good) Ink.goodLight else Ink.surfaceMuted).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Txt(text, Type.label, Ink.ink, maxLines = 1)
    }

@Composable
private fun Card(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(Dim.radiusLg)
    Column(
        Modifier.fillMaxWidth().raisedShadow(shape).clip(shape).background(Ink.surface).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) { content() }
}
