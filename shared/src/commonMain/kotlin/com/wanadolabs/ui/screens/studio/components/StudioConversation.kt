package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.ui.components.Chip
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.screens.studio.StudioMessage
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_ai_setup
import wanadolabs.shared.generated.resources.studio_build_lead
import wanadolabs.shared.generated.resources.studio_change_lab
import wanadolabs.shared.generated.resources.studio_connect_to_create
import wanadolabs.shared.generated.resources.studio_create
import wanadolabs.shared.generated.resources.studio_example_body
import wanadolabs.shared.generated.resources.studio_example_button
import wanadolabs.shared.generated.resources.studio_example_title
import wanadolabs.shared.generated.resources.studio_hint_refine
import wanadolabs.shared.generated.resources.studio_refine
import wanadolabs.shared.generated.resources.studio_what_build
import wanadolabs.shared.generated.resources.studio_working
import wanadolabs.shared.generated.resources.studio_workspace_ai_offline
import wanadolabs.shared.generated.resources.studio_workspace_ai_online
import wanadolabs.shared.generated.resources.studio_workspace_chat
import wanadolabs.shared.generated.resources.studio_workspace_connect
import wanadolabs.shared.generated.resources.studio_workspace_new
import wanadolabs.shared.generated.resources.studio_workspace_preview
import wanadolabs.shared.generated.resources.studio_workspace_prompt_short
import wanadolabs.shared.generated.resources.studio_workspace_ready
import wanadolabs.shared.generated.resources.studio_workspace_send

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioConversation(
    session: StudioSession,
    workshops: List<WorkshopInfo>,
    modifier: Modifier,
    short: Boolean,
    onNew: () -> Unit,
    onExample: () -> Unit,
    onSend: () -> Unit,
    onPreview: () -> Unit,
    split: Boolean,
    newInHeader: Boolean,
    inlineComposer: Boolean,
    locked: Boolean,
) {
    val refining = session.lab != null
    val fresh = !refining && session.messages.isEmpty()
    val look = WorkshopLook.forField(session.fieldId)
    val scroll = rememberScrollState()
    LaunchedEffect(session.messages.size, session.busy, session.status) {
        if (session.messages.isNotEmpty()) scroll.scrollTo(scroll.maxValue)
    }
    Column(
        modifier
            .clip(RoundedCornerShape(Dim.radiusCard))
            .background(Ink.surface)
            .padding(if (short) Space.md else Space.lg),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt(
                stringResource(
                    if (refining && split) Res.string.studio_workspace_chat
                    else if (refining) Res.string.studio_refine else Res.string.studio_what_build
                ),
                Type.title,
                modifier = Modifier.weight(1f),
            )
            if (short && !locked)
                LinkButton(
                    stringResource(Res.string.studio_ai_setup),
                    session.connection::openPanel,
                    style = Type.captionStrong,
                )
            else if (!newInHeader && !fresh && !locked)
                LinkButton(
                    stringResource(Res.string.studio_workspace_new),
                    onNew,
                    style = Type.captionStrong,
                )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            if (fresh && !locked) ExampleOffer(onExample, short)
            if (!refining) {
                Txt(stringResource(Res.string.studio_build_lead), Type.caption, Ink.ink2)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    workshops.forEach { workshop ->
                        Chip(
                            WorkshopLook.forField(workshop.id).title(workshop.title),
                            session.fieldId == workshop.id,
                            {
                                if (!locked) session.fieldId = workshop.id
                            },
                        )
                    }
                }
            }
            if (fresh && !locked) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    look.studioIdeas.forEach { id ->
                        val idea = stringResource(id)
                        Chip(idea, false, { session.request = idea })
                    }
                }
            }
            session.messages.forEach { Bubble(it, short) }
            if (session.busy) WorkingLine(session)
            if (refining && !locked && !split && session.messages.lastOrNull()?.isError != true) {
                Row(
                    Modifier.fillMaxWidth().studioPanel(Ink.goodLight),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Txt(
                        stringResource(Res.string.studio_workspace_ready),
                        Type.captionStrong,
                        Ink.mintDark,
                        Modifier.weight(1f),
                    )
                    LinkButton(
                        stringResource(Res.string.studio_workspace_preview),
                        onPreview,
                        style = Type.captionStrong,
                    )
                }
            }
        }
        if (!locked && !short) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt(
                    stringResource(
                        if (session.connection.settings.ready) Res.string.studio_workspace_ai_online
                        else Res.string.studio_workspace_ai_offline
                    ),
                    Type.caption,
                    Ink.muted,
                    Modifier.weight(1f),
                )
                LinkButton(
                    stringResource(Res.string.studio_ai_setup),
                    session.connection::openPanel,
                    style = Type.captionStrong,
                )
            }
        }
        if (inlineComposer) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                RequestInput(
                    session,
                    if (short) Res.string.studio_workspace_prompt_short
                    else if (refining) Res.string.studio_hint_refine else look.studioHint,
                    short,
                    Modifier.weight(1f),
                    locked,
                )
                PushButton(
                    stringResource(
                        when {
                            session.busy -> Res.string.studio_working
                            !session.connection.settings.ready ->
                                Res.string.studio_workspace_connect
                            else -> Res.string.studio_workspace_send
                        }
                    ),
                    onSend,
                    enabled =
                        !locked && session.request.isNotBlank() && session.fieldId.isNotEmpty(),
                    fillOnCompact = false,
                )
            }
        } else {
            RequestInput(
                session,
                if (refining) Res.string.studio_hint_refine else look.studioHint,
                short,
                Modifier.fillMaxWidth(),
                locked,
            )
            SendButton(session, refining, onSend, locked)
        }
    }
}

