package com.wanadolabs.ui.screens.lab

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.data.repository.PackException
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.bench.BenchView
import com.wanadolabs.ui.bench.RendererRegistry
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Pips
import com.wanadolabs.ui.components.PocketMeter
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SpeechBubble
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.floatingShadow

/** Fetches everything one lab needs and checks the lab file before it is opened. */
suspend fun loadLab(labId: String): LabViewModel {
    val content = AppModule.content
    val info = content.catalog?.lab(labId) ?: throw PackException("This lab is not in the catalog.")
    content.ensure(info.pack) {}
    val spec = content.lab(info)
    val field = FieldRegistry.get(spec.field) ?: throw PackException("This app version does not include the '${spec.field}' field.")
    val renderer = RendererRegistry.get(field.id) ?: throw PackException("No renderer for '${field.id}'.")
    val problems = LabCheck.validate(spec, field)
    if (problems.isNotEmpty()) throw PackException("This lab file has a problem: ${problems.first()}")
    val probe = com.wanadolabs.core.lab.LabRunner(spec, field).also { it.start() }
    val images = HashMap<String, ImageBitmap?>()
    for (key in renderer.imageKeys(probe.scene) + "core/bench/wood.jpg") images[key] = content.image(key.substringBefore('/'), key.substringAfter('/'))
    return LabViewModel(info, spec, field, renderer, content.reactions(field.id), content.partTexts(field.id), images, AppModule.progress)
}

@Composable
fun LabScreen(labId: String, onBack: () -> Unit, onOpenLab: (String) -> Unit) {
    var vm by remember(labId) { mutableStateOf<LabViewModel?>(null) }
    var error by remember(labId) { mutableStateOf("") }
    LaunchedEffect(labId) {
        try { vm = loadLab(labId) } catch (e: Exception) { error = e.message ?: "The lab could not be opened." }
    }
    val model = vm
    if (model == null) {
        Column(Modifier.fillMaxSize().background(Ink.ink), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Mascot(if (error.isEmpty()) "focus" else "burned", 96.dp)
            Txt(error.ifEmpty { "Getting the lab ready…" }, Type.body, Ink.paper, Modifier.padding(16.dp).widthIn(max = 420.dp), align = TextAlign.Center)
            if (error.isNotEmpty()) QuietButton("Back", onBack, Modifier.width(160.dp))
        }
        return
    }
    LaunchedEffect(model) {
        var last = 0L
        while (true) withFrameNanos { t -> if (last != 0L) model.tick(((t - last) / 1_000_000_000f).coerceAtMost(0.05f)); last = t }
    }
    val ui = model.ui
    val labs = AppModule.content.catalog?.fields?.flatMap { it.labs }?.sortedBy { it.order }.orEmpty()
    val next = labs.firstOrNull { it.order > model.info.order }

    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.ink)) {
        // A phone held upright is narrower than it is tall. The sidebar of instrument + buttons was a
        // fixed 220dp regardless of orientation, which on a ~360-400dp-wide portrait phone ate well over
        // half the screen. Below the bench instead of beside it, it only costs height, which a phone has
        // more of in portrait than width.
        val portrait = maxWidth < maxHeight
        Column(Modifier.fillMaxSize()) {
            TopBar(model, ui, labs.size, onBack, portrait)
            if (portrait) {
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    Box(Modifier.weight(1f).fillMaxWidth()) { BenchArea(model, ui) }
                    Rail(model, ui, portrait = true)
                }
            } else {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Box(Modifier.weight(1f).fillMaxHeight()) { BenchArea(model, ui) }
                    Rail(model, ui, portrait = false)
                }
            }
        }
    }
    if (ui.completed && !model.resultDismissed) ResultSheet(model, ui, next?.let { { onOpenLab(it.id) } }, onBack)
}

/** The bench canvas plus everything that floats over it: the mascot's speech bubble and the part detail panel. */
@Composable
private fun BoxScope.BenchArea(model: LabViewModel, ui: LabUi) {
    BenchView(model)
    if (!model.detailOpen && ui.text.isNotEmpty() && !(ui.completed && !model.resultDismissed)) Row(
        Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = Dim.tray + 8.dp, end = 10.dp), verticalAlignment = Alignment.Bottom
    ) {
        Mascot(ui.pose, 72.dp, Modifier.clickable { if (model.selected != null) model.select(null) else model.hint() })
        SpeechBubble(ui.text, Modifier.padding(start = 6.dp, bottom = 22.dp).widthIn(max = 290.dp), ui.title, ui.options, model::answer, ui.action, model::bubbleAction)
    }
    if (model.detailOpen) DetailPanel(model, Modifier.align(Alignment.CenterEnd))
}

