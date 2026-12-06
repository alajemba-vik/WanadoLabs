package com.wanadolabs.ui.screens.community

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.wanadolabs.ui.components.*
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

/** A single discovery workspace; compact details are a step in the same browsing session. */
@Composable
fun CommunityScreen(
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    onAccount: () -> Unit,
    onLibrary: () -> Unit,
    onChallenge: (String) -> Unit,
    initialLab: String? = null,
    viewModel: CommunityViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var detailsOpen by rememberSaveable(initialLab) { mutableStateOf(initialLab != null) }
    val listState = rememberLazyListState()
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
                        else Res.string.social_community
                    ),
                    close,
                ) {
                    if (!showDetail || split)
                        CircleButton(
                            stringResource(Res.string.social_library),
                            Glyph.Bookmark,
                            onLibrary,
                            fill = Ink.surfaceMuted,
                            outlined = true,
                        )
                }
            }
        ) {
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
                        Modifier.weight(.42f).fillMaxHeight(),
                    )
                    DetailPane(
                        state,
                        viewModel,
                        onPlay,
                        onAccount,
                        onChallenge,
                        Modifier.weight(.58f).fillMaxHeight(),
                    )
                }
            else if (showDetail) {
                val index = state.cards.indexOfFirst { it.id == state.selectedId }
                if (index >= 0)
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                    ) {
                        QuietButton(
                            stringResource(Res.string.social_previous),
                            {
                                state.cards.getOrNull(index - 1)?.let { select(it.id) }
                            },
                            Modifier.weight(1f),
                            enabled = index > 0,
                            fillOnCompact = false,
                        )
                        Txt(
                            stringResource(Res.string.social_position, index + 1, state.cards.size),
                            Type.caption,
                            Ink.muted,
                        )
                        QuietButton(
                            stringResource(Res.string.social_next),
                            {
                                state.cards.getOrNull(index + 1)?.let { select(it.id) }
                            },
                            Modifier.weight(1f),
                            enabled = index < state.cards.lastIndex,
                            fillOnCompact = false,
                        )
                    }
                DetailPane(
                    state,
                    viewModel,
                    onPlay,
                    onAccount,
                    onChallenge,
                    Modifier.weight(1f).fillMaxWidth(),
                )
            } else CommunityList(state, listState, viewModel, select, Modifier.fillMaxSize())
        }
    }
}

/** At this width both the card list and full description have room after page margins. */
private val COMMUNITY_SPLIT = 760.dp
private val EMPTY_ART = 144.dp

@Composable
private fun CommunityList(
    state: CommunityUiState,
    listState: androidx.compose.foundation.lazy.LazyListState,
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
        SegmentedSwitch(
            CommunityFilter.entries,
            state.filter,
            { stringResource(it.label()) },
            model::filter,
            Modifier.fillMaxWidth(),
        )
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
                        Txt(stringResource(Res.string.social_community_empty), Type.body, Ink.ink2)
                    } else Txt(stringResource(Res.string.social_no_matches), Type.body, Ink.ink2)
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
    onPlay: (String) -> Unit,
    onAccount: () -> Unit,
    onChallenge: (String) -> Unit,
    modifier: Modifier,
) {
    val detail = state.detail
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        if (detail != null)
            key(detail.card.id) {
                CommunityDetail(
                    detail,
                    state.authors[detail.card.authorId],
                    state,
                    model,
                    onPlay,
                    onAccount,
                    onChallenge,
                )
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
