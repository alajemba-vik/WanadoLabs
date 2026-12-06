package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.screens.studio.StudioFit
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.theme.Space
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_change_lab
import wanadolabs.shared.generated.resources.studio_connect
import wanadolabs.shared.generated.resources.studio_connect_to_create
import wanadolabs.shared.generated.resources.studio_create
import wanadolabs.shared.generated.resources.studio_hint_refine
import wanadolabs.shared.generated.resources.studio_hint_short
import wanadolabs.shared.generated.resources.studio_send
import wanadolabs.shared.generated.resources.studio_working

/**
 * What to write next, with an example of a request as its placeholder, and the button that sends
 * it. Where [StudioFit.inlineSend], a short "Send" sits beside the box; otherwise a full-width
 * button below it says what sending will do. Sending is the conversation's one primary action.
 */
@Composable
fun StudioComposer(
    session: StudioSession,
    fit: StudioFit,
    locked: Boolean,
    onSend: () -> Unit,
) {
    val enabled = !locked && session.request.isNotBlank() && session.fieldId.isNotEmpty()
    if (fit.inlineSend)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            RequestInput(session, fit.short, locked, Modifier.weight(1f))
            // Beside the box, the button keeps its own width even where buttons fill the card.
            PushButton(
                stringResource(sendLabel(session, inline = true)),
                onSend,
                enabled = enabled,
                fillOnCompact = false,
            )
        }
    else {
        RequestInput(session, fit.short, locked, Modifier.fillMaxWidth())
        PushButton(
            stringResource(sendLabel(session, inline = false)),
            onSend,
            Modifier.fillMaxWidth(),
            enabled = enabled,
        )
    }
}

/** The request box: a line or two on a [short] screen, a few lines elsewhere. */
@Composable
private fun RequestInput(
    session: StudioSession,
    short: Boolean,
    locked: Boolean,
    modifier: Modifier,
) {
    val placeholder =
        when {
            short -> Res.string.studio_hint_short
            session.lab != null -> Res.string.studio_hint_refine
            else -> WorkshopLook.forField(session.fieldId).studioHint
        }
    TextInput(
        "",
        session.request,
        { session.request = it },
        modifier,
        minLines = if (short) SHORT_MIN_LINES else MIN_LINES,
        maxLines = if (short) SHORT_MAX_LINES else MAX_LINES,
        enabled = !locked,
        placeholder = stringResource(placeholder),
    )
}

/**
 * What the send button says. Beside the box it is one word; below it, it names what happens: the
 * first lab says up front that it needs an AI, rather than only after the press.
 */
private fun sendLabel(session: StudioSession, inline: Boolean): StringResource {
    val ready = session.connection.settings.ready
    return when {
        session.busy -> Res.string.studio_working
        inline && !ready -> Res.string.studio_connect
        inline -> Res.string.studio_send
        session.lab != null -> Res.string.studio_change_lab
        !ready -> Res.string.studio_connect_to_create
        else -> Res.string.studio_create
    }
}

/** How tall the request box starts and how far it grows before it scrolls. */
private const val MIN_LINES = 2
private const val MAX_LINES = 4
private const val SHORT_MIN_LINES = 1
private const val SHORT_MAX_LINES = 2
