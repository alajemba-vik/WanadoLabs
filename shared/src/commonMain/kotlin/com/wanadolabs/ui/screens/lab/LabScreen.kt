package com.wanadolabs.ui.screens.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.playContinuityTone
import com.wanadolabs.ui.LightSystemBarIcons
import com.wanadolabs.ui.PlatformBackHandler
import com.wanadolabs.ui.bench.BenchSurface
import com.wanadolabs.ui.bench.BenchView
import com.wanadolabs.ui.bench.hasPartsStorage
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.screens.lab.components.FocusToolbar
import com.wanadolabs.ui.screens.lab.components.InstrumentReadout
import com.wanadolabs.ui.screens.lab.components.InstrumentType
import com.wanadolabs.ui.screens.lab.components.LabGuideOverlay
import com.wanadolabs.ui.screens.lab.components.LabPrompt
import com.wanadolabs.ui.screens.lab.components.LabToolbar
import com.wanadolabs.ui.screens.lab.components.PreparingLab
import com.wanadolabs.ui.screens.lab.components.RotateHint
import com.wanadolabs.ui.screens.lab.components.bringsToFront
import com.wanadolabs.ui.screens.lab.components.movable
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Space
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.labscreen_see_results
import wanadolabs.shared.generated.resources.readout_put_back

