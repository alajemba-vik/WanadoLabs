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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.wanadolabs.core.lab.Instrument
import com.wanadolabs.ui.LightSystemBarIcons
import com.wanadolabs.ui.bench.BenchSurface
import com.wanadolabs.ui.bench.BenchView
import com.wanadolabs.ui.bench.hasPartsStorage
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.mascot.LocalPuffGazeTarget
import com.wanadolabs.ui.playContinuityTone
import com.wanadolabs.ui.screens.lab.components.FocusToolbar
import com.wanadolabs.ui.screens.lab.components.InstrumentKind
import com.wanadolabs.ui.screens.lab.components.InstrumentReadout
import com.wanadolabs.ui.screens.lab.components.LabGuideOverlay
import com.wanadolabs.ui.screens.lab.components.LabPrompt
import com.wanadolabs.ui.screens.lab.components.LabToolbar
import com.wanadolabs.ui.screens.lab.components.OutdatedLab
import com.wanadolabs.ui.screens.lab.components.PreparingLab
import com.wanadolabs.ui.screens.lab.components.RotateHint
import com.wanadolabs.ui.screens.lab.components.SafetyRail
import com.wanadolabs.ui.screens.lab.components.bringsToFront
import com.wanadolabs.ui.screens.lab.components.cardGrows
import com.wanadolabs.ui.screens.lab.components.kind
import com.wanadolabs.ui.screens.lab.components.movable
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Space
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.labscreen_see_results
import wanadolabs.shared.generated.resources.readout_put_back

/**
 * A lab on the bench: one from a workshop, a learner's own, or one played for Community, a
 * challenge, a league round or a moderator's review ([request]). [onNextInSequence] opens the next
 * lab of a challenge or round; [onOpenWorkshop] opens a workshop's page by its id, and
 * [onOpenSafetyLab] opens a safety lab on top of this one, to come back to.
 */
@Composable
fun LabScreen(
    request: LabRequest,
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
    onGoHome: () -> Unit,
    onOpenWorkshop: (String) -> Unit,
    onNextInSequence: () -> Unit = {},
    onOpenSafetyLab: (String) -> Unit = {},
    onEditInStudio: (String) -> Unit = {},
    viewModel: LabViewModel = koinViewModel(key = request.toString()) { parametersOf(request) },
) {
    // The bench is dark, so the clock and battery icons above it are drawn light.
    LightSystemBarIcons()
    // Back from the safety lab, the offer goes once it is done.
    LaunchedEffect(viewModel) { viewModel.checkSafetyOffer() }
    val safetyOffer by viewModel.safetyOffer.collectAsStateWithLifecycle()
    when (val state = viewModel.uiState.collectAsStateWithLifecycle().value) {
        is LabUiState.Ready ->
            LabBench(
                state.session,
                state.finish,
                viewModel::image,
                onBack,
                safetyOffer?.let { lab -> { onOpenSafetyLab(lab.id) } },
            ) {
                when (val finish = state.finish) {
                    is LabFinish.NextLab -> onOpenLab(finish.lab.id)
                    LabFinish.NextInSequence -> onNextInSequence()
                    LabFinish.Home -> onGoHome()
                    // The workshop by name, not whatever page came before the lab.
                    LabFinish.BackToWorkshop -> onOpenWorkshop(state.session.lab.field)
                    LabFinish.BackToLab,
                    LabFinish.BackToStudio,
                    is LabFinish.BackToSocial -> onBack()
                }
            }
        else -> {
            NavigationBackHandler(
                rememberNavigationEventState(NavigationEventInfo.None),
                onBackCompleted = onBack,
            )
            Box(Modifier.fillMaxSize()) {
                BenchSurface(Modifier.matchParentSize())
                val loading = state as? LabUiState.Loading
                val outdated = state as? LabUiState.Outdated
                val unavailable = state as? LabUiState.Unavailable
                val failed = (state as? LabUiState.Failed)?.message ?: unavailable?.message
                if (outdated != null)
                    OutdatedLab(
                        outdated.message.resolve(),
                        onBack,
                        outdated.savedId?.let { id -> { onEditInStudio(id) } },
                    )
                else
                    PreparingLab(
                        failed?.resolve(),
                        loading?.done ?: 0L,
                        loading?.total ?: 0L,
                        onCancel = onBack,
                        onRetry = if (unavailable == null) viewModel::retry else null,
                    )
            }
        }
    }
}

