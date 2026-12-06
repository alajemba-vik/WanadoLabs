package com.wanadolabs.ui.screens.pathway.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.fields.hardware.HardwareField
import com.wanadolabs.ui.components.Eyebrow
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopAction
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.mascot.Mascot
import com.wanadolabs.ui.mascot.MascotPose
import com.wanadolabs.ui.screens.pathway.PathwayUiState
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.safety_intro_chapter
import wanadolabs.shared.generated.resources.safety_intro_complete
import wanadolabs.shared.generated.resources.safety_intro_description
import wanadolabs.shared.generated.resources.safety_intro_revisit
import wanadolabs.shared.generated.resources.safety_intro_start
import wanadolabs.shared.generated.resources.safety_intro_title

/** An actual practice lab, kept outside scored workshop completion and competitions. */
@Composable
internal fun SafetyIntroCard(
    fieldId: String,
    lab: LabInfo,
    state: PathwayUiState,
    onOpenLab: (String) -> Unit,
) {
    val hardware = fieldId == HardwareField.ID
    PaddedCard(tint = if (hardware) Ink.mintLight else Ink.canvasWarm) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.inline),
        ) {
            Box(Modifier.size(ART_SIZE)) {
                WorkshopArt(
                    if (hardware) Illustration.SafetyHardware else Illustration.SafetyElectronics,
                    Modifier.matchParentSize(),
                )
                if (state.puffPuffOn)
                    Mascot(
                        MascotPose.Point,
                        PUFF_SIZE,
                        Modifier.align(Alignment.BottomEnd),
                    )
            }
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                Eyebrow(stringResource(Res.string.safety_intro_chapter))
                Txt(stringResource(Res.string.safety_intro_title), Type.title)
                Txt(stringResource(Res.string.safety_intro_description), Type.caption, Ink.ink2)
                if (state.safetyComplete)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        GlyphIcon(Glyph.Check, color = Ink.mintDark)
                        Txt(
                            stringResource(Res.string.safety_intro_complete),
                            Type.captionStrong,
                            Ink.mintDark,
                        )
                    }
            }
        }
        if (state.safetyComplete)
            QuietButton(
                stringResource(Res.string.safety_intro_revisit),
                { onOpenLab(lab.id) },
                Modifier.fillMaxWidth(),
            )
        else
            WorkshopAction(
                stringResource(Res.string.safety_intro_start),
                { onOpenLab(lab.id) },
                Modifier.fillMaxWidth(),
            )
    }
}

private val ART_SIZE = 96.dp
private val PUFF_SIZE = 35.dp
