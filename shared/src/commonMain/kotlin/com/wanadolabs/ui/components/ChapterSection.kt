package com.wanadolabs.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.tile_chapter_done
import wanadolabs.shared.generated.resources.tile_lab_count

/**
 * One chapter laid out in full for a wide screen: its [eyebrow] ("CHAPTER 2"), title and [blurb],
 * how many of its labs are done, then every lab as a card. [labs] come in path order.
 */
@Composable
fun ChapterSection(
    eyebrow: String,
    title: String,
    labs: List<LabInfo>,
    progress: LabProgress,
    nextLabId: String?,
    onOpenLab: (String) -> Unit,
    modifier: Modifier = Modifier,
    blurb: String = "",
    titleStyle: TextStyle = Type.title,
) {
    val done = progress.doneIn(labs)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Eyebrow(eyebrow)
                Txt(title, titleStyle, modifier = Modifier.semantics { heading() })
                if (blurb.isNotBlank()) Txt(blurb, Type.caption, Ink.ink2)
            }
            Txt(
                chapterSummary(done, labs.size),
                Type.caption,
                if (done == labs.size) Ink.brand else Ink.ink2,
            )
        }
        LabGrid(labs, progress, nextLabId, onOpenLab)
    }
}

/** "6 labs" before the first is done, then "2 of 6 done". */
@Composable
fun chapterSummary(done: Int, total: Int): String =
    if (done == 0) pluralStringResource(Res.plurals.tile_lab_count, total, total)
    else stringResource(Res.string.tile_chapter_done, done, total)
