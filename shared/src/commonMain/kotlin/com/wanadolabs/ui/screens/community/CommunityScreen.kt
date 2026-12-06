package com.wanadolabs.ui.screens.community

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.wanadolabs.ui.components.Chip
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.WorkshopFixedPage
import com.wanadolabs.ui.components.WorkshopHeader
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.library_title
import wanadolabs.shared.generated.resources.social_about
import wanadolabs.shared.generated.resources.social_all
import wanadolabs.shared.generated.resources.social_blocked_author
import wanadolabs.shared.generated.resources.social_community_empty
import wanadolabs.shared.generated.resources.social_electronics
import wanadolabs.shared.generated.resources.social_filter_empty
import wanadolabs.shared.generated.resources.social_hardware
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_next
import wanadolabs.shared.generated.resources.social_no_matches
import wanadolabs.shared.generated.resources.social_popular
import wanadolabs.shared.generated.resources.social_position
import wanadolabs.shared.generated.resources.social_previous
import wanadolabs.shared.generated.resources.social_search
import wanadolabs.shared.generated.resources.social_undo

/**
 * The Library's Explore tab (the community): labs other learners shared, with search and filters,
 * under the Library's [tabs]. Where there is room the list and the open lab sit side by side; on a
 * phone the lab opens over the list, with previous and next to browse without going back.
 * [initialLab] opens straight on one lab (a shared link).
 */
@Composable
fun CommunityScreen(
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    onAccount: () -> Unit,
    onChallenge: (String) -> Unit,
    initialLab: String? = null,
    tabs: @Composable () -> Unit = {},
    viewModel: CommunityViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var detailsOpen by rememberSaveable(initialLab) { mutableStateOf(initialLab != null) }
    val listState = rememberLazyListState()
    val actions =
        remember(onPlay, onAccount, onChallenge) {
            CommunityActions(onPlay, onAccount, onChallenge)
        }
    LaunchedEffect(initialLab, viewModel.signedIn) {
        (initialLab ?: state.selectedId)?.let { viewModel.select(it, force = true) }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val split = maxWidth >= COMMUNITY_SPLIT
        val showDetail = detailsOpen || split
        LaunchedEffect(split, state.cards, state.selectedId) {
            if (split && state.selectedId == null && state.cards.isNotEmpty())
                viewModel.select(state.cards.first().id)
        }
        val close = {
            if (!split && detailsOpen && initialLab == null) detailsOpen = false else onBack()
        }
        NavigationBackHandler(
            rememberNavigationEventState(NavigationEventInfo.None),
            isBackEnabled = !split && detailsOpen && initialLab == null,
            onBackCompleted = { detailsOpen = false },
        )
        WorkshopFixedPage(
            header = {
                WorkshopHeader(
                    stringResource(
                        if (showDetail && !split) Res.string.social_about
                        else Res.string.library_title
                    ),
                    close,
                )
            }
        ) {
            // The Library's tabs, except over one lab's page on a phone.
            if (split || !showDetail) {
                tabs()
                Spacer(Modifier.height(Space.section))
            }
            val select: (String) -> Unit = {
                viewModel.select(it)
                detailsOpen = true
            }
            if (split)
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(Space.lg),
                ) {
                    CommunityList(
                        state,
                        listState,
                        viewModel,
                        select,
                        Modifier.weight(1f - DETAIL_SHARE).fillMaxHeight(),
                    )
                    DetailPane(
                        state,
                        viewModel,
                        actions,
                        Modifier.weight(DETAIL_SHARE).fillMaxHeight(),
                    )
                }
            else if (showDetail) {
                BrowseRow(state.cards.map { it.id }, state.selectedId, select)
                DetailPane(state, viewModel, actions, Modifier.weight(1f).fillMaxWidth())
            } else CommunityList(state, listState, viewModel, select, Modifier.fillMaxSize())
        }
    }
}

