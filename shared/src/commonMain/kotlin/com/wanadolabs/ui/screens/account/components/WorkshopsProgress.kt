package com.wanadolabs.ui.screens.account.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.wanadolabs.core.lab.LabRunner
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.ui.components.ART_THUMB
import com.wanadolabs.ui.components.ArtThumb
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.LabCompletion
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.account_stars_of
import wanadolabs.shared.generated.resources.account_workshop_progress

/**
 * How far the learner is in each workshop, with the stars earned there: one card whose header row
 * opens and closes it, then one row per workshop below hairlines.
 */
@Composable
fun WorkshopsProgress(workshops: List<WorkshopInfo>, progress: LabProgress) {
    if (workshops.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Txt(stringResource(Res.string.account_workshop_progress), Type.title)
        WorkshopCard(Modifier.fillMaxWidth()) {
            workshops.forEachIndexed { index, workshop ->
                if (index > 0) HairlineDivider()
                WorkshopRow(workshop, progress)
            }
        }
    }
}

@Composable
private fun WorkshopRow(workshop: WorkshopInfo, progress: LabProgress) {
    val look = WorkshopLook.forField(workshop.id)
    val labs = workshop.labs
    val stars = labs.sumOf { progress.stars(it.id) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Space.rowH, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        ArtThumb(look, Modifier.size(ART_THUMB))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Space.xs),
            ) {
                Txt(look.title(workshop.title), Type.bodyStrong, modifier = Modifier.weight(1f))
                Txt(
                    stringResource(
                        Res.string.account_stars_of,
                        stars,
                        labs.size * LabRunner.MAX_STARS,
                    ),
                    Type.caption,
                    Ink.glowDark,
                )
                GlyphIcon(Glyph.Star, STAR, Ink.glowDark)
            }
            LabCompletion(progress.doneIn(labs), labs.size, Modifier.fillMaxWidth())
        }
    }
}

/** The star icon's own size beside the count. */
private val STAR = 12.dp
