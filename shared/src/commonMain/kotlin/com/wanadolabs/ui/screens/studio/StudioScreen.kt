package com.wanadolabs.ui.screens.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.wanadolabs.AppConfig
import com.wanadolabs.data.model.userLabId
import com.wanadolabs.ui.components.DialogActions
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.SegmentedSwitch
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopDialog
import com.wanadolabs.ui.components.WorkshopFixedPage
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.screens.studio.components.StudioConversation
import com.wanadolabs.ui.screens.studio.components.StudioDrawer
import com.wanadolabs.ui.screens.studio.components.StudioMyLabs
import com.wanadolabs.ui.screens.studio.components.StudioPreview
import com.wanadolabs.ui.screens.studio.components.StudioPublishActions
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.sidebar_studio
import wanadolabs.shared.generated.resources.studio_discard
import wanadolabs.shared.generated.resources.studio_discard_body
import wanadolabs.shared.generated.resources.studio_discard_title
import wanadolabs.shared.generated.resources.studio_keep_working
import wanadolabs.shared.generated.resources.studio_new_lab
import wanadolabs.shared.generated.resources.tile_my_labs

/**
 * Lab Studio, on every platform: describe a lab, your own AI writes it, the app checks it can be
 * completed, you try it on the bench, refine it by chatting, give it your own title, description
 * and picture, and save it to your account.
 *
 * Two views, the conversation and the lab preview: on a phone held upright one at a time, chosen by
 * tabs; anywhere wider side by side, each scrolling on its own (see [StudioFit]). Each new lab
 * shows itself in the preview. My labs opens in a drawer from the header. Starting a new lab or
 * opening a saved one asks first when it would throw away unsaved work, and leaving Studio (its
 * back button, or the sidebar through [leaveGuard]) asks first while the lab is unsaved.
 */
@Composable
fun StudioScreen(
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
    initialSavedId: String? = null,
    onOpenCommunity: (String) -> Unit = {},
    leaveGuard: StudioLeaveGuard? = null,
    viewModel: StudioViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = viewModel.session
    val screen = rememberStudioScreenState(session)
    val focus = LocalFocusManager.current
    val locked = !session.idle || state.deleting || viewModel.publishing.busy
    DisposableEffect(leaveGuard, screen) {
        leaveGuard?.ask = screen::leave
        onDispose { leaveGuard?.ask = null }
    }
    val leave = { screen.leave(onBack) }
    // The system Back (a phone's gesture or button) asks the same way while the lab is unsaved.
    NavigationBackHandler(
        rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = session.unsaved,
        onBackCompleted = leave,
    )
    var offeredInitial by rememberSaveable(initialSavedId) { mutableStateOf(false) }
    LaunchedEffect(initialSavedId, state.myLabs.labs, state.labsChecked, locked) {
        if (!offeredInitial && initialSavedId != null && !locked) {
            val saved = state.myLabs.labs.firstOrNull { it.id == initialSavedId }
            if (saved != null) {
                offeredInitial = true
                if (initialSavedId != session.savedId)
                    screen.openSaved(saved, locked, viewModel::open)
            } else if (state.labsChecked) {
                // Deleted since it was asked for, perhaps on another device: My labs says so,
                // rather than Studio opening empty without a word.
                offeredInitial = true
                viewModel.savedLabMissing()
                screen.drawerOpen = true
            }
        }
    }
    val startNew = {
        screen.replaceDraft(locked) {
            session.startOver()
            screen.drawerOpen = false
        }
    }
    // Nothing to start over from on a fresh page, and nothing to start while Studio is busy.
    val canStartOver = !locked && (session.lab != null || session.messages.isNotEmpty())
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fit = studioFit(maxWidth, maxHeight)
        WorkshopFixedPage(
            header = {
                WorkshopHeader(stringResource(Res.string.sidebar_studio), leave) {
                    if (canStartOver && fit.newLabInHeader)
                        LinkButton(
                            stringResource(Res.string.studio_new_lab),
                            startNew,
                            style = Type.captionStrong,
                        )
                    if (AppConfig.accountsEnabled)
                        LinkButton(
                            stringResource(Res.string.tile_my_labs),
                            { screen.drawerOpen = true },
                            style = Type.captionStrong,
                        )
                }
            }
        ) {
            StudioPanes(fit, screen, session.lab != null) { pane, modifier ->
                when (pane) {
                    StudioView.Conversation ->
                        StudioConversation(
                            session,
                            state.workshops,
                            fit,
                            locked,
                            newLabHere = canStartOver && !fit.newLabInHeader,
                            onNew = startNew,
                            onExample = {
                                focus.clearFocus()
                                screen.replaceDraft(locked) { viewModel.playExample() }
                            },
                            onSend = {
                                focus.clearFocus()
                                viewModel.send()
                            },
                            onPreview = { screen.show(StudioView.Preview) },
                            modifier = modifier,
                        )
                    StudioView.Preview ->
                        StudioPreview(
                            session,
                            state.myLabs.signedIn,
                            fit,
                            locked,
                            onTry = { onOpenLab(userLabId(StudioSession.DRAFT_ID)) },
                            onSave = { viewModel.save() },
                            onSignIn = onOpenAccount,
                            onRefine = { screen.show(StudioView.Conversation) },
                            onDraw = { viewModel.drawPicture() },
                            publishing = {
                                StudioPublishActions(
                                    viewModel,
                                    state.myLabs.signedIn,
                                    locked,
                                    onOpenCommunity,
                                )
                            },
                            modifier = modifier,
                        )
                }
            }
        }
    }
    if (screen.drawerOpen)
        MyLabsDrawer(viewModel, state, screen, locked, startNew, onOpenLab, onOpenAccount)
    if (screen.afterDiscard != null)
        DiscardDialog(onKeep = screen::keepWorking, onDiscard = { screen.discard(locked) })
    if (screen.afterLeave != null)
        LeaveDialog(onStay = screen::stay, onLeave = screen::confirmLeave)
}

