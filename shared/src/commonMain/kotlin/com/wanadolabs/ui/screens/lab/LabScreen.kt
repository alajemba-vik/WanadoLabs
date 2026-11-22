package com.wanadolabs.ui.screens.lab

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut

import com.wanadolabs.core.lab.parseLab

import com.wanadolabs.core.lab.LabSpec

import com.wanadolabs.data.model.LabInfo

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.data.repository.PackException
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.bench.BenchView
import com.wanadolabs.ui.bench.BenchSurface
import com.wanadolabs.ui.bench.RendererRegistry
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Pips
import com.wanadolabs.ui.PlatformBackHandler
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SpeechBubble
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopObject
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.TappableMascot
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.floatingShadow
import com.wanadolabs.utils.megabytes
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.data.prefGet
import com.wanadolabs.data.prefSet
import androidx.compose.ui.semantics.Role

/** Lab ids that start with this are the person's own labs (see UserLabsRepository), not catalog labs. */
const val USER_LAB_PREFIX = "user:"

/**
 * Fetches everything one lab needs and checks the lab file before it is opened. [onDownload] hears
 * (bytes done, bytes total) while packs that are not on the device yet are downloaded.
 */
suspend fun loadLab(labId: String, onDownload: (Long, Long) -> Unit = { _, _ -> }): LabViewModel {
    val content = AppModule.content
    val info: LabInfo
    val spec: LabSpec
    if (labId.startsWith(USER_LAB_PREFIX)) {
        // A lab the person made in Lab Studio (or a Studio draft being tried out). It uses the same
        // field, parts and pictures as the bundled labs, so the field's packs must be ready.
        val mine = AppModule.userLabs.get(labId.removePrefix(USER_LAB_PREFIX)) ?: throw PackException("This lab isn't on this device. Open My labs to sync it.")
        spec = parseLab(mine.json)
        info = LabInfo(labId, 0, mine.title, mine.activity, "core", "")
        val packs = content.catalog?.field(spec.field)?.projects.orEmpty().map { it.pack }.distinct()
        val total = packs.flatMap { content.missing(it) }.distinctBy { it.id }.sumOf { it.bytes }
        var base = 0L
        for (pack in packs) {
            var last = 0L
            content.ensure(pack) { done, t -> last = t; onDownload(base + done, total) }
            base += last
        }
    } else {
        info = content.catalog?.lab(labId) ?: throw PackException("This lab is not in the catalog.")
        content.ensure(info.pack, onDownload)
        spec = content.lab(info)
    }
    val field = FieldRegistry.get(spec.field) ?: throw PackException("This app version does not include the '${spec.field}' field.")
    val renderer = RendererRegistry.get(field.id) ?: throw PackException("No renderer for '${field.id}'.")
    val problems = LabCheck.validate(spec, field)
    if (problems.isNotEmpty()) throw PackException("This lab file has a problem: ${problems.first()}")
    val probe = com.wanadolabs.core.lab.LabRunner(spec, field).also { it.start() }
    val images = HashMap<String, ImageBitmap?>()
    for (key in renderer.imageKeys(probe.scene)) images[key] = content.image(key.substringBefore('/'), key.substringAfter('/'))
    return LabViewModel(info, spec, field, renderer, content.reactions(field.id), content.partTexts(field.id), images, AppModule.progress)
}

