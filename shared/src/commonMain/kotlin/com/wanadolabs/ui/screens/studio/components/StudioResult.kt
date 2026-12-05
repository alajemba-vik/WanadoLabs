package com.wanadolabs.ui.screens.studio.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wanadolabs.AppConfig
import com.wanadolabs.data.model.userLabId
import com.wanadolabs.studio.AuthoredLab
import com.wanadolabs.ui.components.ArtThumb
import com.wanadolabs.ui.components.Eyebrow
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.NumberBadge
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.Pill
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Tone
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.activityName
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.screens.studio.StudioSession
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_empty
import wanadolabs.shared.generated.resources.studio_example_tag
import wanadolabs.shared.generated.resources.studio_how_1
import wanadolabs.shared.generated.resources.studio_how_1_detail
import wanadolabs.shared.generated.resources.studio_how_2
import wanadolabs.shared.generated.resources.studio_how_2_detail
import wanadolabs.shared.generated.resources.studio_how_3
import wanadolabs.shared.generated.resources.studio_how_3_detail
import wanadolabs.shared.generated.resources.studio_how_4
import wanadolabs.shared.generated.resources.studio_how_4_detail
import wanadolabs.shared.generated.resources.studio_not_saved
import wanadolabs.shared.generated.resources.studio_save
import wanadolabs.shared.generated.resources.studio_save_changes
import wanadolabs.shared.generated.resources.studio_saved
import wanadolabs.shared.generated.resources.studio_sign_in_to_save
import wanadolabs.shared.generated.resources.studio_start_over
import wanadolabs.shared.generated.resources.studio_step_count
import wanadolabs.shared.generated.resources.studio_step_line
import wanadolabs.shared.generated.resources.studio_tested
import wanadolabs.shared.generated.resources.studio_try
import wanadolabs.shared.generated.resources.studio_your_lab

/**
 * The lab being made: until there is one, what will appear here (and, on a wide screen, how a lab
 * gets made); then its card, its steps, trying it, and saving it.
 */
@Composable
fun StudioResult(
    session: StudioSession,
    signedIn: Boolean,
    onSave: () -> Unit,
    onOpenLab: (String) -> Unit,
    onOpenAccount: () -> Unit,
) {
    val lab = session.lab
    PaddedCard {
        Eyebrow(stringResource(Res.string.studio_your_lab))
        if (lab == null) {
            EmptyStage(session.fieldId)
            return@PaddedCard
        }
        LabCardEditor(session)
        LabFacts(session, lab)
        lab.spec.steps.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Txt("${index + 1}", Type.label, Ink.brandDark)
                val name = step.label.ifBlank { step.kind }
                Txt(
                    if (step.say.isBlank()) name
                    else stringResource(Res.string.studio_step_line, name, step.say),
                    Type.caption,
                    Ink.ink2,
                    maxLines = 2,
                )
            }
        }
        // Saving (or signing in to save) is the card's one primary action; trying it is secondary.
        QuietButton(
            stringResource(Res.string.studio_try),
            { onOpenLab(userLabId(StudioSession.DRAFT_ID)) },
        )
        if (signedIn)
            PushButton(
                stringResource(
                    when {
                        session.savedId.isEmpty() -> Res.string.studio_save
                        session.unsaved -> Res.string.studio_save_changes
                        else -> Res.string.studio_saved
                    }
                ),
                onSave,
                enabled = !session.busy && (session.unsaved || session.savedId.isEmpty()),
            )
        else if (AppConfig.accountsEnabled)
            PushButton(stringResource(Res.string.studio_sign_in_to_save), onOpenAccount)
        session.saveMessage?.let { message ->
            Txt(message.resolve(), Type.caption, if (session.unsaved) Ink.bad else Ink.mintDark)
        }
        QuietButton(stringResource(Res.string.studio_start_over), { session.startOver() })
    }
}

/** What kind of lab it is, that it passed its test run, and whether it is saved. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabFacts(session: StudioSession, lab: AuthoredLab) {
    val steps = lab.spec.steps.size
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        Pill(pluralStringResource(Res.plurals.studio_step_count, steps, steps))
        Pill(stringResource(activityName(lab.spec.activity)))
        Pill(stringResource(Res.string.studio_tested), tone = Tone.Good)
        if (session.example) Pill(stringResource(Res.string.studio_example_tag))
        if (session.unsaved) Pill(stringResource(Res.string.studio_not_saved))
    }
}

private val HOW_IT_WORKS =
    listOf(
        Res.string.studio_how_1 to Res.string.studio_how_1_detail,
        Res.string.studio_how_2 to Res.string.studio_how_2_detail,
        Res.string.studio_how_3 to Res.string.studio_how_3_detail,
        Res.string.studio_how_4 to Res.string.studio_how_4_detail,
    )

/**
 * Before the first lab: Puff-Puff pointing at the space, and on a wide screen how labs are made.
 */
@Composable
private fun EmptyStage(fieldId: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Mascot(MascotPose.Point, POINTING_PUFF)
        Txt(stringResource(Res.string.studio_empty), Type.body, Ink.ink2, Modifier.weight(1f))
    }
    if (!LocalExpanded.current) return
    // On a wide screen the empty stage shows how a lab gets made, instead of a blank box.
    ArtThumb(
        WorkshopLook.forField(fieldId),
        Modifier.fillMaxWidth().height(STAGE),
        inset = Space.md,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
        HOW_IT_WORKS.forEachIndexed { index, (title, detail) ->
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                NumberBadge("${index + 1}", fill = Ink.goodLight, color = Ink.brand)
                Txt(stringResource(title), Type.bodyStrong)
                Txt(stringResource(detail), Type.caption, Ink.ink2)
            }
        }
    }
}

private val POINTING_PUFF = 64.dp
private val STAGE = 220.dp