/** The lab on the bench, once it has loaded. */
@Composable
private fun LabBench(
    session: LabSession,
    finish: LabFinish,
    loadImage: suspend (String) -> ImageBitmap?,
    onBack: () -> Unit,
    onTakeSafetyLab: (() -> Unit)?,
    onFinish: () -> Unit,
) {
    RunEveryFrame(session)
    val ui = session.ui
    val instrument = session.lab.instrument?.takeUnless { it.kind == InstrumentKind.MULTIMETER }
    val meter = session.meterOnBench()
    val continuity = meter != null && ui.facts.meterBeeps(meter)
    BenchFeedback(session, ui, meter?.id, continuity)
    val layers = remember(session) { LabLayers() }
    val puffGazeTarget = remember(session) { { session.bench.puffGazeTarget } }
    // Only ask before leaving when there is something to lose.
    val requestLeave = {
        if (ui.completed || !session.touched) onBack() else layers.prompt = LabPrompt.Leave
    }
    // Back (Android's back, iOS's edge swipe, Escape on the web) goes through here before the
    // NavHost, so it never leaves a lab without asking. It peels off the topmost layer first.
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None)) {
        when {
            session.coach != null -> session.dismissCoach()
            layers.prompt != null -> layers.prompt = null
            layers.optionsOpen -> layers.optionsOpen = false
            session.detailOpen -> session.closeDetail()
            else -> requestLeave()
        }
    }

    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val room = remember(session) { BenchRoom() }
    val hasTools = instrument != null || ui.recoverButtons.isNotEmpty() || session.resultClosed

    Box(Modifier.fillMaxSize()) {
        BenchSurface(Modifier.matchParentSize())
        // The bench takes the whole screen, edge to edge, so parts can be carried anywhere on the
        // table, including under the notch and the home indicator. It frames its work inside the
        // clear area.
        BenchView(
            session,
            Modifier.meterAccess(session, meter, ui.facts, continuity),
            guideBottomReserved = room.guideBottomReserved,
            sideGuideWidth = room.sideGuideWidth,
            safe = safe,
            topReserved = room.topReserved,
        )
        CompositionLocalProvider(LocalPuffGazeTarget provides puffGazeTarget) {
            LabChrome(
                session,
                ui,
                layers,
                room,
                instrument,
                hasTools,
                requestLeave,
                onTakeSafetyLab,
            )
            LabOverlays(
                session,
                ui,
                layers,
                finish,
                loadImage,
                room.chromeBottom,
                onBack,
                onFinish,
            )
        }
    }
}

/**
 * How much of the screen the lab's chrome takes, which the bench's camera frames around: the top
 * bar (with room for the reading under it) and the guide's home.
 */
private class BenchRoom {
    var topReserved by mutableStateOf(0.dp)
    var guideBottomReserved by mutableStateOf(0.dp)
    var sideGuideWidth by mutableStateOf(0.dp)
    var toolbarHeight by mutableStateOf(0.dp)
    /**
     * Where the top bar and its tools end on screen: the result's veil starts below, so back and
     * the options still work.
     */
    var chromeBottom by mutableStateOf(0.dp)
    /** How tall the reading is folded to one row, at its standard size. */
    var readoutFolded by mutableStateOf(0.dp)
    /** The guide card's height as it is drawn, and as it was once it stopped changing. */
    var guideCardHeight by mutableStateOf(0.dp)
    var guideCardSettled by mutableStateOf(0.dp)
}

/** Advances the lab by the time since the last frame, every frame. */
@Composable
private fun RunEveryFrame(session: LabSession) {
    LaunchedEffect(session) {
        var last: Long? = null
        while (true) withFrameNanos { now ->
            last?.let { session.tick(minOf((now - it).nanoseconds, MAX_FRAME)) }
            last = now
        }
    }
}

/**
 * What the learner hears and feels: the multimeter's beep while it finds continuity, a buzz on a
 * short circuit or a burned part, and a confirming tap when the lab is done.
 */