/** Previous and next, to step through the list's labs with one open; nothing if it isn't listed. */
@Composable
private fun BrowseRow(
    ids: List<String>,
    selected: String?,
    select: (String) -> Unit,
) {
    val index = ids.indexOf(selected)
    if (index < 0) return
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        QuietButton(
            stringResource(Res.string.social_previous),
            { select(ids[index - 1]) },
            Modifier.weight(1f),
            enabled = index > 0,
        )
        Txt(
            stringResource(Res.string.social_position, index + 1, ids.size),
            Type.caption,
            Ink.muted,
        )
        QuietButton(
            stringResource(Res.string.social_next),
            { select(ids[index + 1]) },
            Modifier.weight(1f),
            enabled = index < ids.lastIndex,
        )
    }
}

/** At this width both the card list and full description have room after page margins. */
private val COMMUNITY_SPLIT = 760.dp
private val EMPTY_ART = 144.dp

/** The detail pane's share of the width when list and detail sit side by side. */
private const val DETAIL_SHARE = .58f

@Composable
private fun CommunityList(
    state: CommunityUiState,
    listState: LazyListState,
    model: CommunityViewModel,
    select: (String) -> Unit,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        TextInput(
            "",
            state.query,
            model::search,
            Modifier.fillMaxWidth(),
            placeholder = stringResource(Res.string.social_search),
        )
        // The workshop filter is a row of chips, so it never reads as a second set of tabs under
        // Explore, Mine and Saved.
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            CommunityFilter.entries.forEach { filter ->
                Chip(
                    stringResource(filter.label()),
                    filter == state.filter,
                    { model.filter(filter) },
                )
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            verticalArrangement = Arrangement.spacedBy(Space.sm),
        ) {
            items(state.cards, key = { it.id }) { lab ->
                CommunityCard(lab, state.authors[lab.authorId], lab.id == state.selectedId) {
                    select(lab.id)
                }
            }
            item {
                SocialProblem(state.listProblem, state.loading, model::refresh)
                if (state.cards.isEmpty() && !state.loading && state.listProblem == null) {
                    if (state.query.isBlank() && state.filter == CommunityFilter.ALL) {
                        WorkshopArt(
                            Illustration.Community,
                            Modifier.fillMaxWidth().padding(Space.xl).heightIn(max = EMPTY_ART),
                        )
                        Txt(
                            stringResource(Res.string.social_community_empty),
                            Type.body,
                            Ink.ink2,
                            Modifier.fillMaxWidth(),
                            TextAlign.Center,
                        )
                    } else
                        Txt(
                            stringResource(
                                // Nothing typed: the filter's shelf is simply empty so far.
                                if (state.query.isBlank()) Res.string.social_filter_empty
                                else Res.string.social_no_matches
                            ),
                            Type.body,
                            Ink.ink2,
                        )
                }
                if (state.next != null && !state.loading)
                    QuietButton(
                        stringResource(Res.string.social_more),
                        model::more,
                        Modifier.fillMaxWidth(),
                    )
            }
        }
    }
}

private fun CommunityFilter.label() =
    when (this) {
        CommunityFilter.ALL -> Res.string.social_all
        CommunityFilter.ELECTRONICS -> Res.string.social_electronics
        CommunityFilter.HARDWARE -> Res.string.social_hardware
        CommunityFilter.POPULAR -> Res.string.social_popular
    }

@Composable
private fun DetailPane(
    state: CommunityUiState,
    model: CommunityViewModel,
    actions: CommunityActions,
    modifier: Modifier,
) {
    val detail = state.detail
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        val blocked = state.blocked
        if (blocked != null && detail == null)
            PaddedCard {
                Txt(
                    stringResource(Res.string.social_blocked_author, blocked.second),
                    Type.body,
                    Ink.ink2,
                )
                QuietButton(
                    stringResource(Res.string.social_undo),
                    model::undoBlock,
                    Modifier.fillMaxWidth(),
                )
                state.notice?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
            }
        else if (detail != null)
            key(detail.card.id) {
                CommunityDetail(detail, state.authors[detail.card.authorId], state, model, actions)
            }
        else if (
            state.cards.isEmpty() &&
                !state.loading &&
                !state.detailLoading &&
                state.detailProblem == null
        ) {
            // The empty list already says why; leave this pane quiet.
        } else
            SocialProblem(state.detailProblem, state.detailLoading) {
                state.selectedId?.let { model.select(it, force = true) }
            }
    }
}
