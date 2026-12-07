package com.wanadolabs.ui.screens.community

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.ui.components.Chip
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LocalBottomBarSpace
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.TextInput
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.WorkshopArt
import com.wanadolabs.ui.components.label
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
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
 * The Library's Explore tab (the community), under the Library's title and tabs: labs other
 * learners shared, with search and filters. When [split] the list and the open lab sit side by
 * side; on a phone the lab opens over the list while [detailsOpen] (the Library swaps its title for
 * it), with previous and next to browse without going back. [initialLab] opens straight on one lab
 * (a shared link).
 */
@Composable
fun ExploreTab(
    split: Boolean,
    detailsOpen: Boolean,
    onDetails: (Boolean) -> Unit,
    onPlay: (String) -> Unit,
    onAccount: () -> Unit,
    onChallenge: (String) -> Unit,
    initialLab: String? = null,
    viewModel: CommunityViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val actions =
        remember(onPlay, onAccount, onChallenge) {
            CommunityActions(onPlay, onAccount, onChallenge)
        }
    LaunchedEffect(initialLab, viewModel.signedIn) {
        (initialLab ?: state.selectedId)?.let { viewModel.select(it, force = true) }
    }
    val select: (String) -> Unit = {
        viewModel.select(it)
        onDetails(true)
    }
    // With nothing listed, the list's own picture and words fill the width; a split would leave
    // them squeezed beside an empty pane.
    val nothingListed =
        state.cards.isEmpty() &&
            state.detail == null &&
            state.blocked == null &&
            !state.loading &&
            !state.detailLoading &&
            state.detailProblem == null
    when {
        split && !nothingListed ->
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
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
        detailsOpen ->
            Column(Modifier.fillMaxSize()) {
                BrowseRow(state.cards.map { it.id }, state.selectedId, select)
                DetailPane(state, viewModel, actions, Modifier.weight(1f).fillMaxWidth())
            }
        else -> CommunityList(state, listState, viewModel, select, Modifier.fillMaxSize())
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
/** From this width Explore's list and its open lab sit side by side. */
internal val COMMUNITY_SPLIT = 760.dp

/** The empty Explore picture on a phone held sideways, where height is short. */
private val EMPTY_ART_SIDEWAYS = 88.dp

/** At most this share of a sideways line goes to the chips, so the search stays usable. */
private const val SIDEWAYS_CHIPS_SHARE = 0.6f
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
        val search: @Composable (Modifier) -> Unit = { mod ->
            TextInput(
                "",
                state.query,
                model::search,
                mod,
                placeholder = stringResource(Res.string.social_search),
            )
        }
        // The workshop filter is a row of chips, so it never reads as a second set of tabs under
        // Explore, Mine and Saved.
        val chips: @Composable (Modifier) -> Unit = { mod ->
            Row(
                mod.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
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
        }
        if (LocalSideways.current)
            // Held sideways, height is short: the search and the chips share one line.
            // The chips keep their own width, up to most of the line, so they end on the page's
            // right edge under the tabs; the search takes the rest.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val chipsMax = maxWidth * SIDEWAYS_CHIPS_SHARE
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    search(Modifier.weight(1f))
                    chips(Modifier.widthIn(max = chipsMax))
                }
            }
        else {
            search(Modifier.fillMaxWidth())
            chips(Modifier.fillMaxWidth())
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            // The list runs on under the floating capsule and ends above it.
            contentPadding = PaddingValues(bottom = LocalBottomBarSpace.current + Space.sm),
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
                            Modifier.fillMaxWidth()
                                .padding(if (LocalSideways.current) Space.sm else Space.xl)
                                .heightIn(
                                    max =
                                        if (LocalSideways.current) EMPTY_ART_SIDEWAYS else EMPTY_ART
                                ),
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
    // The pane's Play and Save buttons stay pinned at its foot, so the pane ends above the capsule.
    Column(
        modifier.padding(bottom = LocalBottomBarSpace.current),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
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
            SocialProblem(
                state.detailProblem,
                state.detailLoading,
                retry =
                    if (state.detailRetry)
                        ({ state.selectedId?.let { model.select(it, force = true) } })
                    else null,
            )
    }
}
