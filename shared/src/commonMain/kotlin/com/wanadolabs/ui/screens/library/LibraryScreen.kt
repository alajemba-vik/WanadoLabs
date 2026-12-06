package com.wanadolabs.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.community.CreatorSummary
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.Publication
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.community.SavedCommunityLab
import com.wanadolabs.data.model.labId
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.IconTile
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.NavigationRow
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SavedLabTile
import com.wanadolabs.ui.components.SegmentedSwitch
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopCard
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.illustration
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.screens.community.CommunityCard
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_created
import wanadolabs.shared.generated.resources.social_created_note
import wanadolabs.shared.generated.resources.social_creator_labs
import wanadolabs.shared.generated.resources.social_creator_learners
import wanadolabs.shared.generated.resources.social_creator_saves
import wanadolabs.shared.generated.resources.social_creator_stats
import wanadolabs.shared.generated.resources.social_edit_lab
import wanadolabs.shared.generated.resources.social_empty_library
import wanadolabs.shared.generated.resources.social_library
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_open_lab
import wanadolabs.shared.generated.resources.social_publications
import wanadolabs.shared.generated.resources.social_publish_approved
import wanadolabs.shared.generated.resources.social_publish_draft
import wanadolabs.shared.generated.resources.social_publish_pending
import wanadolabs.shared.generated.resources.social_publish_rejected
import wanadolabs.shared.generated.resources.social_publish_restricted
import wanadolabs.shared.generated.resources.social_publish_withdrawn
import wanadolabs.shared.generated.resources.social_published_link
import wanadolabs.shared.generated.resources.social_published_note
import wanadolabs.shared.generated.resources.social_remove
import wanadolabs.shared.generated.resources.social_saved_labs
import wanadolabs.shared.generated.resources.social_saved_note
import wanadolabs.shared.generated.resources.social_sign_in
import wanadolabs.shared.generated.resources.social_unavailable_lab

/**
 * My library: the labs the learner made, those they saved from Community, and those they shared,
 * one shelf at a time.
 */
@Composable
fun LibraryScreen(
    onBack: () -> Unit,
    onAccount: () -> Unit,
    onOwnLab: (String) -> Unit,
    onCommunityLab: (String) -> Unit,
    onEdit: (String) -> Unit,
    model: LibraryViewModel = koinViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    WorkshopPage(header = { WorkshopHeader(stringResource(Res.string.social_library), onBack) }) {
        if (!state.signedIn) {
            PushButton(stringResource(Res.string.social_sign_in), onAccount)
            return@WorkshopPage
        }
        SegmentedSwitch(
            LibrarySection.entries,
            state.section,
            { stringResource(it.label()) },
            model::select,
            Modifier.fillMaxWidth(),
        )
        ShelfHeader(state.section)
        SocialProblem(state.problem, state.loading, model::refresh)
        when (state.section) {
            LibrarySection.CREATED ->
                Shelf(state.created, state.loading) { lab ->
                    SavedLabTile(lab, model.stars(lab.labId), onOwnLab)
                    LinkButton(
                        stringResource(Res.string.social_edit_lab),
                        { onEdit(lab.id) },
                        style = Type.captionStrong,
                    )
                }
            LibrarySection.SAVED ->
                Shelf(state.saved, state.loading) { saved ->
                    SavedLab(saved, state, model, onCommunityLab)
                }
            LibrarySection.PUBLISHED ->
                Shelf(state.published, state.loading) { item ->
                    PublishedLab(item, onEdit, onCommunityLab)
                }
        }
        if (state.next != null && !state.loading)
            QuietButton(stringResource(Res.string.social_more), model::more)
    }
}

/** The open shelf's picture and what it holds. */
@Composable
private fun ShelfHeader(section: LibrarySection) {
    PaddedCard(tint = section.tint(), padding = Space.md) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WorkshopArt(section.art(), Modifier.size(LIBRARY_ART))
            Txt(stringResource(section.note()), Type.body, Ink.ink2, Modifier.weight(1f))
        }
    }
}

