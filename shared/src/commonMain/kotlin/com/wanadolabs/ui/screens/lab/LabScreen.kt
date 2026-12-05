package com.wanadolabs.ui.screens.lab

import com.wanadolabs.ui.components.LocalExpanded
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.height
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import com.wanadolabs.core.field.FieldRegistry
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.core.lab.LabCheck
import com.wanadolabs.data.repository.PackException
import com.wanadolabs.di.AppModule
import com.wanadolabs.ui.bench.BenchView
import com.wanadolabs.ui.bench.BenchSurface
import com.wanadolabs.ui.bench.RendererRegistry
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.WorkshopProgress
import com.wanadolabs.ui.PlatformBackHandler
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopObject
import com.wanadolabs.ui.mascot.Mascot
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
import com.wanadolabs.data.playContinuityTone
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.heading
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.theme.raisedShadow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.SideEffect

/** Width of the guide panel on a wide screen; the bench keeps this strip clear. */
private val DESKTOP_GUIDE_WIDTH = 380.dp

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
    return LabViewModel(info, spec, field, renderer, content.reactions(field.id), content.partTexts(field.id), images, AppModule.progress, AppModule.prefs)
}

@Composable
fun LabScreen(labId: String, onBack: () -> Unit, onOpenLab: (String) -> Unit) {
    // The bench is dark, so the clock and battery icons above it are drawn light.
    com.wanadolabs.ui.LightSystemBarIcons()
    var vm by remember(labId) { mutableStateOf<LabViewModel?>(null) }
    var error by remember(labId) { mutableStateOf("") }
    var attempt by remember(labId) { mutableStateOf(0) }
    var done by remember(labId) { mutableStateOf(0L) }
    var total by remember(labId) { mutableStateOf(0L) }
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
            BenchSurface(Modifier.matchParentSize())
            PreparingLab(error, done, total, onCancel = onBack, onRetry = { attempt++ })
        }
        return
    }
    LaunchedEffect(model) {
        var last = 0L
        while (true) withFrameNanos { t -> if (last != 0L) model.tick(((t - last) / 1_000_000_000f).coerceAtMost(0.05f)); last = t }
    }
    val ui = model.ui
    val instrument = model.lab.instrument?.takeUnless { it.type == "multimeter" }
    val meter = model.runner.scene.parts.firstOrNull { it.type == "meter" && !it.inTray }
    val continuity = meter != null && ui.facts["${meter.id}.beep"] == true
    LaunchedEffect(meter?.id, continuity) { if (continuity) playContinuityTone() }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(model, ui.completed) {
        if (ui.completed && model.hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    LaunchedEffect(model, model.warningFeedback) {
        if (model.warningFeedback > 0 && model.hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.Reject)
    }
    // Lab numbers restart in every field, so "next" and "N of M" only make sense within this lab's own field.
    val isUserLab = model.info.id.startsWith(USER_LAB_PREFIX)
    val labs = if (isUserLab) emptyList() else AppModule.content.catalog?.field(model.lab.field)?.labs?.sortedBy { it.order }.orEmpty()
    val next = labs.firstOrNull { it.order > model.info.order }
    var controlsOpen by remember(model) { mutableStateOf(false) }
    var focusWorkshop by remember(model) { mutableStateOf(false) }
    var prompt by remember(model) { mutableStateOf<LabPrompt?>(null) }
    // Only ask before leaving when there is something to lose.
    val requestLeave = { if (ui.completed || !model.touched) onBack() else prompt = LabPrompt.Leave }
    // Always enabled: App's handler stands aside for labs, so anything this one ignores falls through to
    // the system and closes the app. Back peels off the topmost layer first.
    PlatformBackHandler(enabled = true) {
        when {
            model.coach != null -> model.skipCoach()
            prompt != null -> prompt = null
            controlsOpen -> controlsOpen = false
            model.detailOpen -> model.closeDetail()
            else -> requestLeave()
        }
    }

    val meterAccess = if (meter == null) Modifier else Modifier.semantics {
        val mode = ui.facts["${meter.id}.mode"]
        val value = ui.facts["${meter.id}.text"]
        val reading = when (value) {
            "FUSE" -> "Current input fuse blown"
            "PWR" -> "Disconnect circuit power before checking continuity"
            "OVER" -> "Current overload"
            else -> when (mode) {
                "V" -> "$value volts DC"
                "mA" -> "$value milliamps DC"
                "CONT" -> if (continuity) "Continuity detected, $value ohms" else "No continuity"
                else -> "Off"
            }
        }
        contentDescription = "Workbench. Multimeter, $reading"
        customActions = listOf(CustomAccessibilityAction("Change multimeter mode") {
            model.act(meter.id, ActionKind.TOGGLE)
            if (model.hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            true
        })
    }
    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    // What the camera frames around: the top bar (with room for the reading under it) and the guide's home.
    // None of it depends on where the learner has moved a panel, so moving one never moves the equipment.
    var topReserved by remember(model) { mutableStateOf(0.dp) }
    var guideBottomReserved by remember(model) { mutableStateOf(0.dp) }
    var sideGuideWidth by remember(model) { mutableStateOf(0.dp) }
    var toolbarHeight by remember(model) { mutableStateOf(0.dp) }
    val hasTools = instrument != null || ui.recover.isNotEmpty() || ui.completed && model.resultDismissed

    Box(Modifier.fillMaxSize()) {
        BenchSurface(Modifier.matchParentSize())
        // The bench takes the whole screen, edge to edge, so parts can be carried anywhere on the table,
        // including under the notch and the home indicator. It frames its work inside the clear area.
        BenchView(model, meterAccess, guideBottomReserved = guideBottomReserved, sideGuideWidth = sideGuideWidth, safe = safe, topReserved = topReserved)
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val narrow = maxWidth < 680.dp
            val toolbarRoomy = maxWidth >= 560.dp
            val side = com.wanadolabs.ui.bench.trayOnSide(maxWidth, maxHeight)
            val hasStorage = com.wanadolabs.ui.bench.hasPartsStorage(model)
            val homeDock = com.wanadolabs.ui.bench.trayDockFor(maxWidth, maxHeight)
            val sideGuide = minOf(280.dp, maxWidth * .34f)
            // Each shape of screen keeps its own arrangement; turning the phone brings back the one made for it.
            val shape = workspaceShape(maxWidth, maxHeight)
            SideEffect { model.workspace.use(shape, density.density) }
            // A question needs room for its answers and the explanation that follows; a desktop has the room.
            val share = (if (narrow) .37f else .62f) + (if (ui.options.isNotEmpty()) .10f else 0f)
            val guideHeight = ((maxHeight - (if (hasStorage && homeDock == com.wanadolabs.ui.bench.TrayDock.Bottom) Dim.tray else 0.dp) - 96.dp) * share).coerceAtLeast(82.dp)
            val showGuide = !model.detailOpen && ui.text.isNotBlank() && !(ui.completed && !model.resultDismissed)
            // The reading is given a fixed strip under the top bar when the camera frames the bench, whether it is
            // collapsed, expanded or moved: expanding it never rescales the experiment.
            val readoutReserve = if (hasTools) Dim.touch + Space.sm * 2 else 0.dp
            SideEffect {
                val openGuide = showGuide && !model.guideTucked
                guideBottomReserved = if (!side && narrow && openGuide) guideHeight + Space.md else 0.dp
                sideGuideWidth = if (openGuide && side) sideGuide + Space.md * 2
                    else if (openGuide && !narrow) DESKTOP_GUIDE_WIDTH + Space.md * 2 else 0.dp
            }
            Column(Modifier.onGloballyPositioned { c ->
                toolbarHeight = with(density) { c.size.height.toDp() }
                topReserved = with(density) { (c.positionInRoot().y + c.size.height).toDp() } + readoutReserve
            }) {
                if (!focusWorkshop) {
                    LabToolbar(
                        model.lab.title, ui, requestLeave, onMore = { controlsOpen = true },
                        zoomedIn = model.zoomedIn, onZoomOut = model::showOverview,
                        roomy = toolbarRoomy,
                        onZoomIn = model::zoomIn, onZoomStepOut = model::zoomOut,
                        arranging = model.arranging, onDone = model::finishArranging
                    )
                } else {
                    // Focus mode hides the title and steps, never the way out: back stays where it always is.
                    Row(
                        Modifier.fillMaxWidth().padding(start = Space.md, end = Space.md, top = Space.hud),
                        horizontalArrangement = Arrangement.spacedBy(Space.sm)
                    ) {
                        CircleButton("Back", Glyph.Back, requestLeave, fill = Ink.night, color = Ink.paper, size = Dim.touch)
                        Spacer(Modifier.weight(1f))
                        if (model.arranging) PushButton("Done", model::finishArranging, fillOnCompact = false) else {
                            if (model.zoomedIn) CircleButton("Fit workbench", Glyph.Frame, model::showOverview, fill = Ink.night, color = Ink.paper, size = Dim.touch)
                            CircleButton("Lab options", Glyph.More, { controlsOpen = true }, fill = Ink.night, color = Ink.paper, size = Dim.touch)
                        }
                    }
                }
            }
            RotateHint(
                show = LocalCompact.current && !side && maxHeight > maxWidth && model.coach == null && !ui.completed,
                rotated = side,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = toolbarHeight + Space.sm)
            )
            // The two floating panels are siblings in one layer, so the one last touched can come to the front
            // without either moving. Both live below the top bar, so it always stays reachable.
            if (hasTools) LabTools(
                model, ui, instrument,
                Modifier.padding(top = toolbarHeight).zIndex(if (model.workspace.front == Panel.Readout) 2f else 1f)
            )
            BoxWithConstraints(
                Modifier.fillMaxSize().padding(top = toolbarHeight).zIndex(if (model.workspace.front == Panel.Guide) 2f else 1f)
            ) {
                LabGuideOverlay(
                    model, ui,
                    maxCardWidth = if (side) sideGuide else if (narrow) 440.dp else DESKTOP_GUIDE_WIDTH,
                    maxCardHeight = if (side) (maxHeight - Space.md * 2).coerceAtLeast(120.dp) else guideHeight,
                    // The card's home sits clear of the organiser's home; once moved, it may overlap anything.
                    homeLift = if (hasStorage && homeDock == com.wanadolabs.ui.bench.TrayDock.Bottom) Dim.tray + Space.sm else 0.dp,
                    visible = showGuide
                )
            }
        }
        // An inspection is a focused mode, not a card layered beneath the toolbar. It intentionally
        // dims the app chrome as well as the bench, leaving only the subject and its explanation active.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (model.detailOpen) PartSpotlight(model, safe.calculateEndPadding(androidx.compose.ui.unit.LayoutDirection.Ltr))
        }
        val sessionPrompt = prompt
        when {
            sessionPrompt != null -> LabConfirmation(sessionPrompt, cancel = { prompt = null }) {
                prompt = null
                controlsOpen = false
                when (sessionPrompt) {
                    LabPrompt.Restart -> {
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
        model.coach?.let { CoachOverlay(it, model.coachHasMore, model::advanceCoach, model::skipCoach) }
    }
}

/**
 * A one-time nudge on a phone held upright: the bench has more room sideways. It goes after a few seconds,
 * when tapped, or as soon as the phone is turned, and never comes back. Portrait still works fully.
 */
@Composable
private fun RotateHint(show: Boolean, rotated: Boolean, modifier: Modifier) {
    val prefs = org.koin.compose.koinInject<com.wanadolabs.data.local.PreferencesManager>()
    var pending by remember { mutableStateOf(prefs.getString(ROTATE_HINT_KEY) != "seen") }
    fun done() { pending = false; prefs.putString(ROTATE_HINT_KEY, "seen") }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabTools(vm: LabViewModel, ui: LabUi, instrument: Instrument?, modifier: Modifier = Modifier) {
    FlowRow(
        modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(Space.xs)
    ) {
        // The reading can be dragged anywhere on the bench, out of the way of the part being worked on.
        instrument?.let {
            InstrumentReadout(
                it, ui.facts, ui.goalMet,
                Modifier.bringsToFront { vm.workspace.front = Panel.Readout }
                    .movable(vm.readoutShift, onEnd = vm::panelMoved) { vm.readoutShift = it },
                vm.readoutScale, onScale = vm::scaleReadout.takeIf { vm.arranging }, arranging = vm.arranging
            )
        }
        // These float over the bench, not on a card: full width would cover the circuit.
        ui.recover.forEachIndexed { i, label -> QuietButton(label, { vm.recover(i) }, fillOnCompact = false) }
        if (ui.completed && vm.resultDismissed) WorkshopAction("See results", { vm.resultDismissed = false }, fillOnCompact = false)
    }
}

@Composable
private fun CoachOverlay(prompt: CoachPrompt, hasMore: Boolean, advance: () -> Unit, skip: () -> Unit) {
    LabPanel(prompt.title, close = skip) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md)
        ) {
            Mascot(prompt.pose, 64.dp)
            Txt(prompt.text, Type.body, Ink.ink2, Modifier.weight(1f))
        }
        // A single tip has one button; "Skip" only appears when more tips would follow.
        DialogActions(prompt.action, advance, secondary = if (hasMore) "Skip" else null, onSecondary = skip)
    }
}

/**
 * A part's spotlight, in the style of an annotated photo: the bench dims except for a lit cut-out around
 * the part (which the camera has zoomed to), a dotted leader runs from the part to its description, and the
 * description sits in the free space beside it, or below it on a tall screen. Tap the dim area or the close
 * button to dismiss; the camera stays zoomed until the top bar's zoom-out button is used.
 */
@Composable
private fun BoxWithConstraintsScope.PartSpotlight(vm: LabViewModel, rackEnd: Dp) {
    val text = vm.selectedText ?: return
    var cutaway by remember(text.type) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(text.type) { cutaway = if (text.cutaway.isEmpty()) null else AppModule.content.findImage(text.cutaway) }
    val shown = remember { Animatable(if (Motion.reduced) 1f else 0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(260)) }
    val density = LocalDensity.current
    val beside = vm.spotlightBeside
    val area = with(density) { androidx.compose.ui.geometry.Size((maxWidth - rackEnd).toPx(), maxHeight.toPx()) }

    // The dim with its lit cut-out, and the leader to the card. Redrawn every frame while the camera settles.
    Canvas(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { vm.closeDetail() } }) {
        vm.frame
        val r = vm.selectedScreenRect?.inflate(10.dp.toPx())
        val dim = androidx.compose.ui.graphics.Path().apply {
            fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
            addRect(androidx.compose.ui.geometry.Rect(Offset.Zero, size))
            if (r != null) addRoundRect(androidx.compose.ui.geometry.RoundRect(r, androidx.compose.ui.geometry.CornerRadius(16.dp.toPx())))
        }
        drawPath(dim, Ink.ink.copy(alpha = .58f * shown.value))
        if (r != null) {
            drawRoundRect(Ink.glow.copy(alpha = shown.value), r.topLeft, r.size, androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            val from = if (beside) Offset(r.right, r.center.y) else Offset(r.center.x, r.bottom)
            val to = if (beside) Offset(area.width * .55f, r.center.y.coerceIn(size.height * .2f, size.height * .8f))
                else Offset(r.center.x.coerceIn(size.width * .2f, size.width * .8f), size.height * .46f)
            drawLine(Ink.paper.copy(alpha = .9f * shown.value), from, to, 2.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
            drawCircle(Ink.paper.copy(alpha = shown.value), 4.dp.toPx(), from)
        }
    }

    // The focused part owns the left portion of a wide bench. The explanation begins after a deliberate
    // gap, never on top of the component; a tall view instead keeps the card below the separately framed part.
    val card = if (beside) Modifier.align(Alignment.CenterStart).padding(start = (maxWidth - rackEnd) * .55f, end = Space.md + rackEnd)
        .widthIn(max = 420.dp).heightIn(max = maxHeight - Space.xxl)
        else Modifier.align(Alignment.BottomCenter).padding(start = Space.md, end = Space.md + rackEnd, bottom = Space.md)
        .widthIn(max = 520.dp).heightIn(max = maxHeight * .5f)
    WorkshopCard(card.safeDrawingPadding().fillMaxWidth().graphicsLayer {
        alpha = shown.value; translationY = (1f - shown.value) * 12.dp.toPx()
    }.raisedShadow(RoundedCornerShape(Dim.radiusCard))) {
        // The name and the close cross stay put; only the explanation scrolls, so closing never means scrolling back up.
        Row(
            Modifier.fillMaxWidth().padding(start = Space.card, end = Space.xxs, top = Space.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Txt(text.name, Type.button, Ink.ink, Modifier.weight(1f).semantics { heading() }, maxLines = 2)
            Box(
                Modifier.size(Dim.touch).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Close", onClick = vm::closeDetail)
                    .semantics { contentDescription = "Close" },
                contentAlignment = Alignment.Center
            ) { GlyphIcon(Glyph.Close, 18.dp, Ink.muted) }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = Space.card).height(Border.hairline).background(Ink.line))
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(start = Space.card, end = Space.card, top = Space.sm, bottom = Space.card),
            verticalArrangement = Arrangement.spacedBy(Space.sm)
        ) {
            Txt(text.short, Type.bubble, Ink.ink)
            cutaway?.let { Image(bitmap = it, contentDescription = "Inside a ${text.name}", modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusMd))) }
            Txt(text.long, Type.bubble, Ink.ink2)
        }
    }
}

