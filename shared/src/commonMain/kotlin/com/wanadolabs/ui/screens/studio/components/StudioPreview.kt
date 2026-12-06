package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.wanadolabs.AppConfig
import com.wanadolabs.data.model.userLabId
import com.wanadolabs.data.pictureFrom
import com.wanadolabs.studio.AuthoredLab
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.theme.*
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioResult(
    session: StudioSession,
    signedIn: Boolean,
    onSave: () -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
    modifier: Modifier,
    onRefine: () -> Unit,
    showRefine: Boolean,
    short: Boolean,
    locked: Boolean,
    onDraw: () -> Unit,
) {
    val lab = session.lab
    val scroll = rememberScrollState()
    var editing by rememberSaveable { mutableStateOf(false) }
    var stepsOnly by rememberSaveable { mutableStateOf(false) }
    val compactDetails = short && !showRefine
    val showingSteps = compactDetails && stepsOnly
    LaunchedEffect(lab) {
        editing = false
        stepsOnly = false
        scroll.scrollTo(0)
    }
    LaunchedEffect(showingSteps, editing) { scroll.scrollTo(0) }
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
                    when {
                        showingSteps -> Res.string.studio_workspace_steps
                        showRefine -> Res.string.studio_your_lab
                        else -> Res.string.studio_workspace_preview
                    }
                ),
                Type.title,
                modifier = Modifier.weight(1f),
            )
            if (lab != null && compactDetails && !editing) {
                LinkButton(
                    stringResource(
                        if (showingSteps) Res.string.studio_workspace_overview
                        else Res.string.studio_workspace_view_steps
                    ),
                    { stepsOnly = !stepsOnly },
                    style = Type.captionStrong,
                )
            }
            if (lab != null && !locked && !showingSteps) {
                LinkButton(
                    stringResource(
                        if (editing) Res.string.studio_workspace_done
                        else Res.string.studio_workspace_edit_card
                    ),
                    { editing = !editing },
                    style = Type.captionStrong,
                )
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll),
            verticalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            if (lab == null) {
                EmptyStage(session)
            } else if (showingSteps) {
                session.saveMessage?.let { message ->
                    Txt(
                        message.resolve(),
                        Type.caption,
                        if (session.unsaved) Ink.bad else Ink.mintDark,
                    )
                }
                StudioSteps(lab, heading = false)
            } else {
                if (session.busy)
                    Txt(
                        stringResource(Res.string.studio_workspace_updating),
                        Type.caption,
                        Ink.brandDark,
                    )
                if (editing) LabCardEditor(session, onDraw = onDraw, enabled = !locked)
                else {
                    val picture = remember(session.picture) { pictureFrom(session.picture) }
                    val look = WorkshopLook.forField(session.fieldId)
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(Dim.radiusMd))
                            .background(look.tint)
                            .padding(Space.md),
                        horizontalArrangement = Arrangement.spacedBy(Space.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(Space.xs),
                        ) {
                            Txt(look.title(""), Type.captionStrong, Ink.brandDark)
                            Txt(session.title.ifBlank { lab.spec.title }, Type.title)
                            Txt(session.blurb.ifBlank { lab.spec.learned }, Type.caption, Ink.ink2)
                        }
                        ArtThumb(
                            look,
                            Modifier.size(if (short) 80.dp else 92.dp),
                            picture = picture,
                            inset = Space.xs,
                        )
                    }
                }
                LabFacts(session, lab)
                session.saveMessage?.let { message ->
                    Txt(
                        message.resolve(),
                        Type.caption,
                        if (session.unsaved) Ink.bad else Ink.mintDark,
                    )
                }
                if (!compactDetails) StudioSteps(lab, heading = true)
                if (showRefine && !short)
                    LinkButton(
                        stringResource(Res.string.studio_workspace_refine),
                        onRefine,
                        style = Type.captionStrong,
                    )
            }
        }
        if (lab != null) {
            if (session.saveMessage != null)
                Txt(
                    stringResource(
                        if (session.unsaved) Res.string.studio_workspace_save_problem
                        else Res.string.studio_saved
                    ),
                    Type.captionStrong,
                    if (session.unsaved) Ink.bad else Ink.mintDark,
                )
            ResultActions(session, signedIn, onSave, onOpenLab, onOpenAccount, locked)
        }
    }
}

@Composable
private fun StudioSteps(lab: AuthoredLab, heading: Boolean) {
    if (heading) Txt(stringResource(Res.string.studio_workspace_steps), Type.bodyStrong)
    lab.spec.steps.forEachIndexed { index, step ->
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.Top,
        ) {
            NumberBadge("${index + 1}", fill = Ink.surfaceMuted, color = Ink.brand)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(step.label.ifBlank { step.kind }, Type.bodyStrong)
                if (step.say.isNotBlank()) Txt(step.say, Type.caption, Ink.ink2)
            }
        }
    }
}

@Composable
private fun ResultActions(
    session: StudioSession,
    signedIn: Boolean,
    onSave: () -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
    locked: Boolean,
) {
    val enabled = !locked
    val saveEnabled = enabled && (session.unsaved || session.savedId.isEmpty())
    val saveLabel =
        stringResource(
            if (!signedIn) Res.string.studio_workspace_sign_in_save
            else if (session.savedId.isEmpty()) Res.string.studio_workspace_save
            else if (session.unsaved) Res.string.studio_save_changes else Res.string.studio_saved,
        )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val tryLab: @Composable (Modifier) -> Unit = {
            PushButton(
                stringResource(Res.string.studio_try),
                { onOpenLab(userLabId(StudioSession.DRAFT_ID)) },
                it,
                enabled = enabled,
                fillOnCompact = false,
            )
        }
        val save: @Composable (Modifier) -> Unit = {
            QuietButton(
                saveLabel,
                if (signedIn) onSave else onOpenAccount,
                it,
                enabled = if (signedIn) saveEnabled else enabled,
                fillOnCompact = false,
            )
        }
        if (!AppConfig.accountsEnabled) tryLab(Modifier.fillMaxWidth())
        else if (maxWidth < 240.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                tryLab(Modifier.fillMaxWidth())
                save(Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                save(Modifier.weight(1f))
                tryLab(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabFacts(session: StudioSession, lab: AuthoredLab) {
    val steps = lab.spec.steps.size
    val details =
        listOfNotNull(
            pluralStringResource(Res.plurals.studio_step_count, steps, steps),
            stringResource(activityName(lab.spec.activity)),
            if (session.example) stringResource(Res.string.studio_example_tag) else null,
            if (session.unsaved) stringResource(Res.string.studio_not_saved)
            else if (session.savedId.isNotEmpty()) stringResource(Res.string.studio_saved)
            else null,
        )
    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Pill(stringResource(Res.string.studio_tested), tone = Tone.Good)
        Txt(details.joinToString(" · "), Type.caption, Ink.muted)
    }
}

@Composable
private fun EmptyStage(session: StudioSession) {
    val look = WorkshopLook.forField(session.fieldId)
    ArtThumb(look, Modifier.fillMaxWidth().height(116.dp), inset = Space.md)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Mascot(if (session.busy) MascotPose.Focus else MascotPose.Point, 48.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Txt(
                stringResource(
                    if (session.busy) Res.string.studio_working
                    else Res.string.studio_workspace_empty_title
                ),
                Type.bodyStrong,
            )
            Txt(
                session.status?.resolve() ?: stringResource(Res.string.studio_empty),
                Type.caption,
                Ink.ink2,
            )
        }
    }
}