@Composable
fun LabScreen(labId: String, onBack: () -> Unit, onOpenLab: (String) -> Unit) {
    var vm by remember(labId) { mutableStateOf<LabViewModel?>(null) }
    var error by remember(labId) { mutableStateOf("") }
    var attempt by remember(labId) { mutableStateOf(0) }
    var done by remember(labId) { mutableStateOf(0L) }
    var total by remember(labId) { mutableStateOf(0L) }
    var wood by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(Unit) { wood = AppModule.content.image("core", "bench/wood.jpg") }
    // Leaving the screen cancels this effect, which stops the download; files already saved are kept,
    // so the next attempt resumes where this one stopped.
    LaunchedEffect(labId, attempt) {
        error = ""
        try { vm = loadLab(labId) { d, t -> done = d; total = t } }
        catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { error = e.message ?: "The lab could not be opened." }
    }
    val model = vm
    if (model == null) {
        PlatformBackHandler(true, onBack)
        Box(Modifier.fillMaxSize()) {
            BenchSurface(wood, Modifier.matchParentSize())
            PreparingLab(error, done, total, onCancel = onBack, onRetry = { attempt++ })
        }
        return
    }
    LaunchedEffect(model) {
        var last = 0L
        while (true) withFrameNanos { t -> if (last != 0L) model.tick(((t - last) / 1_000_000_000f).coerceAtMost(0.05f)); last = t }
    }
    val ui = model.ui
    // Lab numbers restart in every field, so "next" and "N of M" only make sense within this lab's own field.
    val isUserLab = model.info.id.startsWith(USER_LAB_PREFIX)
    val labs = if (isUserLab) emptyList() else AppModule.content.catalog?.field(model.lab.field)?.labs?.sortedBy { it.order }.orEmpty()
    val next = labs.firstOrNull { it.order > model.info.order }
    var controlsOpen by remember(model) { mutableStateOf(false) }
    var focusWorkshop by remember(model) { mutableStateOf(false) }
    var meterExpanded by remember(model) { mutableStateOf(false) }
    var prompt by remember(model) { mutableStateOf<LabPrompt?>(null) }
    val requestLeave = { if (ui.completed) onBack() else prompt = LabPrompt.Leave }
    // Always enabled: App's handler stands aside for labs, so anything this one ignores falls through to
    // the system and closes the app. Back peels off the topmost layer first.
    PlatformBackHandler(enabled = true) {
        when {
            model.coach != null -> model.skipCoach()
            prompt != null -> prompt = null
            controlsOpen -> controlsOpen = false
            model.detailOpen -> model.closeDetail()
            meterExpanded -> meterExpanded = false
            else -> requestLeave()
        }
    }

    Box(Modifier.fillMaxSize()) {
        BenchSurface(wood, Modifier.matchParentSize())
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val narrow = maxWidth < 680.dp
            val guideHeight = ((maxHeight - Dim.tray - 76.dp) * .48f).coerceAtLeast(82.dp)
            Column(Modifier.fillMaxSize()) {
                if (!focusWorkshop) {
                    LabToolbar(model, ui, labs.size, requestLeave, onMore = { controlsOpen = true })
                } else {
                    Row(
                        Modifier.fillMaxWidth().padding(start = Space.md, end = Space.md, top = Space.hud),
                        horizontalArrangement = Arrangement.End
                    ) {
                        CircleButton("Lab options", Glyph.More, { controlsOpen = true })
                    }
                }
                if (model.lab.instrument != null || ui.recover.isNotEmpty() || ui.completed && model.resultDismissed) {
                    LabTools(model, ui, meterExpanded, onToggleMeter = { meterExpanded = !meterExpanded })
                }
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                    // A phone held sideways moves the parts rack to the right, so the guide sits at the bottom
                    // left and leaves the rack clear.
                    val side = com.wanadolabs.ui.bench.trayOnSide(maxWidth, maxHeight)
                    val rackEnd = if (side) com.wanadolabs.ui.bench.TRAY_SIDE_WIDTH else 0.dp
                    val showGuide = !model.detailOpen && ui.text.isNotBlank() && !(ui.completed && !model.resultDismissed)
                    BenchView(model, reserveGuideSpace = narrow && !focusWorkshop)
                    RotateHint(
                        show = LocalCompact.current && maxHeight > maxWidth && model.coach == null && !ui.completed,
                        rotated = side,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = Space.sm)
                    )
                    if (showGuide) {
                        LabGuide(
                            model, ui, modifier = Modifier.align(Alignment.BottomStart)
                                .padding(start = Space.md, end = Space.md + rackEnd, bottom = if (side) Space.md else Dim.tray + Space.sm)
                                .widthIn(max = if (narrow) 440.dp else 322.dp)
                                .fillMaxWidth()
                                // Sideways the bench is short but has no rack below it, so the card may use its full height.
                                .heightIn(max = if (side) (maxHeight - Space.xxl).coerceAtLeast(120.dp) else guideHeight)
                        )
                    }
                    if (model.detailOpen) DetailPanel(model, Modifier.align(Alignment.CenterEnd).padding(end = rackEnd))
                    model.lab.instrument?.let { instrument ->
                        val duration = if (Motion.reduced) 0 else 150
                        androidx.compose.animation.AnimatedVisibility(
                            visible = meterExpanded,
                            modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = Space.md),
                            enter = fadeIn(tween(duration)), exit = fadeOut(tween(duration))
                        ) {
                            InstrumentDetails(instrument, ui.facts, ui.goalMet)
                        }
                    }
                }
            }
        }
        val sessionPrompt = prompt
        when {
            sessionPrompt != null -> LabConfirmation(sessionPrompt, cancel = { prompt = null }) {
                prompt = null
                controlsOpen = false
                when (sessionPrompt) {
                    LabPrompt.Restart -> {
                        meterExpanded = false
                        model.restart()
                    }
                    LabPrompt.Leave -> onBack()
                }
            }
            controlsOpen -> LabOptions(model, focusWorkshop, { focusWorkshop = it }, close = { controlsOpen = false }) {
                if (it == LabPrompt.Leave) requestLeave() else prompt = it
            }
        }
        var celebrate by remember(ui.completed) { mutableStateOf(false) }
        val still = Motion.reduced
        LaunchedEffect(ui.completed, still) {
            if (ui.completed) {
                if (!still) kotlinx.coroutines.delay(360)
                celebrate = true
            }
        }
        if (ui.completed && !model.resultDismissed && celebrate) {
            ResultSheet(model, ui, next?.let { { onOpenLab(it.id) } }, onBack)
        }
        model.coach?.let { CoachOverlay(it, model::advanceCoach, model::skipCoach) }
    }
}

