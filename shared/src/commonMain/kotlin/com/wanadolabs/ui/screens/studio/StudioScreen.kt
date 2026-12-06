package com.wanadolabs.ui.screens.studio

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.AppConfig
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.screens.studio.components.*
import com.wanadolabs.ui.theme.*
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

@Composable
fun StudioScreen(
    onBack: () -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
    viewModel: StudioViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val session = viewModel.session
    val focusManager = LocalFocusManager.current
    var preview by rememberSaveable { mutableStateOf(session.lab != null) }
    var libraryOpen by rememberSaveable { mutableStateOf(false) }
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val locked = session.busy || session.drawing || state.deletingId != null
    val createNew: () -> Unit = {
        session.startOver()
        session.connection.closePanel()
        preview = false
        libraryOpen = false
    }
    fun replaceDraft(action: () -> Unit) {
        if (!locked) {
            if (session.unsaved || session.request.isNotBlank()) {
                libraryOpen = false
                pending = action
            } else action()
        }
    }
    var observedRevision by rememberSaveable { mutableStateOf(session.resultRevision) }
    LaunchedEffect(session.resultRevision, session.busy) {
        if (!session.busy && observedRevision != session.resultRevision) {
            observedRevision = session.resultRevision
            preview = session.lab != null
            if (preview) {
                focusManager.clearFocus()
                libraryOpen = false
            }
        }
    }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Ink.paper)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
    ) {
        val width = maxWidth
        val split = maxWidth >= 620.dp
        val short = maxHeight < 460.dp
        val margin = if (short) Space.md else Space.lg
        Column(
            Modifier.fillMaxSize().padding(horizontal = margin),
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                if (!LocalExpanded.current)
                    CircleButton(
                        stringResource(Res.string.action_back),
                        Glyph.Back,
                        onBack,
                        fill = Ink.surfaceMuted,
                    )
                Txt(
                    stringResource(Res.string.sidebar_studio),
                    Type.title,
                    modifier = Modifier.weight(1f),
                )
                if (!locked && (split || (width >= 360.dp && session.lab != null)))
                    LinkButton(
                        stringResource(Res.string.studio_workspace_new),
                        { replaceDraft(createNew) },
                        style = Type.captionStrong,
                    )
                if (AppConfig.accountsEnabled)
                    LinkButton(
                        stringResource(Res.string.tile_my_labs),
                        { libraryOpen = true },
                        style = Type.captionStrong,
                        trailing = Glyph.ChevronRight,
                    )
            }
            if (!split) {
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(Dim.radiusMd))
                        .background(Ink.surfaceMuted)
                        .padding(Space.xs),
                    horizontalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    StudioTab(
                        stringResource(Res.string.studio_workspace_chat),
                        !preview,
                        { preview = false },
                        Modifier.weight(1f),
                    )
                    StudioTab(
                        stringResource(Res.string.studio_workspace_preview),
                        preview,
                        {
                            focusManager.clearFocus()
                            preview = true
                        },
                        Modifier.weight(1f),
                    )
                }
            }

            val conversation: @Composable (Modifier) -> Unit = { modifier ->
                StudioConversation(
                    session,
                    state.workshops,
                    modifier,
                    short = short,
                    onNew = { replaceDraft(createNew) },
                    onExample = {
                        focusManager.clearFocus()
                        replaceDraft {
                            preview = false
                            viewModel.playExample()
                        }
                    },
                    onSend = {
                        if (!locked) {
                            focusManager.clearFocus()
                            if (session.connection.settings.ready) viewModel.send()
                            else session.connection.setUpThenCreate()
                        }
                    },
                    onPreview = { preview = true },
                    split = split,
                    newInHeader = split || (width >= 360.dp && session.lab != null),
                    inlineComposer = width >= 500.dp && width < 1000.dp,
                    locked = locked,
                )
            }
            val result: @Composable (Modifier) -> Unit = { modifier ->
                StudioResult(
                    session,
                    state.myLabs.signedIn,
                    { viewModel.save() },
                    onOpenLab,
                    onOpenAccount,
                    modifier,
                    onRefine = { preview = false },
                    showRefine = !split,
                    short = short,
                    locked = locked,
                    onDraw = { if (!locked) viewModel.drawPicture() },
                )
            }
            if (split) {
                Row(
                    Modifier.weight(1f).fillMaxWidth().padding(bottom = Space.sm),
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    conversation(Modifier.weight(0.9f).fillMaxHeight())
                    result(Modifier.weight(1.1f).fillMaxHeight())
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = Space.sm)) {
                    if (preview) result(Modifier.fillMaxSize())
                    else conversation(Modifier.fillMaxSize())
                }
            }
        }
        if (libraryOpen)
            StudioLibraryDrawer(
                onClose = { libraryOpen = false },
            ) {
                PushButton(
                    stringResource(Res.string.studio_workspace_new),
                    { replaceDraft(createNew) },
                    Modifier.fillMaxWidth(),
                    enabled = !locked,
                )
                StudioMyLabs(
                    session,
                    state.myLabs,
                    state.workshops,
                    onDelete = { viewModel.delete(it) },
                    onOpenLab = {
                        libraryOpen = false
                        onOpenLab(it)
                    },
                    onOpenAccount = {
                        libraryOpen = false
                        onOpenAccount()
                    },
                    onEdit = { saved: UserLab ->
                        if (saved.id == session.savedId && session.lab != null) {
                            preview = true
                            libraryOpen = false
                        } else
                            replaceDraft {
                                if (session.edit(saved)) {
                                    preview = true
                                    libraryOpen = false
                                } else {
                                    viewModel.reportOpenFailure()
                                    libraryOpen = true
                                }
                            }
                    },
                    locked = locked,
                    deleteMessage = state.deleteMessage,
                )
            }
    }

    if (session.connection.panelOpen)
        WorkshopDialog(
            stringResource(Res.string.studio_ai_setup),
            session.connection::closePanel,
        ) {
            StudioAiSetup(session, onCreate = { viewModel.send() }, inDialog = true)
        }

    pending?.let { action ->
        WorkshopDialog(
            stringResource(Res.string.studio_workspace_discard_title),
            { pending = null },
        ) {
            Txt(stringResource(Res.string.studio_workspace_discard_body), Type.body, Ink.ink2)
            DialogActions(
                stringResource(Res.string.studio_workspace_keep),
                { pending = null },
                stringResource(Res.string.studio_workspace_discard),
                {
                    pending = null
                    if (!locked) action()
                },
            )
        }
    }
}

