package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.ui.components.Chip
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.PaddedCard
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
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_build_lead
import wanadolabs.shared.generated.resources.studio_change_lab
import wanadolabs.shared.generated.resources.studio_connect_to_create
import wanadolabs.shared.generated.resources.studio_create
import wanadolabs.shared.generated.resources.studio_example_body
import wanadolabs.shared.generated.resources.studio_example_button
import wanadolabs.shared.generated.resources.studio_example_title
import wanadolabs.shared.generated.resources.studio_hint_electronics
import wanadolabs.shared.generated.resources.studio_hint_hardware
import wanadolabs.shared.generated.resources.studio_hint_refine
import wanadolabs.shared.generated.resources.studio_idea_electronics_1
import wanadolabs.shared.generated.resources.studio_idea_electronics_2
import wanadolabs.shared.generated.resources.studio_idea_electronics_3
import wanadolabs.shared.generated.resources.studio_idea_hardware_1
import wanadolabs.shared.generated.resources.studio_idea_hardware_2
import wanadolabs.shared.generated.resources.studio_idea_hardware_3
import wanadolabs.shared.generated.resources.studio_refine
import wanadolabs.shared.generated.resources.studio_what_build
import wanadolabs.shared.generated.resources.studio_working

/**
 * Asking for a lab, then refining it: the workshop to build in, the conversation so far, what to
 * write next, ideas and an example to start from, and the button that sends it. [workshops] are the
 * workshops to choose from.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioConversation(session: StudioSession, workshops: List<WorkshopInfo>) {
    val scope = rememberCoroutineScope()
    val refining = session.lab != null
    val fresh = !refining && session.messages.isEmpty()
    val prompts = promptsFor(session.fieldId)
    PaddedCard(tint = Ink.brandLight) {
        Txt(
            stringResource(
                if (refining) Res.string.studio_refine else Res.string.studio_what_build
            ),
            Type.displayLg,
        )
        if (!refining) {
            Txt(stringResource(Res.string.studio_build_lead), Type.caption, Ink.ink2)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                workshops.forEach { workshop ->
                    Chip(
                        stringResource(WorkshopLook.forField(workshop.id).title),
                        session.fieldId == workshop.id,
                        { session.fieldId = workshop.id },
                    )
                }
            }
        }
        session.messages.forEach { Bubble(it) }
        if (session.busy) WorkingLine(session)
        RequestInput(
            session,
            if (refining) Res.string.studio_hint_refine else prompts.hint,
        )
        if (fresh)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                prompts.ideas.forEach { id ->
                    val idea = stringResource(id)
                    Chip(idea, false, { session.request = idea })
                }
            }
        // No AI yet? Watch one being made first, from a recorded run, before setting anything up.
        if (fresh && !session.busy) ExampleOffer { scope.launch { session.playExample() } }
        SendButton(session, refining) {
            if (session.settings.ready) scope.launch { session.send() }
            else {
                session.createAfterSetup = true
                session.editingSettings = true
            }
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
private fun RequestInput(session: StudioSession, placeholder: StringResource) {
    TextInput(
        "",
        session.request,
        { session.request = it },
        Modifier.fillMaxWidth(),
        minLines = if (LocalExpanded.current) WIDE_LINES else PHONE_LINES,
        enabled = !session.busy,
        placeholder = stringResource(placeholder),
    )
}

/**
 * Creating the first lab is the card's primary action. Once there is a lab, saving it is the page's
 * primary action, so changing it becomes a quiet button.
 */
@Composable
private fun SendButton(session: StudioSession, refining: Boolean, onSend: () -> Unit) {
    val text =
        stringResource(
            when {
                session.busy -> Res.string.studio_working
                refining -> Res.string.studio_change_lab
                // Say up front that the first lab needs an AI, rather than only after the press.
                !session.settings.ready -> Res.string.studio_connect_to_create
                else -> Res.string.studio_create
            }
        )
    val enabled = !session.busy && session.request.isNotBlank() && session.fieldId.isNotEmpty()
    if (refining) QuietButton(text, onSend, enabled = enabled)
    else PushButton(text, onSend, enabled = enabled)
}

/** How tall the request box starts: roomier where there is room. */
private const val WIDE_LINES = 5
private const val PHONE_LINES = 3

private val WORKING_PUFF = 40.dp

/** What the request box suggests for one workshop: an example request and three ideas. */
private class WorkshopPrompts(val hint: StringResource, val ideas: List<StringResource>)

private val HARDWARE_PROMPTS =
    WorkshopPrompts(
        Res.string.studio_hint_hardware,
        listOf(
            Res.string.studio_idea_hardware_1,
            Res.string.studio_idea_hardware_2,
            Res.string.studio_idea_hardware_3,
        ),
    )

private val ELECTRONICS_PROMPTS =
    WorkshopPrompts(
        Res.string.studio_hint_electronics,
        listOf(
            Res.string.studio_idea_electronics_1,
            Res.string.studio_idea_electronics_2,
            Res.string.studio_idea_electronics_3,
        ),
    )

/** The prompts for the workshop [fieldId]; Electronics' for any workshop without its own. */
private fun promptsFor(fieldId: String): WorkshopPrompts =
    if (fieldId == HardwareField.ID) HARDWARE_PROMPTS else ELECTRONICS_PROMPTS

/** The recorded example: what it is, and the button that plays it. */
@Composable
private fun ExampleOffer(onPlay: () -> Unit) {
    val words: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
            Txt(stringResource(Res.string.studio_example_title), Type.bodyStrong, Ink.ink)
            Txt(stringResource(Res.string.studio_example_body), Type.caption, Ink.ink2)
        }
    }
    val label = stringResource(Res.string.studio_example_button)
    val box = Modifier.fillMaxWidth().studioPanel(Ink.canvasWarm)
    // A phone stacks the words over a full-width button; wider screens keep them side by side.
    if (LocalCompact.current)
        Column(box, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            words(Modifier.fillMaxWidth())
            QuietButton(label, onPlay, Modifier.fillMaxWidth())
        }
    else
        Row(
            box,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            words(Modifier.weight(1f))
            QuietButton(label, onPlay, fillOnCompact = false)
        }
}

/**
 * One line of the conversation: the person's on the right, the AI's on the left, problems in red. A
 * chat bubble rather than a [com.wanadolabs.ui.components.TalkBubble]: there is no speaker beside
 * it for a tail to point at, and its colour says who wrote it.
 */
@Composable
private fun Bubble(message: StudioMessage) {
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
            Txt(message.text.resolve(), Type.body, Ink.ink)
        }
    }
}

private val BUBBLE_WIDTH = 460.dp
