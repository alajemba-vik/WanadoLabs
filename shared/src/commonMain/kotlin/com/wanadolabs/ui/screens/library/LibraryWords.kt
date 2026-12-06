package com.wanadolabs.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.wanadolabs.data.community.CreatorSummary
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.IconTile
import com.wanadolabs.ui.components.NavigationRow
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.Tone
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.library_explore
import wanadolabs.shared.generated.resources.library_mine
import wanadolabs.shared.generated.resources.library_saved
import wanadolabs.shared.generated.resources.library_status_draft
import wanadolabs.shared.generated.resources.library_status_link_only
import wanadolabs.shared.generated.resources.social_creator_labs
import wanadolabs.shared.generated.resources.social_creator_learners
import wanadolabs.shared.generated.resources.social_creator_saves
import wanadolabs.shared.generated.resources.social_creator_stats
import wanadolabs.shared.generated.resources.social_library
import wanadolabs.shared.generated.resources.social_publish_approved
import wanadolabs.shared.generated.resources.social_publish_pending
import wanadolabs.shared.generated.resources.social_publish_rejected
import wanadolabs.shared.generated.resources.social_publish_restricted
import wanadolabs.shared.generated.resources.social_publish_withdrawn

internal fun LibraryTab.label(): StringResource =
    when (this) {
        LibraryTab.EXPLORE -> Res.string.library_explore
        LibraryTab.MINE -> Res.string.library_mine
        LibraryTab.SAVED -> Res.string.library_saved
    }

/** Where a lab stands, as its author reads it; never "published" before review says so. */
fun MineStatus.label(): StringResource =
    when (this) {
        MineStatus.DRAFT -> Res.string.library_status_draft
        MineStatus.LINK_ONLY -> Res.string.library_status_link_only
        MineStatus.IN_REVIEW -> Res.string.social_publish_pending
        MineStatus.PUBLISHED -> Res.string.social_publish_approved
        MineStatus.NOT_APPROVED -> Res.string.social_publish_rejected
        MineStatus.WITHDRAWN -> Res.string.social_publish_withdrawn
        MineStatus.UNAVAILABLE -> Res.string.social_publish_restricted
    }

/** A status chip's tone: good once listed, warm while waiting, plum when refused, else quiet. */
fun MineStatus.tone(): Tone =
    when (this) {
        MineStatus.PUBLISHED -> Tone.Good
        MineStatus.IN_REVIEW -> Tone.Warm
        MineStatus.NOT_APPROVED,
        MineStatus.UNAVAILABLE -> Tone.Bad
        MineStatus.DRAFT,
        MineStatus.LINK_ONLY,
        MineStatus.WITHDRAWN -> Tone.Quiet
    }

/** Profile's way into the Library's Mine tab. */
@Composable
fun LibraryEntry(onOpen: () -> Unit) {
    WorkshopCard(Modifier.fillMaxWidth()) {
        NavigationRow(
            stringResource(Res.string.social_library),
            onOpen,
            leading = { IconTile(Glyph.Bookmark, Ink.brand) },
        )
    }
}

/** What the learner's shared labs have done: real counts from the server, nothing invented. */
@Composable
fun CreatorSummaryCard(summary: CreatorSummary) {
    PaddedCard(tint = Ink.canvasWarm) {
        Txt(stringResource(Res.string.social_creator_stats), Type.title)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            listOf(
                    summary.totals.publishedLabs to Res.string.social_creator_labs,
                    summary.totals.learners to Res.string.social_creator_learners,
                    summary.totals.saves to Res.string.social_creator_saves,
                )
                .forEach { (value, label) ->
                    Column(Modifier.weight(1f)) {
                        Txt(value.toString(), Type.number)
                        Txt(stringResource(label), Type.caption, Ink.ink2)
                    }
                }
        }
    }
}
