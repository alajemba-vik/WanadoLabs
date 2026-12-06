package com.wanadolabs.ui.screens.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.community.CreatorSummary
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.model.labId
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.screens.community.CommunityCard
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

/** A profile entry with artwork specific to the library, not the lab completion reward. */
@Composable
fun LibraryEntry(onOpen: () -> Unit) {
    PaddedCard(Modifier.clickable(role = Role.Button, onClick = onOpen)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphIcon(Glyph.Bookmark, LIBRARY_ART / 2, Ink.brand)
            Txt(
                stringResource(Res.string.social_library),
                Type.title,
                modifier = Modifier.weight(1f),
            )
            GlyphIcon(Glyph.ChevronRight)
        }
    }
}

/** Real creator counts; no invented totals or popularity rewards. */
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

/** Library sections are real collections, with an independent visual identity for each. */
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
    WorkshopPage(
        header = {
            WorkshopHeader(stringResource(Res.string.social_library), onBack)
        }
    ) {
        if (!state.signedIn) {
            PushButton(stringResource(Res.string.social_sign_in), onAccount)
            return@WorkshopPage
        }
        LibrarySection.entries.forEach { section ->
            val selected = section == state.section
            PaddedCard(
                Modifier.clickable(role = Role.Tab) { model.select(section) },
                tint = if (selected) section.tint() else Ink.surface,
                padding = Space.md,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WorkshopArt(section.art(), Modifier.size(LIBRARY_ART))
                    Column(Modifier.weight(1f)) {
                        Txt(stringResource(section.label()), Type.bodyStrong)
                        Txt(stringResource(section.note()), Type.caption, Ink.ink2)
                    }
                    GlyphIcon(if (selected) Glyph.Check else Glyph.ChevronRight)
                }
            }
        }
        SocialProblem(state.problem, state.loading, model::refresh)
        when (state.section) {
            LibrarySection.CREATED -> {
                if (state.created.isEmpty() && !state.loading) EmptyShelf()
                state.created.forEach { lab ->
                    SavedLabTile(lab, model.stars(lab.labId), onOwnLab)
                    LinkButton(
                        stringResource(Res.string.social_edit_lab),
                        { onEdit(lab.id) },
                        style = Type.captionStrong,
                    )
                }
            }
            LibrarySection.SAVED -> {
                if (state.saved.isEmpty() && !state.loading) EmptyShelf()
                state.saved.forEach { saved ->
                    val lab = saved.lab
                    if (lab != null)
                        CommunityCard(lab, state.authors[lab.authorId]) {
                            onCommunityLab(lab.id)
                        }
                    else
                        PaddedCard {
                            Txt(stringResource(Res.string.social_unavailable_lab), Type.body)
                            QuietButton(
                                stringResource(Res.string.social_remove),
                                { model.remove(saved.labId) },
                                enabled = !state.loading,
                            )
                        }
                }
            }
            LibrarySection.PUBLISHED -> {
                if (state.published.isEmpty() && !state.loading) EmptyShelf()
                state.published.forEach { item ->
                    PaddedCard {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(Space.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            WorkshopArt(
                                item.listing.artwork.illustration(),
                                Modifier.size(LIBRARY_ART),
                            )
                            Column(Modifier.weight(1f)) {
                                Txt(item.listing.title, Type.bodyStrong)
                                Txt(
                                    stringResource(item.status.label(item.visibility)),
                                    Type.caption,
                                    Ink.ink2,
                                )
                                Txt(item.listing.summary, Type.caption, Ink.ink2, maxLines = 2)
                            }
                        }
                        QuietButton(
                            stringResource(Res.string.social_edit_lab),
                            { onEdit(item.sourceLabId) },
                        )
                        if (item.linkWorks)
                            LinkButton(
                                stringResource(Res.string.social_open_lab),
                                { onCommunityLab(item.id) },
                            )
                    }
                }
            }
        }
        if (state.next != null && !state.loading)
            QuietButton(stringResource(Res.string.social_more), model::more)
    }
}

@Composable
private fun EmptyShelf() = Txt(stringResource(Res.string.social_empty_library), Type.body, Ink.ink2)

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

/** Publication wording reflects review and access, not an optimistic success label. */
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
