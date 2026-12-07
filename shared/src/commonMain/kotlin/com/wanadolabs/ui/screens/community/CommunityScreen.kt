package com.wanadolabs.ui.screens.community

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.ui.components.LocalBottomBarSpace
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.components.resolve
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.community_position_loaded
import wanadolabs.shared.generated.resources.social_blocked_author
import wanadolabs.shared.generated.resources.social_next
import wanadolabs.shared.generated.resources.social_position
import wanadolabs.shared.generated.resources.social_previous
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
    var nextAfter by remember { mutableStateOf<String?>(null) }
    var linkOpened by remember(initialLab) { mutableStateOf(initialLab == null) }
    val actions =
        remember(onPlay, onAccount, onChallenge) {
            CommunityActions(onPlay, onAccount, onChallenge)
        }
    // Coming back to Explore shows labs listed since the last visit.
    LaunchedEffect(Unit) { viewModel.revisit() }
    LaunchedEffect(initialLab, viewModel.signedIn) {
        (initialLab ?: state.selectedId)?.let { viewModel.select(it, force = true) }
        linkOpened = true
    }
    val select: (String) -> Unit = {
        viewModel.select(it)
        if (!split) onDetails(true)
    }
    LaunchedEffect(split) {
        if (split && initialLab == null) onDetails(false)
    }
    LaunchedEffect(nextAfter, state.loading, state.cards, state.selectedId, state.listProblem) {
        val anchor = nextAfter ?: return@LaunchedEffect
        if (!state.loading) {
            nextAfter = null
            val index = state.cards.indexOfFirst { it.id == anchor }
            if (index >= 0 && state.selectedId == anchor && state.listProblem == null)
                state.cards.getOrNull(index + 1)?.let { select(it.id) }
        }
    }
    val first = state.cards.firstOrNull()?.id
    LaunchedEffect(split, linkOpened, first, state.selectedId, state.blocked) {
        if (
            split &&
                linkOpened &&
                first != null &&
                state.selectedId == null &&
                state.blocked == null
        )
            viewModel.select(first)
    }
    // Empty, loading and error states use the whole viewport rather than an empty second pane.
    val hasList = state.cards.isNotEmpty()
    val showDetail =
        if (split)
            state.detail != null ||
                state.blocked != null ||
                (initialLab != null && (state.detailLoading || state.detailProblem != null))
        else detailsOpen
    when {
        split && hasList ->
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(Space.lg)) {
                CommunityList(
                    state,
                    listState,
                    viewModel,
                    select,
                    Modifier.weight(1f - DETAIL_SHARE).fillMaxHeight(),
                    layout = CommunityListLayout.Pane,
                )
                DetailPane(
                    state,
                    viewModel,
                    actions,
                    Modifier.weight(DETAIL_SHARE).fillMaxHeight(),
                )
            }
        showDetail ->
            Column(Modifier.fillMaxSize()) {
                BrowseRow(state, select) {
                    nextAfter = state.selectedId
                    viewModel.more()
                }
                DetailPane(state, viewModel, actions, Modifier.weight(1f).fillMaxWidth())
            }
        else -> CommunityList(state, listState, viewModel, select, Modifier.fillMaxSize())
    }
}

/** Previous and next, to step through the list's labs with one open; nothing if it isn't listed. */
@Composable
private fun BrowseRow(
    state: CommunityUiState,
    select: (String) -> Unit,
    loadNext: () -> Unit,
) {
    val ids = state.cards.map { it.id }
    val index = ids.indexOf(state.selectedId)
    if (index < 0) return
    val hasMore = state.next != null
    if (ids.size <= 1 && !hasMore) return
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        QuietButton(
            stringResource(Res.string.social_previous),
            { select(ids[index - 1]) },
            Modifier.weight(1f),
            enabled = index > 0 && !state.loading,
        )
        Txt(
            stringResource(
                if (hasMore) Res.string.community_position_loaded else Res.string.social_position,
                index + 1,
                ids.size,
            ),
            Type.caption,
            Ink.muted,
        )
        QuietButton(
            stringResource(Res.string.social_next),
            { if (index < ids.lastIndex) select(ids[index + 1]) else loadNext() },
            Modifier.weight(1f),
            enabled = !state.loading && (index < ids.lastIndex || hasMore),
        )
    }
    state.listProblem?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
}

/** From this width Explore's list and its open lab sit side by side. */
internal val COMMUNITY_SPLIT = 760.dp

/** The detail pane's share of the width when list and detail sit side by side. */
private const val DETAIL_SHARE = .58f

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
