package com.wanadolabs.ui.screens.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.core.field.ActionKind
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.playContinuityTone
import com.wanadolabs.ui.PlatformBackHandler
import com.wanadolabs.ui.bench.BenchSurface
import com.wanadolabs.ui.bench.BenchView
import com.wanadolabs.ui.components.CircleButton
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.screens.lab.components.CoachOverlay
import com.wanadolabs.ui.screens.lab.components.InstrumentReadout
import com.wanadolabs.ui.screens.lab.components.LabConfirmation
import com.wanadolabs.ui.screens.lab.components.LabGuideOverlay
import com.wanadolabs.ui.screens.lab.components.LabOptions
import com.wanadolabs.ui.screens.lab.components.LabPrompt
import com.wanadolabs.ui.screens.lab.components.LabToolbar
import com.wanadolabs.ui.screens.lab.components.PartSpotlight
import com.wanadolabs.ui.screens.lab.components.PreparingLab
import com.wanadolabs.ui.screens.lab.components.ResultSheet
import com.wanadolabs.ui.screens.lab.components.RotateHint
import com.wanadolabs.ui.screens.lab.components.bringsToFront
import com.wanadolabs.ui.screens.lab.components.movable
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Width of the guide panel on a wide screen; the bench keeps this strip clear. */
private val DESKTOP_GUIDE_WIDTH = 380.dp

@Composable
fun LabScreen(
    labId: String,
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
    viewModel: LabViewModel = koinViewModel(key = labId) { parametersOf(labId) },
) {
    // The bench is dark, so the clock and battery icons above it are drawn light.
    com.wanadolabs.ui.LightSystemBarIcons()
    when (val state = viewModel.uiState.collectAsStateWithLifecycle().value) {
        is LabUiState.Ready ->
            LabBench(state.session, state.next, viewModel::image, onBack, onOpenLab)
        else -> {
            PlatformBackHandler(true, onBack)
            Box(Modifier.fillMaxSize()) {
                BenchSurface(Modifier.matchParentSize())
                val loading = state as? LabUiState.Loading
                PreparingLab(
                    (state as? LabUiState.Failed)?.message.orEmpty(),
                    loading?.done ?: 0L,
                    loading?.total ?: 0L,
                    onCancel = onBack,
                    onRetry = viewModel::retry,
                )
            }
        }
    }
}

