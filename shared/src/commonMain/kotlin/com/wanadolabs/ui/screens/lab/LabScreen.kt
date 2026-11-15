package com.wanadolabs.ui.screens.lab

import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.lab.Instrument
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
import com.wanadolabs.ui.mascot.TappableMascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.floatingShadow
import com.wanadolabs.utils.fixed
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
    var controlsOpen by remember(model) { mutableStateOf(false) }
    var focusWorkshop by remember(model) { mutableStateOf(false) }
    var meterOpen by remember(model) { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize().background(Ink.ink)) {
        // A phone held upright is narrower than it is tall. The sidebar of instrument + buttons was a
        // fixed 220dp regardless of orientation, which on a ~360-400dp-wide portrait phone ate well over
        // half the screen. Below the bench instead of beside it, it only costs height, which a phone has
        // more of in portrait than width.
        val portrait = maxWidth < maxHeight
        if (focusWorkshop) {
            // Focus mode hides app chrome, not essential controls. The lightweight meter chip and menu
            // remain reachable over the bench, so learners never get trapped in a blank full-screen view.
            Box(Modifier.fillMaxSize()) {
                BenchArea(model, ui)
                model.lab.instrument?.let { MeterDock(it, ui.facts, Modifier.align(Alignment.TopStart).padding(10.dp), onOpen = { meterOpen = true }) }
                CircleButton("Workshop controls", Glyph.More, { controlsOpen = true }, Modifier.align(Alignment.TopEnd).padding(10.dp), fill = Ink.ink.copy(alpha = 0.86f), color = Ink.paper)
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                TopBar(model, ui, labs.size, onBack, portrait) { controlsOpen = true }
                if (portrait) {
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        Box(Modifier.weight(1f).fillMaxWidth()) { BenchArea(model, ui) }
                        Rail(model, ui, portrait = true) { meterOpen = true }
                    }
                } else {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        Box(Modifier.weight(1f).fillMaxHeight()) { BenchArea(model, ui) }
                        Rail(model, ui, portrait = false) { meterOpen = true }
                    }
                }
            }
        }
        if (controlsOpen) LabControlsPanel(model, { controlsOpen = false }, onBack, focusWorkshop) { focusWorkshop = !focusWorkshop; controlsOpen = false }
        model.lab.instrument?.let { instrument -> if (meterOpen) MeterOverlay(instrument, ui.facts, ui.goalMet) { meterOpen = false } }
    }
    if (ui.completed && !model.resultDismissed) ResultSheet(model, ui, next?.let { { onOpenLab(it.id) } }, onBack)
    model.coach?.let { CoachOverlay(it, model::advanceCoach, model::skipCoach) }
}

/** The bench canvas plus everything that floats over it: the mascot's speech bubble and the part detail panel. */
@Composable
private fun BoxScope.BenchArea(model: LabViewModel, ui: LabUi) {
    BenchView(model)
    if (model.puffPuffOn && !model.detailOpen && ui.text.isNotEmpty() && !(ui.completed && !model.resultDismissed)) Row(
        Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = Dim.tray + 8.dp, end = 10.dp), verticalAlignment = Alignment.Bottom
    ) {
        TappableMascot(ui.pose, 72.dp, { if (model.selected != null) model.select(null) else model.hint() })
        SpeechBubble(ui.text, Modifier.padding(start = 6.dp, bottom = 22.dp).widthIn(max = 290.dp), ui.title, ui.options, model::answer, ui.action, model::bubbleAction)
    }
    if (model.detailOpen) DetailPanel(model, Modifier.align(Alignment.CenterEnd))
}

@Composable
private fun TopBar(vm: LabViewModel, ui: LabUi, total: Int, onBack: () -> Unit, portrait: Boolean, onMore: () -> Unit) {
    val done = if (ui.completed) ui.pips.size else ui.step
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().height(Dim.topBar).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircleButton("Back", Glyph.Back, onBack, fill = Ink.nightRaised, color = Ink.paper)
            Column(if (portrait) Modifier.weight(1f) else Modifier.widthIn(max = 260.dp)) {
                Txt("${vm.field.id.uppercase()} · LAB ${vm.info.order} OF $total", Type.label, Ink.brandLight, maxLines = 1)
                Txt(vm.lab.title, Type.title.copy(fontSize = Type.bodyStrong.fontSize), Ink.paper, maxLines = 1)
            }
            // Portrait has no room for a progress strip between the title and the buttons; it gets its
            // own full-width row underneath instead, where it is actually legible.
            if (!portrait) Pips(ui.pips.size, done, Modifier.weight(1f))
            CircleButton("Lab options", Glyph.More, onMore, fill = Ink.nightRaised, color = Ink.paper, size = if (portrait) Dim.touch else Dim.iconButton)
        }
        if (portrait) Pips(ui.pips.size, done, Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp))
    }
}