/**
 * A one-time nudge on a phone held upright: the bench has more room sideways. It goes after a few seconds,
 * when tapped, or as soon as the phone is turned, and never comes back. Portrait still works fully.
 */
@Composable
private fun RotateHint(show: Boolean, rotated: Boolean, modifier: Modifier) {
    var pending by remember { mutableStateOf(prefGet(ROTATE_HINT_KEY) != "seen") }
    fun done() { pending = false; prefSet(ROTATE_HINT_KEY, "seen") }
    // Turning the phone is the hint working: no need to show it again.
    LaunchedEffect(rotated) { if (rotated && pending) done() }
    val visible = pending && show
    LaunchedEffect(visible) { if (visible) { kotlinx.coroutines.delay(6000); done() } }
    androidx.compose.animation.AnimatedVisibility(
        visible = visible, modifier = modifier,
        enter = fadeIn(tween(if (Motion.reduced) 0 else 200)), exit = fadeOut(tween(if (Motion.reduced) 0 else 200))
    ) {
        val shape = RoundedCornerShape(50)
        Row(
            Modifier.clip(shape).background(Ink.surface).border(Border.hairline, Ink.line, shape)
                .clickable(role = Role.Button, onClickLabel = "Dismiss") { done() }
                .padding(horizontal = Space.lg, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            GlyphIcon(Glyph.Rotate, 22.dp, Ink.forest)
            Txt("Turn your phone sideways for a bigger bench", Type.caption, Ink.forest)
        }
    }
}

private const val ROTATE_HINT_KEY = "hint.rotate-bench.v1"

@Composable
private fun LabGuide(model: LabViewModel, ui: LabUi, modifier: Modifier) {
    val selected = model.selected != null
    val title = if (ui.title == "YOUR NEXT MOVE") {
        "Step ${(ui.step + 1).coerceAtMost(ui.pips.size)} of ${ui.pips.size}"
    } else if (ui.title == "PUFF-PUFF NOTICES") "Puff-Puff noticed" else ui.title
    val short = rememberScrollState()
    SpeechBubble(
        text = ui.text, modifier = modifier.verticalScroll(short),
        title = title, options = ui.options, onOption = model::answer, action = ui.action, onAction = model::bubbleAction,
        accessory = if (model.puffPuffOn) ({
            TappableMascot(
                ui.pose, 40.dp, { if (selected) model.select(null) else model.hint() },
                label = if (selected) "Back to steps" else "Get a hint"
            )
        }) else null,
        onHint = if (selected) ({ model.select(null) }) else ({ model.hint() }),
        hintLabel = if (selected) "Back to steps" else "Hint"
    )
}

@Composable
private fun LabToolbar(vm: LabViewModel, ui: LabUi, total: Int, onBack: () -> Unit, onMore: () -> Unit) {
    val done = if (ui.completed) ui.pips.size else ui.step
    val shape = RoundedCornerShape(Dim.radiusCard)
    val field = AppModule.content.catalog?.field(vm.field.id)?.title ?: vm.field.id
    // Space.hud below the safe area keeps the bar clear of the Dynamic Island / notch rather than touching it.
    Box(Modifier.fillMaxWidth().padding(start = Space.md, end = Space.md, top = Space.hud, bottom = Space.xs), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 660.dp).fillMaxWidth()
                .clip(shape).background(Ink.surface).border(Border.hairline, Ink.line.copy(alpha = .65f), shape)
                .padding(horizontal = Space.sm, vertical = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            CircleButton("Back", Glyph.Back, onBack, fill = Ink.canvasWarm, size = Dim.touch)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                val index = if (vm.info.id.startsWith(USER_LAB_PREFIX)) "My lab" else "Lab ${vm.info.order} of $total"
                Txt("$field · $index", Type.caption, Ink.forest, maxLines = 1)
                Txt(vm.lab.title, Type.title, Ink.ink, maxLines = 1)
                Pips(ui.pips.size, done, Modifier.widthIn(max = 280.dp).fillMaxWidth())
            }
            CircleButton("Lab options", Glyph.More, onMore, fill = Ink.canvasWarm, size = Dim.touch)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabTools(vm: LabViewModel, ui: LabUi, meterExpanded: Boolean, onToggleMeter: () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        vm.lab.instrument?.let { InstrumentChip(it, ui.facts, ui.goalMet, meterExpanded, onToggleMeter) }
        // These float over the bench, not on a card: full width would cover the circuit.
        ui.recover.forEachIndexed { i, label -> QuietButton(label, { vm.recover(i) }, fillOnCompact = false) }
        if (ui.completed && vm.resultDismissed) WorkshopAction("See results", { vm.resultDismissed = false }, fillOnCompact = false)
    }
}

@Composable
private fun CoachOverlay(prompt: CoachPrompt, advance: () -> Unit, skip: () -> Unit) {
    LabPanel(prompt.title, close = skip) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            Mascot(prompt.pose, 64.dp)
            Txt(prompt.text, Type.body, Ink.ink2, Modifier.weight(1f))
        }
        WorkshopAction(prompt.action, advance)
        QuietButton("Skip walkthrough", skip)
    }
}

