package com.wanadolabs.ui.screens.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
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
import com.wanadolabs.ui.components.CenteredState
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.HairlineDivider
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.LocalBottomBarSpace
import com.wanadolabs.ui.components.LocalExpanded
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.LocalTopLevel
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SegmentedSwitch
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Tone
import com.wanadolabs.ui.components.Txt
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
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.library_detail_title
import wanadolabs.shared.generated.resources.library_lab_page
import wanadolabs.shared.generated.resources.library_older_version
import wanadolabs.shared.generated.resources.library_saved_note
import wanadolabs.shared.generated.resources.library_title
import wanadolabs.shared.generated.resources.library_your_labs
import wanadolabs.shared.generated.resources.sidebar_studio
import wanadolabs.shared.generated.resources.social_edit_lab
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_remove
import wanadolabs.shared.generated.resources.social_unavailable_lab
import wanadolabs.shared.generated.resources.studio_play
import wanadolabs.shared.generated.resources.tile_lab_count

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
        val split =
            maxWidth >= COMMUNITY_SPLIT * maxOf(1f, LocalDensity.current.fontScale / 1.3f) &&
                maxHeight >= 480.dp
        // On a phone one Explore lab takes the page, under its own title, without the tabs.
        val oneLab = tab == LibraryTab.EXPLORE && detailsOpen && !split
        val closesLab = oneLab && initialLab == null
        val sideways = LocalSideways.current
        val inlineTabs =
            (sideways || LocalExpanded.current) &&
                maxWidth >= INLINE_TABS_MIN &&
                LocalDensity.current.fontScale <= INLINE_TABS_SCALE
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
                            if (oneLab) Res.string.library_detail_title
                            else Res.string.library_title
                        ),
                        { if (closesLab) detailsOpen = false else actions.onBack() },
                        groupTrailing = inlineTabs && !oneLab,
                        trailing = {
                            // Held sideways, height is short: the tabs share the title's row.
                            if (inlineTabs && !oneLab)
                                LibraryTabs(
                                    tab,
                                    Modifier.width(SIDEWAYS_TABS_WIDTH),
                                ) {
                                    tab = it
                                    showAddress(it.address)
                                }
                        },
                    )
                }
            }
        ) {
            if (!oneLab && !inlineTabs) {
                val tabsModifier =
                    if (LocalExpanded.current)
                        Modifier.widthIn(max = SIDEWAYS_TABS_WIDTH).fillMaxWidth()
                    else Modifier.fillMaxWidth()
                LibraryTabs(tab, tabsModifier) {
                    tab = it
                    showAddress(it.address)
                }
            }
            AnimatedContent(
                targetState = tab,
                modifier =
                    Modifier.weight(1f)
                        .fillMaxWidth()
                        .padding(top = if (!oneLab && !inlineTabs) Space.md else Space.xs),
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
                else
                    OwnShelves(shown, model, actions) {
                        tab = LibraryTab.EXPLORE
                        showAddress(tab.address)
                    }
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

/** The tabs sit with the title when the content viewport has enough room. */
private val SIDEWAYS_TABS_WIDTH = 324.dp
private val INLINE_TABS_MIN = 720.dp
private const val INLINE_TABS_SCALE = 1.3f

/** Mine or Saved, with a centred empty state or a scrollable shelf of actual labs. */
@Composable
private fun OwnShelves(
    shown: LibraryTab,
    model: LibraryViewModel,
    actions: LibraryActions,
    onExplore: () -> Unit,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val mine = shown == LibraryTab.MINE
    val hasLabs = if (mine) state.mine.isNotEmpty() else state.saved.isNotEmpty()
    if (state.signedIn && state.tab != shown) {
        CenteredState { SocialProblem(null, true, null) }
        return
    }
    if (!state.signedIn || (!hasLabs && !state.loading && state.problem == null)) {
        LibraryEmpty(shown, state.signedIn, actions, onExplore)
        return
    }
    if (!hasLabs) {
        CenteredState { LabsProblem(state.problem, state.loading, model::refresh) }
        return
    }
    val scale = maxOf(1f, LocalDensity.current.fontScale / 1.3f)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(SHELF_CARD_MIN * scale),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = Space.xl + LocalBottomBarSpace.current),
        horizontalArrangement = Arrangement.spacedBy(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            ShelfHeading(mine, if (mine) state.mine.size else state.saved.size, actions)
        }
        if (mine) items(state.mine, key = { "mine-${it.id}" }) { MineRow(it, actions) }
        else
            items(state.saved, key = { "saved-${it.labId}" }) {
                SavedLab(it, state, model, actions.onCommunityLab)
            }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                SocialProblem(state.problem, state.loading, model::refresh)
                if (!mine && state.next != null && !state.loading && state.problem == null)
                    QuietButton(stringResource(Res.string.social_more), model::more)
            }
        }
    }
}