@Composable
private fun <T> Shelf(
    items: List<T>,
    loading: Boolean,
    item: @Composable (T) -> Unit,
) {
    if (items.isEmpty() && !loading)
        Txt(stringResource(Res.string.social_empty_library), Type.body, Ink.ink2)
    items.forEach { item(it) }
}

/** A saved community lab, or a note that it can't be opened any more, with a way to remove it. */
@Composable
private fun SavedLab(
    saved: SavedCommunityLab,
    state: LibraryUiState,
    model: LibraryViewModel,
    onCommunityLab: (String) -> Unit,
) {
    val lab = saved.lab
    if (lab != null) {
        CommunityCard(lab, state.authors[lab.authorId]) { onCommunityLab(lab.id) }
        return
    }
    PaddedCard {
        Txt(stringResource(Res.string.social_unavailable_lab), Type.body)
        QuietButton(
            stringResource(Res.string.social_remove),
            { model.remove(saved.labId) },
            enabled = !state.loading,
        )
    }
}

/** A lab the learner shared, with where it stands (shared by link, in review, published...). */
@Composable
private fun PublishedLab(
    item: Publication,
    onEdit: (String) -> Unit,
    onCommunityLab: (String) -> Unit,
) {
    PaddedCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            WorkshopArt(item.listing.artwork.illustration(), Modifier.size(LIBRARY_ART))
            Column(Modifier.weight(1f)) {
                Txt(item.listing.title, Type.bodyStrong)
                Txt(stringResource(item.status.label(item.visibility)), Type.caption, Ink.ink2)
                Txt(item.listing.summary, Type.caption, Ink.ink2, maxLines = 2)
            }
        }
        QuietButton(stringResource(Res.string.social_edit_lab), { onEdit(item.sourceLabId) })
        if (item.linkWorks)
            LinkButton(stringResource(Res.string.social_open_lab), { onCommunityLab(item.id) })
    }
}

/** Profile's way into the library. */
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

private val LIBRARY_ART = 64.dp

private fun LibrarySection.art() =
    when (this) {
        LibrarySection.CREATED -> Illustration.LibraryCreated
        LibrarySection.SAVED -> Illustration.LibrarySaved
        LibrarySection.PUBLISHED -> Illustration.LibraryPublished
    }

private fun LibrarySection.tint() =
    when (this) {
        LibrarySection.CREATED -> Ink.brandLight
        LibrarySection.SAVED -> Ink.mintLight
        LibrarySection.PUBLISHED -> Ink.canvasWarm
    }

private fun LibrarySection.label() =
    when (this) {
        LibrarySection.CREATED -> Res.string.social_created
        LibrarySection.SAVED -> Res.string.social_saved_labs
        LibrarySection.PUBLISHED -> Res.string.social_publications
    }

private fun LibrarySection.note() =
    when (this) {
        LibrarySection.CREATED -> Res.string.social_created_note
        LibrarySection.SAVED -> Res.string.social_saved_note
        LibrarySection.PUBLISHED -> Res.string.social_published_note
    }

/** Where a shared lab stands, as its author reads it; never "published" before review says so. */
fun PublicationStatus.label(visibility: LabVisibility): StringResource =
    when (this) {
        PublicationStatus.DRAFT ->
            if (visibility == LabVisibility.UNLISTED) Res.string.social_published_link
            else Res.string.social_publish_draft
        PublicationStatus.PENDING_VALIDATION,
        PublicationStatus.PENDING_MODERATION -> Res.string.social_publish_pending
        PublicationStatus.PUBLISHED -> Res.string.social_publish_approved
        PublicationStatus.REJECTED -> Res.string.social_publish_rejected
        PublicationStatus.WITHDRAWN -> Res.string.social_publish_withdrawn
        PublicationStatus.RESTRICTED -> Res.string.social_publish_restricted
    }
