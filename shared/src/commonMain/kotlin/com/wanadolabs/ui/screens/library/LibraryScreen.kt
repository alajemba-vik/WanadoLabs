package com.wanadolabs.ui.screens.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.wanadolabs.data.community.SavedCommunityLab
import com.wanadolabs.data.model.labId
import com.wanadolabs.navigation.showAddress
import com.wanadolabs.ui.components.ART_THUMB
import com.wanadolabs.ui.components.ArtThumb
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LocalBottomBarSpace
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.LocalTopLevel
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SegmentedSwitch
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopFixedPage
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.WorkshopLook
import com.wanadolabs.ui.components.rememberLabPicture
import com.wanadolabs.ui.components.savedLabTitle
import com.wanadolabs.ui.screens.community.COMMUNITY_SPLIT
import com.wanadolabs.ui.screens.community.CommunityCard
import com.wanadolabs.ui.screens.community.ExploreTab
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import com.wanadolabs.ui.theme.switchContent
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
import wanadolabs.shared.generated.resources.social_about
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
    /** Opens Lab Studio, where the learner makes a new lab; on phones Mine is its way in. */
    val onStudio: () -> Unit = {},
)

/**
 * The Library, one place for labs: Explore (labs other learners shared, with search and filters),
 * Mine (every lab the learner made, each once, with where it stands, and the way into Lab Studio)
 * and Saved (labs they saved from Explore). It opens on [start]; [initialLab] opens Explore on one
 * lab (a shared link).
 *
 * The title and the tabs stay still: choosing a tab turns only the content under them, as the
 * account form does, and the address bar follows the tab.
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
    var detailsOpen by rememberSaveable(initialLab) { mutableStateOf(initialLab != null) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val split = maxWidth >= COMMUNITY_SPLIT
        // On a phone one Explore lab takes the page, under its own title, without the tabs.
        val oneLab = tab == LibraryTab.EXPLORE && detailsOpen && !split
        val closesLab = oneLab && initialLab == null
        val sideways = LocalSideways.current
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = closesLab,
            onBackCompleted = { detailsOpen = false },
        )
        WorkshopFixedPage(
            header = {
                // One open lab is a step down from the Library, so it keeps its back button.
                CompositionLocalProvider(
                    LocalTopLevel provides (LocalTopLevel.current && !oneLab)
                ) {
                    WorkshopHeader(
                        stringResource(
                            if (oneLab) Res.string.social_about else Res.string.library_title
                        ),
                        { if (closesLab) detailsOpen = false else actions.onBack() },
                        trailing = {
                            // Held sideways, height is short: the tabs share the title's row.
                            if (sideways && !oneLab)
                                LibraryTabs(tab, Modifier.width(SIDEWAYS_TABS_WIDTH)) {
                                    tab = it
                                    showAddress(it.address)
                                }
                        },
                    )
                }
            }
        ) {
            if (!oneLab && !sideways) {
                LibraryTabs(tab, Modifier.fillMaxWidth()) {
                    tab = it
                    showAddress(it.address)
                }
                Spacer(Modifier.height(Space.section))
            }
            AnimatedContent(
                targetState = tab,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = { switchContent(targetState > initialState) },
                label = "library-tab",
            ) { shown ->
                if (shown == LibraryTab.EXPLORE)
                    ExploreTab(
                        split,
                        detailsOpen,
                        { detailsOpen = it },
                        actions.onPlayCommunity,
                        actions.onAccount,
                        actions.onChallenge,
                        initialLab,
                    )
                else OwnShelves(shown, model, actions)
            }
        }
    }
}

/** The tab's address, the same as its page's, so a reload or a shared address opens it. */
private val LibraryTab.address: String
    get() =
        when (this) {
            LibraryTab.EXPLORE -> "library"
            LibraryTab.MINE -> "library-mine"
            LibraryTab.SAVED -> "library-saved"
        }

/** Explore, Mine and Saved, under the title. */
@Composable
private fun LibraryTabs(tab: LibraryTab, modifier: Modifier, onTab: (LibraryTab) -> Unit) {
    SegmentedSwitch(LibraryTab.entries, tab, { stringResource(it.label()) }, onTab, modifier)
}

/** The tabs beside the title on a phone held sideways: room for three short words. */
private val SIDEWAYS_TABS_WIDTH = 360.dp

/** Mine or Saved ([shown]), scrolling under the tabs. */
@Composable
private fun OwnShelves(shown: LibraryTab, model: LibraryViewModel, actions: LibraryActions) {
    val state by model.state.collectAsStateWithLifecycle()
    val mine = shown == LibraryTab.MINE
    Column(
        Modifier.fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = Space.xl + LocalBottomBarSpace.current),
        verticalArrangement = Arrangement.spacedBy(Space.section),
    ) {
        if (mine) PushButton(stringResource(Res.string.library_open_studio), actions.onStudio)
        if (!state.signedIn) {
            // Signed out, the shelf is empty like any other: its picture, why, and signing in as
            // the second action under the tab's own (making a lab on Mine).
            EmptyShelf(
                if (mine) Illustration.LibraryCreated else Illustration.LibrarySaved,
                Res.string.library_sign_in_note,
            )
            QuietButton(stringResource(Res.string.social_sign_in), actions.onAccount)
            return@Column
        }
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
    val sideways = LocalSideways.current
    WorkshopArt(
        art,
        Modifier.fillMaxWidth()
            .padding(if (sideways) Space.sm else Space.lg)
            .heightIn(max = if (sideways) EMPTY_ART_SIDEWAYS else EMPTY_ART),
    )
    Txt(stringResource(words), Type.body, Ink.ink2, Modifier.fillMaxWidth(), TextAlign.Center)
}

private val EMPTY_ART = 144.dp

/** The empty shelf's picture on a phone held sideways, where height is short. */
private val EMPTY_ART_SIDEWAYS = 88.dp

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