@Composable
private fun ShelfHeading(mine: Boolean, count: Int, actions: LibraryActions) {
    if (!mine) {
        Txt(stringResource(Res.string.library_saved_note), Type.body, Ink.ink2)
        return
    }
    // Mine: what it holds and how many, with the way into Lab Studio beside it.
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt(stringResource(Res.string.library_your_labs), Type.bodyStrong)
            Txt(
                pluralStringResource(Res.plurals.tile_lab_count, count, count),
                Type.caption,
                Ink.ink2,
            )
        }
        PushButton(
            stringResource(Res.string.sidebar_studio),
            actions.onStudio,
            fillOnCompact = false,
        )
    }
}

private val SHELF_CARD_MIN = 320.dp

/**
 * One of the learner's labs: its picture, title, workshop and status, then, under a hairline, Play
 * and Edit (in Lab Studio) and, while its link works, its page in Explore.
 */
@Composable
private fun MineRow(entry: MineEntry, actions: LibraryActions) {
    val lab = entry.lab
    val publication = entry.publication
    val field = lab?.field ?: publication?.listing?.workshop?.fieldId.orEmpty()
    val look = WorkshopLook.forField(field)
    PaddedCard(padding = Space.md, spacing = Space.sm) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArtThumb(look, Modifier.size(ART_THUMB), rememberLabPicture(lab?.picture.orEmpty()))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Txt(
                    lab?.let { savedLabTitle(it) } ?: publication?.listing?.title.orEmpty(),
                    Type.bodyStrong,
                    maxLines = 2,
                )
                MineLine(look.title(""), entry.status, entry.olderVersionShared)
            }
        }
        HairlineDivider(start = 0.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (lab != null) {
                LinkButton(
                    stringResource(Res.string.studio_play),
                    { actions.onOwnLab(lab.labId) },
                    style = Type.captionStrong,
                    leading = Glyph.Play,
                )
                LinkButton(
                    stringResource(Res.string.social_edit_lab),
                    { actions.onEdit(lab.id) },
                    style = Type.captionStrong,
                    leading = Glyph.Pencil,
                )
            }
            Spacer(Modifier.weight(1f))
            if (publication?.linkWorks == true)
                LinkButton(
                    stringResource(Res.string.library_lab_page),
                    { actions.onCommunityLab(publication.id) },
                    style = Type.captionStrong,
                    trailing = Glyph.External,
                )
        }
    }
}

/** "Electronics · Published": the lab's workshop, then where it stands in its own colour. */
@Composable
private fun MineLine(workshop: String, status: MineStatus, olderVersionShared: Boolean) {
    val color =
        when (status.tone()) {
            Tone.Good -> Ink.mintDark
            Tone.Bad -> Ink.bad
            Tone.Warm -> Ink.brandDark
            else -> Ink.ink2
        }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (workshop.isNotEmpty()) Txt("$workshop · ", Type.caption, Ink.ink2)
        Txt(stringResource(status.label()), Type.caption, color)
        if (olderVersionShared)
            Txt(
                " · " + stringResource(Res.string.library_older_version),
                Type.caption,
                Ink.brandDark,
            )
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