/**
 * The conversation and the preview, as [pane] draws them: side by side where [StudioFit.split],
 * otherwise one at a time under the tabs that switch between them.
 */
@Composable
private fun StudioPanes(
    fit: StudioFit,
    screen: StudioScreenState,
    hasLab: Boolean,
    pane: @Composable (StudioView, Modifier) -> Unit,
) {
    if (fit.split && !hasLab)
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            pane(StudioView.Conversation, Modifier.widthIn(max = 680.dp).fillMaxSize())
        }
    else if (fit.split)
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            pane(StudioView.Conversation, Modifier.weight(CONVERSATION_SHARE).fillMaxHeight())
            pane(StudioView.Preview, Modifier.weight(PREVIEW_SHARE).fillMaxHeight())
        }
    else
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            SegmentedSwitch(
                StudioView.entries,
                screen.view,
                { stringResource(it.label) },
                screen::show,
                Modifier.fillMaxWidth(),
            )
            Box(Modifier.weight(1f).fillMaxWidth()) { pane(screen.view, Modifier.fillMaxSize()) }
        }
}

/** Side by side, the preview gets a little more of the width than the conversation. */
private const val CONVERSATION_SHARE = 0.9f
private const val PREVIEW_SHARE = 1.1f

/** My labs in its drawer, under the button that starts a new lab. */
@Composable
private fun MyLabsDrawer(
    viewModel: StudioViewModel,
    state: StudioUiState,
    screen: StudioScreenState,
    locked: Boolean,
    startNew: () -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
) {
    // Each opening reads the statuses again, so a lab just shared or reviewed shows it.
    LaunchedEffect(Unit) { viewModel.loadStatuses() }
    StudioDrawer(stringResource(Res.string.tile_my_labs), { screen.drawerOpen = false }) {
        PushButton(
            stringResource(Res.string.studio_new_lab),
            startNew,
            Modifier.fillMaxWidth(),
            enabled = !locked,
        )
        StudioMyLabs(
            viewModel.session,
            state.myLabs,
            state.statuses,
            state.workshops,
            state.myLabsProblem,
            locked,
            onOpen = { saved -> screen.openSaved(saved, locked, viewModel::open) },
            onPlay = { id ->
                screen.drawerOpen = false
                onOpenLab(id)
            },
            onDelete = viewModel::delete,
            onOpenAccount = {
                screen.drawerOpen = false
                onOpenAccount()
            },
        )
    }
}

/** Asks before unsaved work is thrown away. Discarding can't be undone. */
@Composable
private fun DiscardDialog(onKeep: () -> Unit, onDiscard: () -> Unit) {
    WorkshopDialog(stringResource(Res.string.studio_discard_title), onKeep) {
        Txt(stringResource(Res.string.studio_discard_body), Type.body, Ink.ink2)
        DialogActions(
            primary = stringResource(Res.string.studio_discard),
            onPrimary = onDiscard,
            secondary = stringResource(Res.string.studio_keep_working),
            onSecondary = onKeep,
            destructive = true,
        )
    }
}
