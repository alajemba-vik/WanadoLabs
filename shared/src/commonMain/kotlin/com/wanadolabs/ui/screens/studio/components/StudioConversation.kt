package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.ui.components.Chip
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.screens.studio.StudioFit
import com.wanadolabs.ui.screens.studio.StudioMessage
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.screens.studio.featureRequestUri
import com.wanadolabs.ui.screens.studio.requestInEmail
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_ai_off
import wanadolabs.shared.generated.resources.studio_ai_on
import wanadolabs.shared.generated.resources.studio_ai_setup
import wanadolabs.shared.generated.resources.studio_ask_feature
import wanadolabs.shared.generated.resources.studio_build_lead
import wanadolabs.shared.generated.resources.studio_conversation
import wanadolabs.shared.generated.resources.studio_example_button
import wanadolabs.shared.generated.resources.studio_example_lead
import wanadolabs.shared.generated.resources.studio_feature_body
import wanadolabs.shared.generated.resources.studio_feature_subject
import wanadolabs.shared.generated.resources.studio_lab_ready
import wanadolabs.shared.generated.resources.studio_new_lab
import wanadolabs.shared.generated.resources.studio_preview
import wanadolabs.shared.generated.resources.studio_refine
import wanadolabs.shared.generated.resources.studio_what_build
import wanadolabs.shared.generated.resources.studio_working

/**
 * Asking for a lab, then refining it: the conversation so far, scrolling on its own and following
 * the newest message, with the request box beneath it. Before the first message it offers the
 * recorded example, the workshops to build in and ideas to start from. While Studio is [locked]
 * nothing here starts anything new. With [newLabHere], "New lab" sits in this header because the
 * page header has no room for it.
 */
@Composable
fun StudioConversation(
    session: StudioSession,
    workshops: List<WorkshopInfo>,
    fit: StudioFit,
    locked: Boolean,
    newLabHere: Boolean,
    onNew: () -> Unit,
    onExample: () -> Unit,
    onSend: () -> Unit,
    onPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    LaunchedEffect(session.messages.size, session.busy, session.status) {
        if (session.messages.isNotEmpty()) scroll.scrollTo(scroll.maxValue)
    }
    PaddedCard(modifier, padding = if (fit.short) Space.md else Space.card, spacing = Space.sm) {
        ConversationHeader(session, fit, locked, newLabHere, onNew)
        // Before the first message the request box sits right under the ideas, not at the bottom.
        val fresh = session.lab == null && session.messages.isEmpty()
        Column(
            Modifier.weight(1f, fill = !fresh).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Messages(session, workshops, fit, locked, onExample, onPreview)
        }
        if (!locked && (!fit.short || newLabHere)) AiStatus(session)
        StudioComposer(session, fit, locked, onSend)
    }
}

/**
 * The conversation's title, and one action beside it: the AI setup on a short screen, which has no
 * room for [AiStatus], or "New lab" when it sits [newLabHere].
 */
@Composable
private fun ConversationHeader(
    session: StudioSession,
    fit: StudioFit,
    locked: Boolean,
    newLabHere: Boolean,
    onNew: () -> Unit,
) {
    val refining = session.lab != null
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Txt(
            stringResource(
                when {
                    refining && fit.split -> Res.string.studio_conversation
                    refining -> Res.string.studio_refine
                    else -> Res.string.studio_what_build
                }
            ),
            Type.title,
            modifier = Modifier.weight(1f),
        )
        when {
            locked -> Unit
            newLabHere ->
                LinkButton(
                    stringResource(Res.string.studio_new_lab),
                    onNew,
                    style = Type.captionStrong,
                )
            fit.short ->
                LinkButton(
                    stringResource(Res.string.studio_ai_setup),
                    session.connection::openPanel,
                    style = Type.captionStrong,
                )
        }
    }
}

/**
 * The scrolling part: before the first message, the example, workshops and ideas; then the
 * messages, Puff-Puff at work, and on a phone a note that the lab is ready in the preview.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Messages(
    session: StudioSession,
    workshops: List<WorkshopInfo>,
    fit: StudioFit,
    locked: Boolean,
    onExample: () -> Unit,
    onPreview: () -> Unit,
) {
    val refining = session.lab != null
    val fresh = !refining && session.messages.isEmpty()
    if (fresh && !locked) ExampleOffer(onExample)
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
                    { if (!locked) session.fieldId = workshop.id },
                )
            }
        }
    }
    if (fresh && !locked)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalArrangement = Arrangement.spacedBy(Space.xs),
        ) {
            WorkshopLook.forField(session.fieldId).studioIdeas.forEach { id ->
                val idea = stringResource(id)
                Chip(idea, false, { session.request = idea })
            }
        }
    session.messages.forEach { Bubble(it, fit.short) }
    if (session.busy) WorkingLine(session)
    val lastFailed = session.messages.lastOrNull()?.isError == true
    if (refining && !locked && !fit.split && !lastFailed) ReadyNote(onPreview)
}

/** On a phone, where the preview is behind a tab: the lab is ready, and the way to see it. */
@Composable
private fun ReadyNote(onPreview: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().studioPanel(Ink.goodLight),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(
            stringResource(Res.string.studio_lab_ready),
            Type.captionStrong,
            Ink.mintDark,
            Modifier.weight(1f),
        )
        LinkButton(stringResource(Res.string.studio_preview), onPreview, style = Type.captionStrong)
    }
}

/** Whether an AI is connected, and the way to set one up or change it. */
@Composable
private fun AiStatus(session: StudioSession) {
    val connection = session.connection
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Txt(
            stringResource(
                if (connection.settings.ready) Res.string.studio_ai_on else Res.string.studio_ai_off
            ),
            Type.caption,
            Ink.muted,
            Modifier.weight(1f),
        )
        LinkButton(
            stringResource(Res.string.studio_ai_setup),
            connection::openPanel,
            style = Type.captionStrong,
        )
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

private val WORKING_PUFF = 40.dp

/**
 * The recorded example, offered in one quiet line above the workshops ("New here? See an example"),
 * so it never outweighs the real task: typing your own idea.
 */
@Composable
private fun ExampleOffer(onPlay: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        Txt(stringResource(Res.string.studio_example_lead), Type.caption, Ink.ink2)
        LinkButton(
            stringResource(Res.string.studio_example_button),
            onPlay,
            style = Type.captionStrong,
            trailing = Glyph.ChevronRight,
        )
    }
}

/**
 * One line of the conversation: the person's on the right, the AI's on the left, problems in red. A
 * chat bubble rather than a [com.wanadolabs.ui.components.TalkBubble]: there is no speaker beside
 * it for a tail to point at, and its colour says who wrote it. A [short] screen uses smaller words.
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
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(message.text.resolve(), if (short) Type.bubble else Type.body, Ink.ink)
                message.featureRequest?.let { FeatureRequestLink(it) }
            }
        }
    }
}

/**
 * Under a reply that couldn't become a lab: an email to the creator asking for the feature, with
 * the learner's [request] already written in.
 */
@Composable
private fun FeatureRequestLink(request: String) {
    val uris = LocalUriHandler.current
    val subject = stringResource(Res.string.studio_feature_subject)
    val body = stringResource(Res.string.studio_feature_body, requestInEmail(request))
    LinkButton(
        stringResource(Res.string.studio_ask_feature),
        { runCatching { uris.openUri(featureRequestUri(subject, body)) } },
        style = Type.captionStrong,
        trailing = Glyph.External,
    )
}

private val BUBBLE_WIDTH = 460.dp