@Composable
private fun BenchFeedback(
    session: LabSession,
    ui: LabUi,
    meterId: String?,
    continuity: Boolean,
) {
    LaunchedEffect(meterId, continuity) { if (continuity) playContinuityTone() }
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(session, ui.completed) {
        if (ui.completed && session.hapticsOn)
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    LaunchedEffect(session, session.warningFeedback) {
        if (session.warningFeedback > 0 && session.hapticsOn)
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
    }
}

/**
 * Everything floating over the bench inside the safe area: the top bar, the turn-your-phone chip,
 * the tools under the bar and the guide. It reports the room it takes to [room].
 */
@Composable
private fun LabChrome(
    session: LabSession,
    ui: LabUi,
    layers: LabLayers,
    room: BenchRoom,
    instrument: Instrument?,
    hasTools: Boolean,
    requestLeave: () -> Unit,
    onTakeSafetyLab: (() -> Unit)?,
) {
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val chrome = if (LocalExpanded.current) Dim.LAB_CHROME_WIDE else 1f
        val layout =
            LabLayout(
                maxWidth,
                maxHeight,
                extraRoom = ui.options.isNotEmpty() || session.hints.open,
                hasStorage = hasPartsStorage(session),
                trayDepth = Dim.tray * chrome,
                fontScale = density.fontScale,
                trayScale = session.trayScale,
                chrome = chrome,
                question = session.cardGrows(ui),
            )
        // Each shape of screen keeps its own arrangement; turning the phone brings back the
        // one made for it.
        val shape = workspaceShape(maxWidth, maxHeight)
        SideEffect { session.workspace.use(shape, density.density) }
        val showGuide = !session.detailOpen && !ui.text.isBlank && !session.resultOpen
        // The reading is given a fixed strip under the top bar when the camera frames the
        // bench, whether it is collapsed, expanded or moved: expanding it never rescales the
        // experiment. The strip is as tall as the folded reading, which grows with the system's
        // text size.
        // The camera frames the bench above a question's card once the card settles, not on every
        // frame of its growing, since each new frame snaps the camera.
        LaunchedEffect(room) {
            snapshotFlow { room.guideCardHeight }
                .collectLatest {
                    delay(CARD_SETTLE)
                    room.guideCardSettled = it
                }
        }
        val readoutReserve =
            if (hasTools) maxOf(Dim.touch, room.readoutFolded) + Space.sm * 2 else 0.dp
        SideEffect {
            val guideOpen = showGuide && !session.guideTucked
            room.guideBottomReserved = layout.guideBottomReserved(guideOpen, room.guideCardSettled)
            room.sideGuideWidth = layout.sideGuideWidth(guideOpen)
        }
        Column(
            Modifier.onGloballyPositioned { bar ->
                room.toolbarHeight = with(density) { bar.size.height.toDp() }
                room.chromeBottom =
                    with(density) { (bar.positionInRoot().y + bar.size.height).toDp() }
                room.topReserved = room.chromeBottom + readoutReserve
            }
        ) {
            if (layers.focusMode) FocusToolbar(session, requestLeave) { layers.optionsOpen = true }
            else
                LabToolbar(session, ui, layout.toolbarRoomy, requestLeave) {
                    layers.optionsOpen = true
                }
            ui.power?.let { SafetyRail(session, it, ui.safetyProblem, onTakeSafetyLab) }
        }
        RotateHint(
            show =
                LocalCompact.current &&
                    !layout.sideways &&
                    maxHeight > maxWidth &&
                    session.coach == null &&
                    !ui.completed,
            rotated = layout.sideways,
            modifier =
                Modifier.align(Alignment.TopCenter).padding(top = room.toolbarHeight + Space.sm),
        )
        // The two floating panels are siblings in one layer, so the one last touched can come
        // to the front without either moving. Both live below the top bar, so it always stays
        // reachable.
        if (hasTools)
            LabTools(
                session,
                ui,
                instrument,
                Modifier.padding(top = room.toolbarHeight).zIndex(zFor(session, Panel.Readout)),
                onFoldedHeight = { room.readoutFolded = it },
            )
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .padding(top = room.toolbarHeight)
                .zIndex(zFor(session, Panel.Guide))
        ) {
            LabGuideOverlay(
                session,
                ui,
                maxCardWidth = layout.maxCardWidth,
                maxCardHeight = layout.maxCardHeight,
                homeLift = layout.homeLift,
                visible = showGuide,
                onCardHeight = { room.guideCardHeight = it },
            )
        }
    }
}

/** The panel the learner touched last is drawn above the other. */
private fun zFor(session: LabSession, panel: Panel): Float =
    if (session.workspace.front == panel) 2f else 1f

/** The tools under the top bar: the reading, ways to recover a broken build, and the result. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabTools(
    session: LabSession,
    ui: LabUi,
    instrument: Instrument?,
    modifier: Modifier = Modifier,
    onFoldedHeight: (Dp) -> Unit = {},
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
                Modifier.bringsToFront { session.workspace.front = Panel.Readout }
                    .movable(
                        session.workspace.readoutShift,
                        stringResource(Res.string.readout_put_back),
                        onEnd = session::panelMoved,
                    ) {
                        session.workspace.readoutShift = it
                    },
                session.workspace.readoutScale *
                    (if (LocalExpanded.current) Dim.LAB_CHROME_WIDE else 1f),
                onScale = session.workspace::scaleReadout.takeIf { session.arranging },
                onFoldedHeight = onFoldedHeight,
            )
        }
        // These float over the bench, not on a card: full width would cover the circuit.
        ui.recoverButtons.forEachIndexed { index, label ->
            QuietButton(label, { session.recover(index) }, fillOnCompact = false)
        }
        if (session.resultClosed)
            WorkshopAction(
                stringResource(Res.string.labscreen_see_results),
                session::showResult,
                fillOnCompact = false,
            )
    }
}

/** A frame longer than this (the app was in the background) moves the lab on by this much only. */
private val MAX_FRAME = 50.milliseconds
/** How long the guide card holds one height before the camera frames the bench above it. */
private val CARD_SETTLE = 400.milliseconds