@Composable
private fun DetailPanel(vm: LabViewModel, modifier: Modifier = Modifier) {
    val text = vm.selectedText ?: return
    var cutaway by remember(text.type) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(text.type) { cutaway = if (text.cutaway.isEmpty()) null else AppModule.content.findImage(text.cutaway) }
    val panelShape = RoundedCornerShape(topStart = Dim.radiusLg, bottomStart = Dim.radiusLg)
    Column(
        modifier.fillMaxHeight().widthIn(max = 420.dp).fillMaxWidth(.92f).floatingShadow(panelShape).clip(panelShape).background(Ink.paper)
            .verticalScroll(rememberScrollState()).padding(Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.md)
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
    val still = Motion.reduced
    val amount by animateFloatAsState(if (shown || still) 1f else 0f, tween(if (still) 0 else 215))
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().background(Ink.ink.copy(alpha = 0.60f)).pointerInput(Unit) { detectTapGestures { } })
        Column(
            Modifier.safeDrawingPadding().padding(Space.lg).widthIn(max = 470.dp).fillMaxWidth()
                .graphicsLayer { alpha = amount; translationY = (1f - amount) * 10.dp.toPx() }
                .floatingShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper)
                .verticalScroll(rememberScrollState()).padding(Space.xl),
            verticalArrangement = Arrangement.spacedBy(Space.md), horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.size(width = 180.dp, height = 114.dp), contentAlignment = Alignment.Center) {
                WorkshopArt(WorkshopObject.Badge, Modifier.size(106.dp).align(if (vm.puffPuffOn) Alignment.CenterStart else Alignment.Center))
                if (vm.puffPuffOn) Mascot("cheer", 88.dp, Modifier.align(Alignment.BottomEnd), celebrate = true)
            }
            Txt(if (ui.stars == 3) "Brilliant build!" else "Lab complete", Type.displayLg, align = TextAlign.Center)
            RevealStars(ui.stars)
            val xp by animateIntAsState(if (shown || still) ui.stars * 10 else 0, tween(if (still) 0 else 420))
            Txt("+$xp XP · Progress saved", Type.caption, Ink.forest)
            Txt(vm.lab.learned, Type.body, Ink.ink2, align = TextAlign.Center)
            Txt(
                when { ui.destroyed > 0 -> "Parts destroyed: ${ui.destroyed}. Finish without breaking anything for the second star."
                    ui.stars < 3 -> "No hints and every guess right first time earns the third star."
                    else -> "Three stars. Nothing broken, no hints." },
                Type.caption, Ink.muted, align = TextAlign.Center
            )
            WorkshopAction(if (onNext != null) "Next lab" else "Back to workshop", onNext ?: onBack)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally)) {
                val half = if (com.wanadolabs.ui.components.LocalCompact.current) Modifier.weight(1f) else Modifier
                QuietButton("Replay", { vm.restart() }, half)
                QuietButton("Inspect build", { vm.resultDismissed = true }, half)
            }
        }
    }
}