@Composable
private fun Rail(vm: LabViewModel, ui: LabUi, portrait: Boolean, onOpenMeter: () -> Unit) {
    if (portrait) {
        // A vertical phone has room below the bench. Put real, full-width controls there instead of
        // hiding essential actions in a tiny side-scrolling strip.
        Column(
            Modifier.fillMaxWidth().background(Ink.night).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            vm.lab.instrument?.let { MeterDock(it, ui.facts, Modifier.fillMaxWidth(), onOpenMeter) }
            ui.recover.forEachIndexed { i, label -> PushButton(label, { vm.recover(i) }, Modifier.fillMaxWidth()) }
            if (ui.completed && vm.resultDismissed) PushButton("See results", { vm.resultDismissed = false }, Modifier.fillMaxWidth())
        }
    } else {
        Column(Modifier.width(Dim.rail).fillMaxHeight().padding(start = 4.dp, end = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            vm.lab.instrument?.let { MeterDock(it, ui.facts, Modifier.fillMaxWidth(), onOpenMeter) }
            Spacer(Modifier.weight(1f))
            ui.recover.forEachIndexed { i, label -> PushButton(label, { vm.recover(i) }, Modifier.fillMaxWidth()) }
            if (ui.completed && vm.resultDismissed) PushButton("See results", { vm.resultDismissed = false }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun LabControlsPanel(vm: LabViewModel, close: () -> Unit, onBack: () -> Unit, focusWorkshop: Boolean, toggleFocusWorkshop: () -> Unit) {
    var confirmRestart by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val amount by animateFloatAsState(if (shown) 1f else 0f, tween(180))
    Box(Modifier.fillMaxSize().background(Ink.ink.copy(alpha = 0.34f)).clickable { close() }, contentAlignment = Alignment.TopEnd) {
        Column(
            Modifier.padding(top = 62.dp, end = 12.dp).width(264.dp).graphicsLayer { alpha = amount; translationY = -16f * (1f - amount); scaleX = 0.96f + 0.04f * amount; scaleY = 0.96f + 0.04f * amount }
                .floatingShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Txt("LAB OPTIONS", Type.label, Ink.muted)
            QuietButton(if (focusWorkshop) "Exit focus workshop" else "Focus on workshop", toggleFocusWorkshop, Modifier.fillMaxWidth())
            QuietButton(if (vm.puffPuffOn) "Hide Puff-Puff for now" else "Bring Puff-Puff back", { vm.togglePuffPuffForLab() }, Modifier.fillMaxWidth())
            QuietButton(if (vm.namesOn) "Hide part names" else "Show part names", { vm.toggleNames() }, Modifier.fillMaxWidth())
            QuietButton("Show whole bench", { vm.showOverview(); close() }, Modifier.fillMaxWidth())
            QuietButton("Focus current task", { vm.focusTask(); close() }, Modifier.fillMaxWidth())
            PushButton(if (confirmRestart) "Tap again to restart" else "Start this lab over", {
                if (confirmRestart) { vm.restart(); close() } else confirmRestart = true
            }, Modifier.fillMaxWidth(), fill = Ink.bad, edge = Ink.bad.copy(alpha = 0.65f))
            QuietButton("Leave lab", onBack, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MeterDock(instrument: Instrument, facts: Map<String, Any>, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    Box(modifier.clip(RoundedCornerShape(Dim.radiusMd)).background(Ink.ink.copy(alpha = 0.88f)).clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 9.dp)) {
        Txt("METER  ·  ${meterSummary(instrument, facts)}", Type.caption, Ink.paper, maxLines = 1)
    }
}

@Composable
private fun MeterOverlay(instrument: Instrument, facts: Map<String, Any>, goalMet: Boolean, close: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val amount by animateFloatAsState(if (shown) 1f else 0f, tween(220))
    Box(Modifier.fillMaxSize().background(Ink.ink.copy(alpha = 0.18f)).clickable(onClick = close), contentAlignment = Alignment.BottomEnd) {
        Column(
            Modifier.padding(16.dp).width(220.dp).graphicsLayer { alpha = amount; scaleX = 0.92f + 0.08f * amount; scaleY = 0.92f + 0.08f * amount }
                .floatingShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper).padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PocketMeter(instrument, facts, goalMet, Modifier.fillMaxWidth())
            QuietButton("Done", close, Modifier.fillMaxWidth())
        }
    }
}

private fun meterSummary(instrument: Instrument, facts: Map<String, Any>): String = when (instrument.type) {
    "multimeter" -> (facts["meter.text"] as? String)?.ifBlank { "OFF" } ?: "OFF"
    "rgb" -> "RGB monitor"
    else -> "${fixed((facts[instrument.fact] as? Double) ?: 0.0, 1)} mA"
}

@Composable
private fun CoachOverlay(prompt: CoachPrompt, advance: () -> Unit, skip: () -> Unit) {
    // The tour is modal: without a consuming scrim, taps can fall through and move a component while
    // Puff-Puff is still explaining the controls.
    var shown by remember(prompt.title) { mutableStateOf(false) }
    LaunchedEffect(prompt.title) { shown = true }
    val amount by animateFloatAsState(if (shown) 1f else 0f, tween(240))
    Box(Modifier.fillMaxSize().background(Ink.ink.copy(alpha = 0.48f)).clickable { }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().widthIn(max = 460.dp).padding(18.dp).graphicsLayer { alpha = amount; scaleX = 0.93f + 0.07f * amount; scaleY = 0.93f + 0.07f * amount }
                .floatingShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper).padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Mascot(prompt.pose, 96.dp)
            Txt(prompt.title, Type.displayLg, align = TextAlign.Center)
            Txt(prompt.text, Type.body, Ink.ink2, align = TextAlign.Center)
            PushButton(prompt.action, advance, Modifier.fillMaxWidth())
            QuietButton("Skip walkthrough", skip, Modifier.fillMaxWidth())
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
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val amount by animateFloatAsState(if (shown) 1f else 0f, tween(260))
    Box(Modifier.fillMaxSize().background(Ink.ink.copy(alpha = 0.55f)).clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
        Column(
            // Dialogs are designed from the narrowest phone upward. `widthIn` without `fillMaxWidth`
            // measured the old Row at its tiny intrinsic width, leaving the text a one-character column.
            Modifier.fillMaxWidth().widthIn(max = 620.dp).padding(16.dp).graphicsLayer { alpha = amount; scaleX = 0.93f + 0.07f * amount; scaleY = 0.93f + 0.07f * amount }
                .floatingShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.size(122.dp), contentAlignment = Alignment.Center) {
                RewardBurst(Modifier.fillMaxSize(), ui.stars)
                Mascot("cheer", 88.dp)
            }
            Txt(if (ui.stars == 3) "Brilliant build!" else "Mission complete", Type.displayLg, align = TextAlign.Center)
            StarRow(ui.stars, 30.dp)
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.brandLight).padding(horizontal = 10.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
                Txt("+${ui.stars * 10} BUILD XP  ·  WORKSHOP PROGRESS SAVED", Type.label, Ink.brandDark, align = TextAlign.Center)
            }
            Txt(vm.lab.learned, Type.body, Ink.ink2, align = TextAlign.Center)
            Txt(
                when { ui.destroyed > 0 -> "Parts destroyed: ${ui.destroyed}. Finish without breaking anything for the second star."
                    ui.stars < 3 -> "No hints and every guess right first time earns the third star."
                    else -> "Three stars. Nothing broken, no hints." },
                Type.caption, Ink.muted, align = TextAlign.Center
            )
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onNext != null) PushButton("Next lab", onNext, Modifier.fillMaxWidth()) else PushButton("All labs", onBack, Modifier.fillMaxWidth())
                QuietButton("Do it again", { vm.restart() }, Modifier.fillMaxWidth())
                QuietButton("Explore bench", { vm.resultDismissed = true }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** A small animated reward burst is enough to make success feel earned without delaying the next action. */
@Composable
private fun RewardBurst(modifier: Modifier = Modifier, stars: Int) {
    val phase by animateFloatAsState(1f, tween(520))
    Canvas(modifier.graphicsLayer { scaleX = 0.72f + phase * 0.28f; scaleY = 0.72f + phase * 0.28f; alpha = phase }) {
        val center = this.center
        val radius = size.minDimension * .31f
        drawCircle(Ink.star.copy(alpha = 0.15f), radius * 1.7f, center)
        repeat(10) { i ->
            val angle = i * (2f * PI.toFloat() / 10f) - PI.toFloat() / 2f
            val d = radius * (1.05f + (i % 2) * .34f)
            val at = Offset(center.x + cos(angle) * d, center.y + sin(angle) * d)
            drawCircle(if (i < stars * 3) Ink.star else Ink.brandLight, radius * .14f, at)
        }
        drawCircle(Ink.brand, radius, center)
        drawCircle(Ink.star, radius * .66f, center)
    }
}