/** The lab on the bench, once it has loaded. */
@Composable
private fun LabBench(
    model: LabSession,
    next: com.wanadolabs.data.model.LabInfo?,
    loadImage: suspend (String) -> ImageBitmap?,
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
) {
    LaunchedEffect(model) {
        var last = 0L
        while (true) withFrameNanos { t ->
            if (last != 0L) model.tick(((t - last) / 1_000_000_000f).coerceAtMost(0.05f))
            last = t
        }
    }
    val ui = model.ui
    val instrument = model.lab.instrument?.takeUnless { it.type == "multimeter" }
    val meter = model.runner.scene.parts.firstOrNull { it.type == "meter" && !it.inTray }
    val continuity = meter != null && ui.facts["${meter.id}.beep"] == true
    LaunchedEffect(meter?.id, continuity) { if (continuity) playContinuityTone() }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(model, ui.completed) {
        if (ui.completed && model.hapticsOn)
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    LaunchedEffect(model, model.warningFeedback) {
        if (model.warningFeedback > 0 && model.hapticsOn)
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
    }
    var controlsOpen by remember(model) { mutableStateOf(false) }
    var focusWorkshop by remember(model) { mutableStateOf(false) }
    var prompt by remember(model) { mutableStateOf<LabPrompt?>(null) }
    // Only ask before leaving when there is something to lose.
    val requestLeave = {
        if (ui.completed || !model.touched) onBack() else prompt = LabPrompt.Leave
    }
    // Always enabled: App's handler stands aside for labs, so anything this one ignores falls
    // through to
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

    val meterAccess =
        if (meter == null) Modifier
        else
            Modifier.semantics {
                val mode = ui.facts["${meter.id}.mode"]
                val value = ui.facts["${meter.id}.text"]
                val reading =
                    when (value) {
                        "FUSE" -> "Current input fuse blown"
                        "PWR" -> "Disconnect circuit power before checking continuity"
                        "OVER" -> "Current overload"
                        else ->
                            when (mode) {
                                "V" -> "$value volts DC"
                                "mA" -> "$value milliamps DC"
                                "CONT" ->
                                    if (continuity) "Continuity detected, $value ohms"
                                    else "No continuity"
                                else -> "Off"
                            }
                    }
                contentDescription = "Workbench. Multimeter, $reading"
                customActions =
                    listOf(
                        CustomAccessibilityAction("Change multimeter mode") {
                            model.act(meter.id, ActionKind.TOGGLE)
                            if (model.hapticsOn)
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            true
                        }
                    )
            }
    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    // What the camera frames around: the top bar (with room for the reading under it) and the
    // guide's home.
    // None of it depends on where the learner has moved a panel, so moving one never moves the
    // equipment.
    var topReserved by remember(model) { mutableStateOf(0.dp) }
    var guideBottomReserved by remember(model) { mutableStateOf(0.dp) }
    var sideGuideWidth by remember(model) { mutableStateOf(0.dp) }
    var toolbarHeight by remember(model) { mutableStateOf(0.dp) }
    /**
     * Where the top bar and its tools end on screen: the result's veil starts below, so back and ⋯
     * still work.
     */
    var chromeBottom by remember(model) { mutableStateOf(0.dp) }
    val hasTools =
        instrument != null || ui.recover.isNotEmpty() || ui.completed && model.resultDismissed

    Box(Modifier.fillMaxSize()) {
        BenchSurface(Modifier.matchParentSize())
        // The bench takes the whole screen, edge to edge, so parts can be carried anywhere on the
        // table,
        // including under the notch and the home indicator. It frames its work inside the clear
        // area.
        BenchView(
            model,
            meterAccess,
            guideBottomReserved = guideBottomReserved,
            sideGuideWidth = sideGuideWidth,
            safe = safe,
            topReserved = topReserved,
        )
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val narrow = maxWidth < 680.dp
            val toolbarRoomy = maxWidth >= 560.dp
            val side = com.wanadolabs.ui.bench.trayOnSide(maxWidth, maxHeight)
            val hasStorage = com.wanadolabs.ui.bench.hasPartsStorage(model)
            val homeDock = com.wanadolabs.ui.bench.trayDockFor(maxWidth, maxHeight)
            val sideGuide = minOf(280.dp, maxWidth * .34f)
            // Each shape of screen keeps its own arrangement; turning the phone brings back the one
            // made for it.
            val shape = workspaceShape(maxWidth, maxHeight)
            SideEffect { model.workspace.use(shape, density.density) }
            // A question needs room for its answers and the explanation that follows; a desktop has
            // the room.
            val share = (if (narrow) .37f else .62f) + (if (ui.options.isNotEmpty()) .10f else 0f)
            val guideHeight =
                ((maxHeight -
                        (if (hasStorage && homeDock == com.wanadolabs.ui.bench.TrayDock.Bottom)
                            Dim.tray
                        else 0.dp) -
                        96.dp) * share)
                    .coerceAtLeast(82.dp)
            val showGuide =
                !model.detailOpen &&
                    ui.text.isNotBlank() &&
                    !(ui.completed && !model.resultDismissed)
            // The reading is given a fixed strip under the top bar when the camera frames the
            // bench, whether it is
            // collapsed, expanded or moved: expanding it never rescales the experiment.
            val readoutReserve = if (hasTools) Dim.touch + Space.sm * 2 else 0.dp
            SideEffect {
                val openGuide = showGuide && !model.guideTucked
                guideBottomReserved =
                    if (!side && narrow && openGuide) guideHeight + Space.md else 0.dp
                sideGuideWidth =
                    if (openGuide && side) sideGuide + Space.md * 2
                    else if (openGuide && !narrow) DESKTOP_GUIDE_WIDTH + Space.md * 2 else 0.dp
            }
            Column(
                Modifier.onGloballyPositioned { c ->
                    toolbarHeight = with(density) { c.size.height.toDp() }
                    chromeBottom = with(density) { (c.positionInRoot().y + c.size.height).toDp() }
                    topReserved =
                        with(density) { (c.positionInRoot().y + c.size.height).toDp() } +
                            readoutReserve
                }
            ) {
                if (!focusWorkshop) {
                    LabToolbar(
                        model.lab.title,
                        ui,
                        requestLeave,
                        onMore = { controlsOpen = true },
                        zoomedIn = model.zoomedIn,
                        onZoomOut = model::showOverview,
                        roomy = toolbarRoomy,
                        onZoomIn = model::zoomIn,
                        onZoomStepOut = model::zoomOut,
                        arranging = model.arranging,
                        onDone = model::finishArranging,
                    )
                } else {
                    // Focus mode hides the title and steps, never the way out: back stays where it
                    // always is.
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(start = Space.md, end = Space.md, top = Space.hud),
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        CircleButton(
                            "Back",
                            Glyph.Back,
                            requestLeave,
                            fill = Ink.night,
                            color = Ink.paper,
                            size = Dim.touch,
                        )
                        Spacer(Modifier.weight(1f))
                        if (model.arranging)
                            PushButton("Done", model::finishArranging, fillOnCompact = false)
                        else {
                            if (model.zoomedIn)
                                CircleButton(
                                    "Fit workbench",
                                    Glyph.Frame,
                                    model::showOverview,
                                    fill = Ink.night,
                                    color = Ink.paper,
                                    size = Dim.touch,
                                )
                            CircleButton(
                                "Lab options",
                                Glyph.More,
                                { controlsOpen = true },
                                fill = Ink.night,
                                color = Ink.paper,
                                size = Dim.touch,
                            )
                        }
                    }
                }
            }
            RotateHint(
                show =
                    LocalCompact.current &&
                        !side &&
                        maxHeight > maxWidth &&
                        model.coach == null &&
                        !ui.completed,
                rotated = side,
                modifier =
                    Modifier.align(Alignment.TopCenter).padding(top = toolbarHeight + Space.sm),
            )
            // The two floating panels are siblings in one layer, so the one last touched can come
            // to the front
            // without either moving. Both live below the top bar, so it always stays reachable.
            if (hasTools)
                LabTools(
                    model,
                    ui,
                    instrument,
                    Modifier.padding(top = toolbarHeight)
                        .zIndex(if (model.workspace.front == Panel.Readout) 2f else 1f),
                )
            BoxWithConstraints(
                Modifier.fillMaxSize()
                    .padding(top = toolbarHeight)
                    .zIndex(if (model.workspace.front == Panel.Guide) 2f else 1f)
            ) {
                LabGuideOverlay(
                    model,
                    ui,
                    maxCardWidth =
                        if (side) sideGuide else if (narrow) 440.dp else DESKTOP_GUIDE_WIDTH,
                    maxCardHeight =
                        if (side) (maxHeight - Space.md * 2).coerceAtLeast(120.dp) else guideHeight,
                    // The card's home sits clear of the organiser's home; once moved, it may
                    // overlap anything.
                    homeLift =
                        if (hasStorage && homeDock == com.wanadolabs.ui.bench.TrayDock.Bottom)
                            Dim.tray + Space.sm
                        else 0.dp,
                    visible = showGuide,
                )
            }
        }
        // An inspection is a focused mode, not a card layered beneath the toolbar. It intentionally
        // dims the app chrome as well as the bench, leaving only the subject and its explanation
        // active.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            if (model.detailOpen)
                PartSpotlight(
                    model,
                    safe.calculateEndPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                    loadImage,
                )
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
            ResultSheet(
                model,
                ui,
                next?.let { { onOpenLab(it.id) } },
                onBack,
                veilTop = chromeBottom,
            )
        }
        val sessionPrompt = prompt
        when {
            sessionPrompt != null ->
                LabConfirmation(sessionPrompt, cancel = { prompt = null }) {
                    prompt = null
                    controlsOpen = false
                    when (sessionPrompt) {
                        LabPrompt.Restart -> {
                            model.restart()
                        }
                        LabPrompt.Leave -> onBack()
                    }
                }
            controlsOpen ->
                LabOptions(
                    model,
                    focusWorkshop,
                    { focusWorkshop = it },
                    close = { controlsOpen = false },
                ) {
                    if (it == LabPrompt.Leave) requestLeave() else prompt = it
                }
        }
        model.coach?.let {
            CoachOverlay(it, model.coachHasMore, model::advanceCoach, model::skipCoach)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabTools(
    vm: LabSession,
    ui: LabUi,
    instrument: Instrument?,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier.fillMaxWidth().padding(horizontal = Space.md, vertical = Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        // The reading can be dragged anywhere on the bench, out of the way of the part being worked
        // on.
        instrument?.let {
            InstrumentReadout(
                it,
                ui.facts,
                ui.goalMet,
                Modifier.bringsToFront { vm.workspace.front = Panel.Readout }
                    .movable(vm.readoutShift, onEnd = vm::panelMoved) { vm.readoutShift = it },
                vm.readoutScale,
                onScale = vm::scaleReadout.takeIf { vm.arranging },
                arranging = vm.arranging,
            )
        }
        // These float over the bench, not on a card: full width would cover the circuit.
        ui.recover.forEachIndexed { i, label ->
            QuietButton(label, { vm.recover(i) }, fillOnCompact = false)
        }
        if (ui.completed && vm.resultDismissed)
            WorkshopAction("See results", { vm.resultDismissed = false }, fillOnCompact = false)
    }
}