@Composable
private fun StudioTab(label: String, active: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .heightIn(min = Dim.touch)
            .clip(RoundedCornerShape(Dim.radiusSm))
            .background(if (active) Ink.surface else Ink.surfaceMuted)
            .selectable(selected = active, role = Role.Tab, onClick = onClick)
            .padding(horizontal = Space.sm, vertical = Space.xs),
        contentAlignment = Alignment.Center,
    ) {
        Txt(label, Type.captionStrong, if (active) Ink.brandDark else Ink.muted)
    }
}

@Composable
private fun StudioLibraryDrawer(onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val progress = remember { Animatable(if (Motion.reduced) 1f else 0f) }
        val scope = rememberCoroutineScope()
        var closing by remember { mutableStateOf(false) }
        val dismiss: () -> Unit = {
            if (!closing) {
                closing = true
                scope.launch {
                    progress.animateTo(0f, Motion.tween(180.milliseconds))
                    onClose()
                }
            }
        }
        LaunchedEffect(Unit) { progress.animateTo(1f, Motion.tween(240.milliseconds)) }
        val closeLabel = stringResource(Res.string.action_close)
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier.matchParentSize()
                    .background(Ink.ink.copy(alpha = 0.26f * progress.value))
                    .clickable(role = Role.Button, onClick = dismiss)
                    .semantics { contentDescription = closeLabel },
            )
            Column(
                Modifier.padding(Space.sm)
                    .widthIn(max = 360.dp)
                    .fillMaxWidth(0.92f)
                    .fillMaxHeight()
                    .graphicsLayer { translationX = -size.width * (1f - progress.value) }
                    .clip(RoundedCornerShape(Dim.radiusLg))
                    .background(Ink.paper)
                    .pointerInput(Unit) {
                        awaitPointerEventScope { while (true) awaitPointerEvent() }
                    }
                    .padding(Space.lg),
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                CardHeader(stringResource(Res.string.tile_my_labs), dismiss)
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Space.md),
                    content = content,
                )
            }
        }
    }
}