@Composable
private fun TopBar(vm: LabViewModel, ui: LabUi, total: Int, onBack: () -> Unit, portrait: Boolean) {
    val done = if (ui.completed) ui.pips.size else ui.step
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(Dim.topBar).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircleButton("Back", Glyph.Back, onBack)
            Column(if (portrait) Modifier.weight(1f) else Modifier.widthIn(max = 260.dp)) {
                Txt("${vm.field.id.uppercase()} · LAB ${vm.info.order} OF $total", Type.label, Ink.brandLight, maxLines = 1)
                Txt(vm.lab.title, Type.title.copy(fontSize = Type.bodyStrong.fontSize), Ink.paper, maxLines = 1)
            }
            // Portrait has no room for a progress strip between the title and the buttons; it gets its
            // own full-width row underneath instead, where it is actually legible.
            if (!portrait) Pips(ui.pips.size, done, Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (vm.namesOn) Ink.brandLight else Ink.paper.copy(alpha = 0.15f)).clickable { vm.toggleNames() }
                    .padding(horizontal = if (portrait) 8.dp else 12.dp, vertical = 8.dp)
            ) { Txt("Names", Type.caption, if (vm.namesOn) Ink.brandDark else Ink.paper) }
            CircleButton("Start over", Glyph.Restart, { vm.restart() }, size = if (portrait) Dim.touch else Dim.iconButton)
        }
        if (portrait) Pips(ui.pips.size, done, Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp))
    }
}

@Composable
private fun Rail(vm: LabViewModel, ui: LabUi, portrait: Boolean) {
    if (portrait) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            vm.lab.instrument?.let { PocketMeter(it, ui.facts, ui.goalMet, Modifier.width(150.dp)) }
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ui.recover.forEachIndexed { i, label -> PushButton(label, { vm.recover(i) }, Modifier.width(150.dp)) }
                if (ui.completed && vm.resultDismissed) PushButton("Results", { vm.resultDismissed = false }, Modifier.width(150.dp))
                QuietButton("Reset view", { vm.resetView() }, Modifier.width(150.dp))
            }
        }
    } else {
        Column(Modifier.width(Dim.rail).fillMaxHeight().padding(start = 4.dp, end = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            vm.lab.instrument?.let { PocketMeter(it, ui.facts, ui.goalMet, Modifier.fillMaxWidth()) }
            Spacer(Modifier.weight(1f))
            ui.recover.forEachIndexed { i, label -> PushButton(label, { vm.recover(i) }, Modifier.fillMaxWidth()) }
            if (ui.completed && vm.resultDismissed) PushButton("Results", { vm.resultDismissed = false }, Modifier.fillMaxWidth())
            QuietButton("Reset view", { vm.resetView() }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DetailPanel(vm: LabViewModel, modifier: Modifier = Modifier) {
    val text = vm.selectedText ?: return
    var cutaway by remember(text.type) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(text.type) { cutaway = if (text.cutaway.isEmpty()) null else AppModule.content.findImage(text.cutaway) }
    val panelShape = RoundedCornerShape(topStart = Dim.radiusLg, bottomStart = Dim.radiusLg)
    Column(
        modifier.fillMaxHeight().fillMaxWidth(0.45f).floatingShadow(panelShape).clip(panelShape).background(Ink.paper)
            .verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt(text.name, Type.displayLg, modifier = Modifier.weight(1f))
            CircleButton("Close", Glyph.Close, { vm.closeDetail() }, fill = Ink.paper2)
        }
        cutaway?.let { Image(bitmap = it, contentDescription = "Inside a ${text.name}", modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusMd))) }
        Txt(text.long, Type.body)
    }
}

@Composable
private fun ResultSheet(vm: LabViewModel, ui: LabUi, onNext: (() -> Unit)?, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Ink.ink.copy(alpha = 0.55f)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 620.dp).padding(16.dp).floatingShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper).padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Mascot("cheer", 110.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("Lab complete", Type.displayLg)
                StarRow(ui.stars, 30.dp)
                Txt(vm.lab.learned, Type.body, Ink.ink2)
                Txt(
                    when { ui.destroyed > 0 -> "Parts destroyed: ${ui.destroyed}. Finish without breaking anything for the second star."
                        ui.stars < 3 -> "No hints and every guess right first time earns the third star."
                        else -> "Three stars. Nothing broken, no hints." },
                    Type.caption, Ink.muted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onNext != null) PushButton("Next lab", onNext, Modifier.weight(1f)) else PushButton("All labs", onBack, Modifier.weight(1f))
                    QuietButton("Do it again", { vm.restart() }, Modifier.weight(1f))
                    QuietButton("Explore", { vm.resultDismissed = true }, Modifier.weight(1f))
                }
            }
        }
    }
}
