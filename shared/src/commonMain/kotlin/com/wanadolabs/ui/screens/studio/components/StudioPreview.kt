package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.wanadolabs.AppConfig
import com.wanadolabs.studio.AuthoredLab
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.LocalCompact
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.screens.studio.StudioFit
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_done
import wanadolabs.shared.generated.resources.studio_edit_card
import wanadolabs.shared.generated.resources.studio_overview
import wanadolabs.shared.generated.resources.studio_preview
import wanadolabs.shared.generated.resources.studio_refine_in_chat
import wanadolabs.shared.generated.resources.studio_save
import wanadolabs.shared.generated.resources.studio_save_changes
import wanadolabs.shared.generated.resources.studio_saved
import wanadolabs.shared.generated.resources.studio_sign_in_to_save
import wanadolabs.shared.generated.resources.studio_steps
import wanadolabs.shared.generated.resources.studio_try
import wanadolabs.shared.generated.resources.studio_updating
import wanadolabs.shared.generated.resources.studio_view_steps
import wanadolabs.shared.generated.resources.studio_your_lab

/**
 * The lab being made, scrolling on its own: until there is one, what will appear here; then its
 * card (or the card's editor), what kind of lab it is, its steps, and at the bottom trying it and
 * saving it. On a short screen the steps wait behind "View steps". A new lab starts at the top with
 * the editor closed. While Studio is [locked] nothing can be changed.
 */
@Composable
fun StudioPreview(
    session: StudioSession,
    signedIn: Boolean,
    fit: StudioFit,
    locked: Boolean,
    onTry: () -> Unit,
    onSave: () -> Unit,
    onSignIn: () -> Unit,
    onRefine: () -> Unit,
    onDraw: () -> Unit,
    publishing: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val lab = session.lab
    var editing by rememberSaveable(session.resultRevision) { mutableStateOf(false) }
    var stepsOnly by rememberSaveable(session.resultRevision) { mutableStateOf(false) }
    val showingSteps = fit.short && stepsOnly
    val scroll = rememberScrollState()
    val scrollActions = fit.short || LocalDensity.current.fontScale > 1.3f
    val pagePreview = LocalCompact.current && !fit.split
    LaunchedEffect(session.resultRevision, showingSteps, editing) { scroll.scrollTo(0) }
    val content: @Composable ColumnScope.() -> Unit = {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Txt(
                stringResource(
                    when {
                        showingSteps -> Res.string.studio_steps
                        fit.split -> Res.string.studio_preview
                        else -> Res.string.studio_your_lab
                    }
                ),
                Type.title,
                modifier = Modifier.weight(1f),
            )
            if (lab != null && fit.short && !editing)
                LinkButton(
                    stringResource(
                        if (showingSteps) Res.string.studio_overview
                        else Res.string.studio_view_steps
                    ),
                    { stepsOnly = !stepsOnly },
                    style = Type.captionStrong,
                )
            if (lab != null && !locked && !showingSteps)
                LinkButton(
                    stringResource(
                        if (editing) Res.string.studio_done else Res.string.studio_edit_card
                    ),
                    { editing = !editing },
                    style = Type.captionStrong,
                )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            when {
                lab == null -> EmptyStage(session, fit.short)
                showingSteps -> {
                    SaveMessage(session)
                    StudioSteps(lab, heading = false)
                }
                else -> {
                    LabDetails(session, lab, fit, editing, locked, onDraw, onRefine, pagePreview)
                    publishing()
                }
            }
            if (lab != null && scrollActions) {
                SaveStatus(session)
                PreviewActions(session, signedIn, locked, onTry, onSave, onSignIn)
            }
        }
        if (lab != null && !scrollActions) {
            SaveStatus(session)
            PreviewActions(session, signedIn, locked, onTry, onSave, onSignIn)
        }
    }
    if (pagePreview)
        Column(
            modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Space.md),
            content = content,
        )
    else
        PaddedCard(
            modifier,
            padding = if (fit.short) Space.md else Space.card,
            spacing = Space.sm,
            content = content,
        )
}

/**
 * The lab at a glance: its card, or the card's editor while [editing]; what kind of lab it is; what
 * the last save did; its steps, except on a short screen; and on a phone the way back to refine it.
 */
@Composable
private fun LabDetails(
    session: StudioSession,
    lab: AuthoredLab,
    fit: StudioFit,
    editing: Boolean,
    locked: Boolean,
    onDraw: () -> Unit,
    onRefine: () -> Unit,
    pagePreview: Boolean,
) {
    if (session.busy && !fit.split)
        Txt(stringResource(Res.string.studio_updating), Type.caption, Ink.ink2)
    if (editing) LabCardEditor(session, onDraw, enabled = !locked)
    else LabSummary(session, lab, fit)
    LabFacts(session, lab)
    SaveMessage(session)
    if (!fit.short) StudioSteps(lab, heading = true)
    if (!fit.split)
        LinkButton(
            stringResource(Res.string.studio_refine_in_chat),
            onRefine,
            style = Type.captionStrong,
        )
}

/**
 * Trying the lab, the one primary action, and saving it (or signing in to save it). On a phone held
 * upright they stack, trying first; anywhere wider they share a row, trying on the right. Without
 * accounts there is only trying.
 */
@Composable
private fun PreviewActions(
    session: StudioSession,
    signedIn: Boolean,
    locked: Boolean,
    onTry: () -> Unit,
    onSave: () -> Unit,
    onSignIn: () -> Unit,
) {
    val tryIt =
        @Composable { modifier: Modifier ->
            PushButton(stringResource(Res.string.studio_try), onTry, modifier, enabled = !locked)
        }
    if (!AppConfig.accountsEnabled) {
        tryIt(Modifier.fillMaxWidth())
        return
    }
    val save =
        @Composable { modifier: Modifier ->
            QuietButton(
                stringResource(
                    when {
                        !signedIn -> Res.string.studio_sign_in_to_save
                        session.savedId.isEmpty() -> Res.string.studio_save
                        session.unsaved -> Res.string.studio_save_changes
                        else -> Res.string.studio_saved
                    }
                ),
                if (signedIn) onSave else onSignIn,
                modifier,
                enabled = !locked && (!signedIn || session.unsaved || session.savedId.isEmpty()),
            )
        }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = maxOf(1f, LocalDensity.current.fontScale)
        if (maxWidth < PREVIEW_ACTIONS_MIN * scale)
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                tryIt(Modifier.fillMaxWidth())
                save(Modifier.fillMaxWidth())
            }
        else
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                save(Modifier.weight(1f))
                tryIt(Modifier.weight(1f))
            }
    }
}

private val PREVIEW_ACTIONS_MIN = 320.dp