/** Stars settle in order, the same way on either workbench. */
@Composable
private fun RevealStars(stars: Int) {
    val still = Motion.reduced
    Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        repeat(3) { i ->
            var landed by remember { mutableStateOf(still) }
            LaunchedEffect(still) {
                if (!still) kotlinx.coroutines.delay(100L + i * 105L)
                landed = true
            }
            val k by animateFloatAsState(if (landed || still) 1f else 0f, tween(if (still) 0 else 170))
            Txt("★", Type.displayLg.copy(fontSize = Type.displayLg.fontSize * 1.25f), if (i < stars) Ink.star else Ink.line,
                Modifier.graphicsLayer { scaleX = 0.4f + 0.6f * k; scaleY = 0.4f + 0.6f * k; alpha = if (i < stars) k.coerceIn(0f, 1f) else 1f })
        }
    }
}

/**
 * What a mission shows before it opens. Usually a moment; when its pack is not on the device yet, a
 * download with its size and progress, which can be cancelled, and retried (resuming) if it fails.
 */
@Composable
private fun PreparingLab(error: String, done: Long, total: Long, onCancel: () -> Unit, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(Space.xxl),
        verticalArrangement = Arrangement.spacedBy(Space.md, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Mascot(if (error.isEmpty()) "focus" else "burned", 96.dp)
        val w = Modifier.widthIn(max = 360.dp).fillMaxWidth()
        when {
            error.isNotEmpty() -> {
                Txt("Couldn't open this lab", Type.title, Ink.ink, w, align = TextAlign.Center)
                Txt(error, Type.body, Ink.ink2, w, align = TextAlign.Center)
                Column(w, verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    PushButton("Try again", onRetry, Modifier.fillMaxWidth())
                    QuietButton("Back", onCancel, Modifier.fillMaxWidth())
                }
            }
            total > 0 -> {
                Txt("Downloading lab materials", Type.title, Ink.ink, w, align = TextAlign.Center)
                Txt("This lab will be available offline after the download.", Type.body, Ink.ink2, w, align = TextAlign.Center)
                val f = (done.toFloat() / total).coerceIn(0f, 1f)
                Box(w.height(8.dp).clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.paper)) {
                    Box(Modifier.fillMaxWidth(f).height(8.dp).clip(RoundedCornerShape(Dim.radiusSm)).background(Ink.forest))
                }
                Txt("${megabytes(done)} of ${megabytes(total)}", Type.caption, Ink.ink2, w, align = TextAlign.Center)
                QuietButton("Cancel", onCancel, w)
            }
            else -> Txt("Getting the lab ready…", Type.body, Ink.ink, w, align = TextAlign.Center)
        }
    }
}