/**
 * The end of a lab. It says one thing worth keeping (the lab's takeaway), shows the stars, and offers the
 * next step. Everything else (saving, how stars are earned when all three are already won) stays out of
 * the way. On a phone held sideways it lays out in two columns so nothing needs scrolling.
 */
@Composable
private fun ResultSheet(vm: LabViewModel, ui: LabUi, onNext: (() -> Unit)?, onBack: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val still = Motion.reduced
    val amount by animateFloatAsState(if (shown || still) 1f else 0f, tween(if (still) 0 else 215))
    val expanded = LocalExpanded.current
    // The finished build stays in view behind a light veil: the lit LED or the booted PC is the reward, so
    // the result sits at the side on a desktop and at the foot of the screen on a phone, not over the middle.
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = if (expanded) Alignment.CenterEnd else Alignment.BottomCenter) {
        Box(Modifier.matchParentSize().background(Ink.ink.copy(alpha = if (expanded) .12f else .24f)).pointerInput(Unit) { detectTapGestures { } })
        val sideways = maxWidth > maxHeight && maxHeight < 560.dp
        val sheet = Modifier.safeDrawingPadding().padding(Space.lg)
            .widthIn(max = when { sideways -> 760.dp; expanded -> PANEL_WIDTH_EXPANDED; else -> 470.dp }).fillMaxWidth()
            .heightIn(max = maxHeight)
            .graphicsLayer { alpha = amount; translationY = (1f - amount) * 10.dp.toPx() }
            .floatingShadow(RoundedCornerShape(Dim.radiusLg)).clip(RoundedCornerShape(Dim.radiusLg)).background(Ink.paper)
            .verticalScroll(rememberScrollState())
            .padding(if (sideways) Space.lg else Space.xl)

        @Composable
        fun Celebration(compact: Boolean) {
            val art = if (compact) 84.dp else 106.dp
            Box(Modifier.size(width = if (compact) 150.dp else 180.dp, height = if (compact) 92.dp else 114.dp), contentAlignment = Alignment.Center) {
                // A quiet glow gives the earned badge a stage without turning the result into a game splash.
                Box(Modifier.size(art * .9f).clip(RoundedCornerShape(50)).background(Ink.glow.copy(alpha = .20f)))
                WorkshopArt(WorkshopObject.Badge, Modifier.size(art).align(if (vm.puffPuffOn) Alignment.CenterStart else Alignment.Center))
                if (vm.puffPuffOn) Mascot("cheer", art * .83f, Modifier.align(Alignment.BottomEnd), celebrate = true)
            }
        }

        @Composable
        fun Score() {
            Txt(if (ui.stars == 3) "Brilliant build!" else "Lab complete", Type.displayLg, align = TextAlign.Center)
            val xp by animateIntAsState(if (shown || still) ui.stars * 10 else 0, tween(if (still) 0 else 420))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                StarRow(ui.stars, 30.dp, reveal = true)
                Txt("+$xp XP", Type.number.copy(color = Ink.glowDark))
            }
            // Only say how stars are earned when one was missed, and say which one.
            if (ui.stars < 3) Txt(
                if (ui.destroyed > 0) "Finish without breaking a part for the second star."
                else "Use no hints and guess right first time for the third star.",
                Type.caption, Ink.muted, align = TextAlign.Center
            )
        }

        @Composable
        fun Takeaway() {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Dim.radiusMd)).background(Ink.canvasWarm)
                    .border(Border.hairline, Ink.line, RoundedCornerShape(Dim.radiusMd)).padding(Space.md),
                verticalArrangement = Arrangement.spacedBy(Space.xs)
            ) {
                Txt("THE TAKEAWAY", Type.label, Ink.muted)
                Txt(vm.lab.learned, Type.body, Ink.ink2)
            }
        }

        @Composable
        fun Actions() {
            // The usual order: the one primary action full width, the secondary actions sharing a row under it.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                WorkshopAction(if (onNext != null) "Next lab" else "Back to workshop", onNext ?: onBack, Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    QuietButton("Replay", { vm.restart() }, Modifier.weight(1f))
                    QuietButton(if (ui.tidyLeft > 0) "Tidy up" else "Inspect build", { vm.resultDismissed = true }, Modifier.weight(1f))
                }
            }
        }

        if (sideways) {
            Row(sheet, horizontalArrangement = Arrangement.spacedBy(Space.xl), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(.42f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Celebration(compact = true); Score()
                }
                Column(Modifier.weight(.58f), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    Takeaway(); Actions()
                }
            }
        } else {
            Column(sheet, verticalArrangement = Arrangement.spacedBy(Space.md), horizontalAlignment = Alignment.CenterHorizontally) {
                Celebration(compact = false); Score(); Takeaway(); Actions()
            }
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
                WorkshopProgress(done.toFloat() / total, w)
                Txt("${megabytes(done)} of ${megabytes(total)}", Type.caption, Ink.ink2, w, align = TextAlign.Center)
                QuietButton("Cancel", onCancel, w)
            }
            else -> Txt("Getting the lab ready…", Type.body, Ink.ink, w, align = TextAlign.Center)
        }
    }
}