@Composable
fun LabScreen(
    labId: String,
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
    viewModel: LabViewModel = koinViewModel(key = labId) { parametersOf(labId) },
) {
    // The bench is dark, so the clock and battery icons above it are drawn light.
    LightSystemBarIcons()
    when (val state = viewModel.uiState.collectAsStateWithLifecycle().value) {
        is LabUiState.Ready ->
            LabBench(state.session, state.next, viewModel::image, onBack, onOpenLab)
        else -> {
            PlatformBackHandler(true, onBack)
            Box(Modifier.fillMaxSize()) {
                BenchSurface(Modifier.matchParentSize())
                val loading = state as? LabUiState.Loading
                val failed = state as? LabUiState.Failed
                PreparingLab(
                    failed
                        ?.let { it.reason?.let { r -> stringResource(r, it.detail) } ?: it.detail }
                        .orEmpty(),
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
    next: LabInfo?,
    loadImage: suspend (String) -> ImageBitmap?,
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
) {
    LaunchedEffect(model) {
        var last = 0L
        while (true) withFrameNanos { t ->
            if (last != 0L)
                model.tick(((t - last) / NANOS_PER_SECOND).coerceAtMost(MAX_FRAME_SECONDS))
            last = t
        }
    }
    val ui = model.ui
    val instrument = model.lab.instrument?.takeUnless { it.type == InstrumentType.MULTIMETER }
    val meter = model.runner.scene.parts.firstOrNull { it.type == METER_TYPE && !it.inTray }
    val continuity = meter != null && ui.facts[meter.meterFact("beep")] == true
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
    val layers = remember(model) { LabLayers() }
    // Only ask before leaving when there is something to lose.
    val requestLeave = {
        if (ui.completed || !model.touched) onBack() else layers.prompt = LabPrompt.Leave
    }
    // Always enabled: App's handler stands aside for labs, so anything this one ignores falls
    // through to the system and closes the app. Back peels off the topmost layer first.
    PlatformBackHandler(enabled = true) {
        when {
            model.coach != null -> model.skipCoach()
            layers.prompt != null -> layers.prompt = null
            layers.optionsOpen -> layers.optionsOpen = false
            model.detailOpen -> model.closeDetail()
            else -> requestLeave()
        }
    }

    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    // What the camera frames around: the top bar (with room for the reading under it) and the
    // guide's home.
    var topReserved by remember(model) { mutableStateOf(0.dp) }
    var guideBottomReserved by remember(model) { mutableStateOf(0.dp) }
    var sideGuideWidth by remember(model) { mutableStateOf(0.dp) }
    var toolbarHeight by remember(model) { mutableStateOf(0.dp) }
    // Where the top bar and its tools end on screen: the result's veil starts below, so back and
    // the options still work.
    var chromeBottom by remember(model) { mutableStateOf(0.dp) }
    val hasTools =
        instrument != null || ui.recover.isNotEmpty() || ui.completed && model.resultDismissed

    Box(Modifier.fillMaxSize()) {
        BenchSurface(Modifier.matchParentSize())
        // The bench takes the whole screen, edge to edge, so parts can be carried anywhere on the
        // table, including under the notch and the home indicator. It frames its work inside the
        // clear area.
        BenchView(
            model,
            Modifier.meterAccess(model, meter, ui.facts, continuity),
            guideBottomReserved = guideBottomReserved,
            sideGuideWidth = sideGuideWidth,
            safe = safe,
            topReserved = topReserved,
        )
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val layout =
                LabLayout(maxWidth, maxHeight, ui.options.isNotEmpty(), hasPartsStorage(model))
            // Each shape of screen keeps its own arrangement; turning the phone brings back the
            // one made for it.
            val shape = workspaceShape(maxWidth, maxHeight)
            SideEffect { model.workspace.use(shape, density.density) }
            val showGuide =
                !model.detailOpen &&
                    ui.text.isNotBlank() &&
                    !(ui.completed && !model.resultDismissed)
            // The reading is given a fixed strip under the top bar when the camera frames the
            // bench, whether it is collapsed, expanded or moved: expanding it never rescales the
            // experiment.
            val readoutReserve = if (hasTools) Dim.touch + Space.sm * 2 else 0.dp
            SideEffect {
                val guideOpen = showGuide && !model.guideTucked
                guideBottomReserved = layout.guideBottomReserved(guideOpen)
                sideGuideWidth = layout.sideGuideWidth(guideOpen)
            }
            Column(
                Modifier.onGloballyPositioned { c ->
                    toolbarHeight = with(density) { c.size.height.toDp() }
                    chromeBottom = with(density) { (c.positionInRoot().y + c.size.height).toDp() }
                    topReserved = chromeBottom + readoutReserve
                }
            ) {
                if (layers.focusMode)
                    FocusToolbar(model, requestLeave) { layers.optionsOpen = true }
                else
                    LabToolbar(model, ui, layout.toolbarRoomy, requestLeave) {
                        layers.optionsOpen = true
                    }
            }
            RotateHint(
                show =
                    LocalCompact.current &&
                        !layout.side &&
                        maxHeight > maxWidth &&
                        model.coach == null &&
                        !ui.completed,
                rotated = layout.side,
                modifier =
                    Modifier.align(Alignment.TopCenter).padding(top = toolbarHeight + Space.sm),
            )
            // The two floating panels are siblings in one layer, so the one last touched can come
            // to the front without either moving. Both live below the top bar, so it always stays
            // reachable.
            if (hasTools)
                LabTools(
                    model,
                    ui,
                    instrument,
                    Modifier.padding(top = toolbarHeight).zIndex(zFor(model, Panel.Readout)),
                )
            BoxWithConstraints(
                Modifier.fillMaxSize().padding(top = toolbarHeight).zIndex(zFor(model, Panel.Guide))
            ) {
                LabGuideOverlay(
                    model,
                    ui,
                    maxCardWidth = layout.maxCardWidth,
                    maxCardHeight = layout.maxCardHeight,
                    homeLift = layout.homeLift,
                    visible = showGuide,
                )
            }
        }
        LabOverlays(
            model,
            ui,
            layers,
            next,
            loadImage,
            chromeBottom,
            onBack,
            onOpenLab,
            requestLeave,
        )
    }
}

/** The panel the learner touched last is drawn above the other. */
private fun zFor(model: LabSession, panel: Panel): Float =
    if (model.workspace.front == panel) 2f else 1f

/** The tools under the top bar: the reading, ways to recover a broken build, and the result. */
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
        // The reading can be dragged anywhere on the bench, out of the way of the part being
        // worked on.
        instrument?.let {
            InstrumentReadout(
                it,
                ui.facts,
                ui.completed,
                Modifier.bringsToFront { vm.workspace.front = Panel.Readout }
                    .movable(
                        vm.readoutShift,
                        stringResource(Res.string.readout_put_back),
                        onEnd = vm::panelMoved,
                    ) {
                        vm.readoutShift = it
                    },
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
            WorkshopAction(
                stringResource(Res.string.labscreen_see_results),
                vm::showResult,
                fillOnCompact = false,
            )
    }
}

private const val NANOS_PER_SECOND = 1_000_000_000f
/** A frame longer than this (the app was in the background) moves the lab on by this much only. */
private const val MAX_FRAME_SECONDS = 0.05f
