package com.wanadolabs.ui.screens.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.community.SavedCommunityLab
import com.wanadolabs.data.model.labId
import com.wanadolabs.ui.components.ART_THUMB
import com.wanadolabs.ui.components.ArtThumb
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SegmentedSwitch
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.WorkshopPage
import com.wanadolabs.ui.components.rememberLabPicture
import com.wanadolabs.ui.components.savedLabTitle
import com.wanadolabs.ui.screens.community.CommunityCard
import com.wanadolabs.ui.screens.community.CommunityScreen
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.library_lab_page
import wanadolabs.shared.generated.resources.library_mine_empty
import wanadolabs.shared.generated.resources.library_mine_note
import wanadolabs.shared.generated.resources.library_open_studio
import wanadolabs.shared.generated.resources.library_saved_empty
import wanadolabs.shared.generated.resources.library_saved_note
import wanadolabs.shared.generated.resources.library_sign_in_note
import wanadolabs.shared.generated.resources.library_title
import wanadolabs.shared.generated.resources.social_edit_lab
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_remove
import wanadolabs.shared.generated.resources.social_sign_in
import wanadolabs.shared.generated.resources.social_unavailable_lab
import wanadolabs.shared.generated.resources.studio_play

/** Where the Library leads: back, signing in, playing, editing and opening labs, challenges. */
class LibraryActions(
    val onBack: () -> Unit,
    val onAccount: () -> Unit,
    /** Plays one of the learner's own labs on the bench. */
    val onOwnLab: (String) -> Unit,
    /** Opens a community lab's page in Explore. */
    val onCommunityLab: (String) -> Unit,
    /** Opens one of the learner's labs in Lab Studio. */
    val onEdit: (String) -> Unit,
    /** Plays a community lab on the bench. */
    val onPlayCommunity: (String) -> Unit,
    val onChallenge: (String) -> Unit,
    /** Moves to another tab's own page, so the address names the tab shown. */
    val onTab: (LibraryTab) -> Unit = {},
    /** Opens Lab Studio, where the learner makes a new lab; on phones Mine is its way in. */
    val onStudio: () -> Unit = {},
)

/**
 * The Library, one place for labs: Explore (labs other learners shared, with search and filters),
 * Mine (every lab the learner made, each once, with where it stands) and Saved (labs they saved
 * from Explore). It opens on [start]; [initialLab] opens Explore on one lab (a shared link).
 */
@Composable
fun LibraryScreen(
    start: LibraryTab,
    actions: LibraryActions,
    initialLab: String? = null,
    model: LibraryViewModel = koinViewModel(),
) {
    var tab by rememberSaveable(start) { mutableStateOf(start) }
    LaunchedEffect(tab) { model.select(tab) }
    val tabs =
        @Composable {
            LibraryTabs(tab) {
                tab = it
                actions.onTab(it)
            }
        }
    if (tab == LibraryTab.EXPLORE)
        CommunityScreen(
            actions.onBack,
            actions.onPlayCommunity,
            actions.onAccount,
            actions.onChallenge,
            initialLab,
            tabs = tabs,
        )
    else OwnShelves(model, actions, tabs)
}

/** Explore, Mine and Saved, at the top of each tab. */
@Composable
private fun LibraryTabs(tab: LibraryTab, onTab: (LibraryTab) -> Unit) {
    SegmentedSwitch(
        LibraryTab.entries,
        tab,
        { stringResource(it.label()) },
        onTab,
        Modifier.fillMaxWidth(),
    )
}

/** Mine or Saved, under the tabs. */
@Composable
private fun OwnShelves(
    model: LibraryViewModel,
    actions: LibraryActions,
    tabs: @Composable () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    WorkshopPage(
        // The tabs sit with the title, across the page as on Explore, so switching keeps them put.
        header = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.section)) {
                WorkshopHeader(stringResource(Res.string.library_title), actions.onBack)
                tabs()
            }
        }
    ) {
        if (state.tab == LibraryTab.MINE)
            PushButton(stringResource(Res.string.library_open_studio), actions.onStudio)
        if (!state.signedIn) {
            Txt(stringResource(Res.string.library_sign_in_note), Type.body, Ink.ink2)
            PushButton(stringResource(Res.string.social_sign_in), actions.onAccount)
            return@WorkshopPage
        }
        val mine = state.tab == LibraryTab.MINE
        Txt(
            stringResource(
                if (mine) Res.string.library_mine_note else Res.string.library_saved_note
            ),
            Type.caption,
            Ink.ink2,
        )
        SocialProblem(state.problem, state.loading, model::refresh)
        if (mine) {
            if (state.mine.isEmpty() && !state.loading)
                EmptyShelf(Illustration.LibraryCreated, Res.string.library_mine_empty)
            state.mine.forEach { MineRow(it, actions) }
        } else {
            if (state.saved.isEmpty() && !state.loading)
                EmptyShelf(Illustration.LibrarySaved, Res.string.library_saved_empty)
            state.saved.forEach { SavedLab(it, state, model, actions.onCommunityLab) }
            if (state.next != null && !state.loading)
                QuietButton(stringResource(Res.string.social_more), model::more)
        }
    }
}

/** An empty tab: its picture and where its labs come from. */
@Composable
private fun EmptyShelf(art: Illustration, words: StringResource) {
    WorkshopArt(art, Modifier.fillMaxWidth().padding(Space.lg).heightIn(max = EMPTY_ART))
    Txt(stringResource(words), Type.body, Ink.ink2, Modifier.fillMaxWidth(), TextAlign.Center)
}

private val EMPTY_ART = 144.dp

/**
 * One of the learner's labs: its picture, title and status chips, then playing it, editing it in
 * Lab Studio and, while its link works, its page in Explore.
 */
@Composable
private fun MineRow(entry: MineEntry, actions: LibraryActions) {
    val lab = entry.lab
    val publication = entry.publication
    val field = lab?.field ?: publication?.listing?.workshop?.fieldId.orEmpty()
    PaddedCard(padding = Space.md) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtThumb(
                WorkshopLook.forField(field),
                Modifier.size(ART_THUMB),
                rememberLabPicture(lab?.picture.orEmpty()),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Txt(
                    lab?.let { savedLabTitle(it) } ?: publication?.listing?.title.orEmpty(),
                    Type.bodyStrong,
                    maxLines = 2,
                )
                MineChips(entry.status, entry.olderVersionShared)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            if (lab != null) {
                QuietButton(
                    stringResource(Res.string.studio_play),
                    { actions.onOwnLab(lab.labId) },
                    Modifier.weight(1f),
                )
                QuietButton(
                    stringResource(Res.string.social_edit_lab),
                    { actions.onEdit(lab.id) },
                    Modifier.weight(1f),
                )
            }
            if (publication?.linkWorks == true)
                QuietButton(
                    stringResource(Res.string.library_lab_page),
                    { actions.onCommunityLab(publication.id) },
                    Modifier.weight(1f),
                )
        }
    }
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