/** Puff-Puff concentrating, and what the long step is doing. */
@Composable
private fun WorkingLine(session: StudioSession) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Mascot(MascotPose.Focus, WORKING_PUFF)
        Txt(
            session.status?.resolve() ?: stringResource(Res.string.studio_working),
            Type.body,
            Ink.ink2,
        )
    }
}

/** Where the person writes their request, with an example of one as its [placeholder]. */
@Composable
private fun RequestInput(
    session: StudioSession,
    placeholder: StringResource,
    short: Boolean,
    modifier: Modifier,
    locked: Boolean,
) {
    TextInput(
        "",
        session.request,
        { session.request = it },
        modifier,
        minLines = if (short) 1 else 2,
        maxLines = if (short) 2 else 4,
        enabled = !locked,
        placeholder = stringResource(placeholder),
    )
}

@Composable
private fun SendButton(
    session: StudioSession,
    refining: Boolean,
    onSend: () -> Unit,
    locked: Boolean,
) {
    val text =
        stringResource(
            when {
                session.busy -> Res.string.studio_working
                refining -> Res.string.studio_change_lab
                // Say up front that the first lab needs an AI, rather than only after the press.
                !session.connection.settings.ready -> Res.string.studio_connect_to_create
                else -> Res.string.studio_create
            }
        )
    val enabled = !locked && session.request.isNotBlank() && session.fieldId.isNotEmpty()
    PushButton(text, onSend, Modifier.fillMaxWidth(), enabled = enabled)
}

private val WORKING_PUFF = 40.dp

/** The recorded example: what it is, and the button that plays it. */
@Composable
private fun ExampleOffer(onPlay: () -> Unit, short: Boolean) {
    val words: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Txt(stringResource(Res.string.studio_example_title), Type.bodyStrong, Ink.ink)
            Txt(stringResource(Res.string.studio_example_body), Type.caption, Ink.ink2)
        }
    }
    val label = stringResource(Res.string.studio_example_button)
    val box = Modifier.fillMaxWidth().studioPanel(Ink.canvasWarm)
    Column(box, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (short) {
            QuietButton(label, onPlay, Modifier.fillMaxWidth())
            Txt(stringResource(Res.string.studio_example_body), Type.caption, Ink.ink2)
        } else {
            words(Modifier.fillMaxWidth())
            QuietButton(label, onPlay, Modifier.fillMaxWidth())
        }
    }
}

/**
 * One line of the conversation: the person's on the right, the AI's on the left, problems in red. A
 * chat bubble rather than a [com.wanadolabs.ui.components.TalkBubble]: there is no speaker beside
 * it for a tail to point at, and its colour says who wrote it.
 */
@Composable
private fun Bubble(message: StudioMessage, short: Boolean) {
    Box(
        Modifier.fillMaxWidth(),
        contentAlignment = if (message.fromPerson) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(
            Modifier.widthIn(max = BUBBLE_WIDTH)
                .studioPanel(
                    when {
                        message.isError -> Ink.badLight
                        message.fromPerson -> Ink.brandLight
                        else -> Ink.canvasWarm
                    }
                )
        ) {
            Txt(message.text.resolve(), if (short) Type.bubble else Type.body, Ink.ink)
        }
    }
}

private val BUBBLE_WIDTH = 460.dp
