package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.pictureFrom
import com.wanadolabs.studio.AuthoredLab
import com.wanadolabs.ui.components.ArtThumb
import com.wanadolabs.ui.components.Eyebrow
import com.wanadolabs.ui.components.NumberBadge
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.activityName
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.screens.studio.StudioFit
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.theme.Border
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_description
import wanadolabs.shared.generated.resources.studio_empty
import wanadolabs.shared.generated.resources.studio_empty_title
import wanadolabs.shared.generated.resources.studio_example_tag
import wanadolabs.shared.generated.resources.studio_not_saved
import wanadolabs.shared.generated.resources.studio_preview_pending
import wanadolabs.shared.generated.resources.studio_save_problem
import wanadolabs.shared.generated.resources.studio_saved
import wanadolabs.shared.generated.resources.studio_step_count
import wanadolabs.shared.generated.resources.studio_steps

/** The lab's card as Home and Profile will show it: workshop, title, description and picture. */
@Composable
internal fun LabSummary(
    session: StudioSession,
    lab: AuthoredLab,
    fit: StudioFit,
) {
    val look = WorkshopLook.forField(session.fieldId)
    val picture = remember(session.picture) { pictureFrom(session.picture) }
    Column(
        Modifier.fillMaxWidth().studioPanel(look.tint, padding = Space.card),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        // The words start at the panel's top edge, beside the picture, rather than centred on it,
        // so no empty band opens above the title or between it and the description.
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                val workshop = look.title("")
                if (workshop.isNotEmpty()) Eyebrow(workshop)
                Txt(session.title.ifBlank { lab.spec.title }, Type.title)
            }
            ArtThumb(
                look,
                Modifier.size(if (fit.short) SUMMARY_ART_SHORT else SUMMARY_ART),
                picture = picture,
            )
        }
        Txt(
            stringResource(Res.string.studio_description),
            Type.bodyStrong,
            modifier = Modifier.padding(top = Space.sm),
        )
        Txt(session.blurb.ifBlank { lab.spec.learned }, Type.body, Ink.ink2)
    }
}

private val SUMMARY_ART = 92.dp
private val SUMMARY_ART_SHORT = 80.dp

/** The lab's steps, numbered, each with what Puff-Puff says in it; with a [heading] above them. */
@Composable
internal fun StudioSteps(lab: AuthoredLab, heading: Boolean) {
    if (heading) Txt(stringResource(Res.string.studio_steps), Type.bodyStrong)
    lab.spec.steps.forEachIndexed { index, step ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            NumberBadge("${index + 1}", fill = Ink.surfaceMuted, color = Ink.brand)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                // A step the AI left untitled shows its words alone, never its internal kind.
                if (step.label.isNotBlank()) {
                    Txt(step.label, Type.bodyStrong)
                    if (step.say.isNotBlank()) Txt(step.say, Type.caption, Ink.ink2)
                } else if (step.say.isNotBlank()) Txt(step.say, Type.body)
            }
        }
    }
}

/** How many steps the lab has, what kind it is and whether it is saved, on one line. */
@Composable
internal fun LabFacts(session: StudioSession, lab: AuthoredLab) {
    val steps = lab.spec.steps.size
    val facts =
        listOfNotNull(
            pluralStringResource(Res.plurals.studio_step_count, steps, steps),
            stringResource(activityName(lab.spec.activity)),
            if (session.example) stringResource(Res.string.studio_example_tag) else null,
            when {
                session.unsaved -> stringResource(Res.string.studio_not_saved)
                session.savedId.isNotEmpty() -> stringResource(Res.string.studio_saved)
                else -> null
            },
        )
    Txt(facts.joinToString(FACT_SEPARATOR), Type.caption, Ink.muted)
}

private const val FACT_SEPARATOR = " · "

/** What the last save did, in full: why it failed, or where the lab was saved. */
@Composable
internal fun SaveMessage(session: StudioSession) {
    session.saveMessage?.let { Txt(it.resolve(), Type.caption, saveColour(session)) }
}

/**
 * What the last save did, in a word, kept in sight above the buttons: the full [SaveMessage] can be
 * scrolled away.
 */
@Composable
internal fun SaveStatus(session: StudioSession) {
    if (session.saveMessage == null) return
    Txt(
        stringResource(
            if (session.unsaved) Res.string.studio_save_problem else Res.string.studio_saved
        ),
        Type.captionStrong,
        saveColour(session),
    )
}

/** A failed save leaves the lab unsaved, so [StudioSession.unsaved] tells failure from success. */
private fun saveColour(session: StudioSession) = if (session.unsaved) Ink.bad else Ink.mintDark

/**
 * Before the first lab: the workshop's picture, and Puff-Puff pointing at the space, or at work
 * while the lab is being made, saying what will appear here or what is happening now.
 */
@Composable
internal fun EmptyStage(session: StudioSession, short: Boolean) {
    if (short) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            Box(Modifier.size(EMPTY_ART_SHORT)) {
                ArtThumb(
                    WorkshopLook.forField(session.fieldId),
                    Modifier.matchParentSize(),
                    tint = Ink.surfaceMuted,
                )
                Mascot(
                    if (session.busy) MascotPose.Focus else MascotPose.Point,
                    EMPTY_PUFF_SHORT,
                    Modifier.align(Alignment.BottomEnd),
                )
            }
            EmptyStageWords(session, Modifier.weight(1f))
        }
        return
    }
    ArtThumb(
        WorkshopLook.forField(session.fieldId),
        Modifier.fillMaxWidth()
            .height(EMPTY_ART)
            .border(Border.hairline, Ink.line, RoundedCornerShape(Dim.radiusMd)),
        inset = Space.lg,
        tint = Ink.surfaceMuted,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Mascot(if (session.busy) MascotPose.Focus else MascotPose.Point, EMPTY_PUFF)
        EmptyStageWords(session, Modifier.weight(1f))
    }
}

@Composable
private fun EmptyStageWords(session: StudioSession, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Txt(
            stringResource(
                if (session.busy) Res.string.studio_preview_pending
                else Res.string.studio_empty_title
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

private val EMPTY_ART = 116.dp
private val EMPTY_ART_SHORT = 76.dp
private val EMPTY_PUFF = 48.dp

private val EMPTY_PUFF_SHORT = 28.dp
