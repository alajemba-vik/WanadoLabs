package com.wanadolabs.ui.screens.pathway.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.ui.components.ExpandableHeader
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.GlyphIcon
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.LabNode
import com.wanadolabs.ui.components.NumberBadge
import com.wanadolabs.ui.components.StarRow
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.chapterSummary
import com.wanadolabs.ui.components.twoDigits
import com.wanadolabs.ui.screens.pathway.PathwayChapter
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Motion
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.utils.megabytes
import kotlin.time.Duration.Companion.milliseconds
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.pathway_download
import wanadolabs.shared.generated.resources.pathway_hide_labs
import wanadolabs.shared.generated.resources.pathway_open_lab
import wanadolabs.shared.generated.resources.pathway_replay_lab
import wanadolabs.shared.generated.resources.pathway_show_labs
import wanadolabs.shared.generated.resources.pathway_start

/**
 * A chapter as an accordion, for phones: its number, title and progress, opening onto its blurb,
 * its download size while not yet on the device, and its labs as one grouped list.
 */
@Composable
fun ChapterCard(
    chapter: PathwayChapter,
    expanded: Boolean,
    progress: LabProgress,
    download: Long,
    nextLabId: String?,
    onOpenLab: (String) -> Unit,
    onToggle: () -> Unit,
) {
    val labs = chapter.labs
    val done = progress.doneIn(labs)
    WorkshopCard(Modifier.fillMaxWidth().animateContentSize(Motion.tween(RESIZE))) {
        ExpandableHeader(
            expanded,
            onToggle,
            stringResource(
                if (expanded) Res.string.pathway_hide_labs else Res.string.pathway_show_labs
            ),
        ) {
            val allDone = done > 0 && done == labs.size
            NumberBadge(
                twoDigits(chapter.number),
                size = CHAPTER_BADGE,
                fill =
                    when {
                        allDone -> Ink.goodLight
                        labs.any { it.id == nextLabId } -> Ink.brandLight
                        else -> Ink.surfaceMuted
                    },
                color = Ink.brand,
                style = Type.formula,
                square = true,
                done = allDone,
            )
            Column(Modifier.weight(1f)) {
                Txt(chapter.info.title, Type.bodyStrong)
                Txt(chapterSummary(done, labs.size), Type.caption, Ink.muted)
            }
        }
        if (expanded) {
            Column(
                Modifier.fillMaxWidth()
                    .padding(start = Space.rowH, end = Space.rowH, bottom = Space.rowH),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Txt(chapter.info.blurb, Type.caption, Ink.ink2)
                if (download > 0)
                    Txt(
                        stringResource(Res.string.pathway_download, megabytes(download)),
                        Type.caption,
                        Ink.muted,
                    )
                // One grouped list with hairlines between rows, rather than a stack of separate
                // pills.
                Column(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(Dim.radiusMd))
                        .background(Ink.surface)
                ) {
                    labs.forEachIndexed { index, lab ->
                        if (index > 0) HairlineDivider(start = Space.md)
                        LabRow(lab, progress.stars(lab.id), lab.id == nextLabId, onOpenLab)
                    }
                }
            }
        }
    }
}

/** One lab in an open chapter: its node on the path, its title, and its stars or "Start". */
@Composable
private fun LabRow(lab: LabInfo, stars: Int, isNext: Boolean, onOpenLab: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = LAB_ROW)
            .background(if (isNext) Ink.selectedFill else Color.Transparent)
            .clickable(
                role = Role.Button,
                onClickLabel =
                    stringResource(
                        if (stars > 0) Res.string.pathway_replay_lab
                        else Res.string.pathway_open_lab
                    ),
            ) {
                onOpenLab(lab.id)
            }
            .padding(horizontal = Space.md, vertical = Space.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.inline),
    ) {
        LabNode(lab.order, stars > 0, isNext)
        Txt(lab.title, Type.bodyStrong, modifier = Modifier.weight(1f))
        when {
            stars > 0 -> StarRow(stars, STARS)
            isNext -> Txt(stringResource(Res.string.pathway_start), Type.caption, Ink.brand)
        }
        GlyphIcon(Glyph.ChevronRight, Dim.iconSm, if (isNext) Ink.brand else Ink.muted)
    }
}

private val RESIZE = 200.milliseconds
// The elements' own sizes: the chapter's number, a lab row's least height, its stars.
private val CHAPTER_BADGE = 32.dp
private val LAB_ROW = 48.dp
private val STARS = 17.dp
