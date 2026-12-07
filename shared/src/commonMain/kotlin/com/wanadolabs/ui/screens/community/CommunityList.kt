package com.wanadolabs.ui.screens.community

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.wanadolabs.ui.components.CenteredState
import com.wanadolabs.ui.components.Chip
import com.wanadolabs.ui.components.EmptyState
import com.wanadolabs.ui.components.Glyph
import com.wanadolabs.ui.components.Illustration
import com.wanadolabs.ui.components.LinkButton
import com.wanadolabs.ui.components.LocalBottomBarSpace
import com.wanadolabs.ui.components.LocalSideways
import com.wanadolabs.ui.components.PaddedCard
import com.wanadolabs.ui.components.QuietButton
import com.wanadolabs.ui.components.SearchField
import com.wanadolabs.ui.components.SocialProblem
import com.wanadolabs.ui.components.Txt
import com.wanadolabs.ui.screens.library.LabsProblem
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.community_empty_title
import wanadolabs.shared.generated.resources.community_filter_empty_title
import wanadolabs.shared.generated.resources.community_no_matches_note
import wanadolabs.shared.generated.resources.community_page_empty_note
import wanadolabs.shared.generated.resources.community_page_empty_title
import wanadolabs.shared.generated.resources.community_recent
import wanadolabs.shared.generated.resources.community_search_scope
import wanadolabs.shared.generated.resources.search_clear
import wanadolabs.shared.generated.resources.social_all
import wanadolabs.shared.generated.resources.social_community_empty
import wanadolabs.shared.generated.resources.social_filter_empty
import wanadolabs.shared.generated.resources.social_more
import wanadolabs.shared.generated.resources.social_no_matches
import wanadolabs.shared.generated.resources.social_popular
import wanadolabs.shared.generated.resources.social_search

/** A list filling the page, or the narrower left pane beside its selected lab. */
internal enum class CommunityListLayout {
    Page,
    Pane,
}

/** Discovery controls remain visible while the results scroll independently. */
@Composable
internal fun CommunityList(
    state: CommunityUiState,
    listState: LazyListState,
    model: CommunityViewModel,
    select: (String) -> Unit,
    modifier: Modifier,
    layout: CommunityListLayout = CommunityListLayout.Page,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        CommunityControls(state, model, layout)
        if (state.cards.isEmpty()) {
            CenteredState(Modifier.weight(1f)) {
                if (state.loading || state.listProblem != null)
                    LabsProblem(state.listProblem, state.loading, model::refresh)
                else DiscoveryEmpty(state, model)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                state = listState,
                contentPadding = PaddingValues(bottom = LocalBottomBarSpace.current + Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                items(state.cards, key = { it.id }) { lab ->
                    CommunityCard(
                        lab,
                        state.authors[lab.authorId],
                        layout == CommunityListLayout.Pane && lab.id == state.selectedId,
                    ) {
                        select(lab.id)
                    }
                }
                item {
                    SocialProblem(state.listProblem, state.loading, model::refresh)
                    if (state.next != null && !state.loading && state.listProblem == null)
                        QuietButton(
                            stringResource(Res.string.social_more),
                            model::more,
                            Modifier.fillMaxWidth(),
                        )
                }
            }
        }
    }
}

@Composable
private fun CommunityControls(
    state: CommunityUiState,
    model: CommunityViewModel,
    layout: CommunityListLayout,
) {
    val search: @Composable (Modifier) -> Unit = {
        SearchField(state.query, model::search, stringResource(Res.string.social_search), it)
    }
    val searching = state.query.isNotBlank()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = maxOf(1f, LocalDensity.current.fontScale / 1.3f)
        val oneLine =
            LocalSideways.current &&
                layout == CommunityListLayout.Page &&
                maxWidth >= DISCOVERY_TOOLBAR_MIN * scale
        if (oneLine) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                search(Modifier.weight(1f))
                if (searching)
                    Txt(
                        stringResource(Res.string.community_search_scope),
                        Type.caption,
                        Ink.ink2,
                        Modifier.weight(1f),
                    )
                else {
                    CategoryChips(state, model, Modifier.weight(1.4f))
                    SortControl(state, model)
                }
            }
        } else {
            val narrow = maxWidth < DISCOVERY_CATEGORY_MIN * scale
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (!searching && narrow) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        search(Modifier.weight(1f))
                        SortControl(state, model)
                    }
                    CategoryChips(state, model, Modifier.fillMaxWidth())
                } else {
                    search(Modifier.fillMaxWidth())
                    if (searching)
                        Txt(
                            stringResource(Res.string.community_search_scope),
                            Type.caption,
                            Ink.ink2,
                        )
                    else {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Space.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CategoryChips(state, model, Modifier.weight(1f))
                            SortControl(state, model)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryChips(
    state: CommunityUiState,
    model: CommunityViewModel,
    modifier: Modifier,
) {
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CommunityFilter.entries.forEach { filter ->
            Chip(
                stringResource(filter.label()),
                filter == state.filter,
                { model.filter(filter) },
                Modifier.heightIn(min = Dim.touch),
            )
        }
    }
}

/** Sorting does not replace the discipline; both selections use existing indexed shelves. */
@Composable
private fun SortControl(state: CommunityUiState, model: CommunityViewModel) {
    var sorting by remember { mutableStateOf(false) }
    Box {
        LinkButton(
            stringResource(state.sort.label()),
            { sorting = !sorting },
            style = Type.captionStrong,
            trailing = Glyph.ChevronDown,
        )
        if (sorting) {
            val below = with(LocalDensity.current) { (Dim.touch + Space.xs).roundToPx() }
            Popup(
                alignment = Alignment.TopEnd,
                offset = IntOffset(0, below),
                onDismissRequest = { sorting = false },
                properties = PopupProperties(focusable = true),
            ) {
                PaddedCard(Modifier.width(216.dp), padding = Space.sm, spacing = Space.xs) {
                    CommunitySort.entries.forEach { sort ->
                        Chip(
                            stringResource(sort.label()),
                            state.sort == sort,
                            {
                                sorting = false
                                model.sort(sort)
                            },
                            Modifier.fillMaxWidth().heightIn(min = Dim.touch),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveryEmpty(state: CommunityUiState, model: CommunityViewModel) {
    when {
        state.next != null ->
            EmptyState(
                Illustration.Community,
                stringResource(Res.string.community_page_empty_note),
                title = stringResource(Res.string.community_page_empty_title),
                sidewaysLayout = true,
            ) {
                QuietButton(stringResource(Res.string.social_more), model::more)
            }
        state.query.isNotBlank() ->
            EmptyState(
                Illustration.Community,
                stringResource(Res.string.community_no_matches_note),
                title = stringResource(Res.string.social_no_matches),
                sidewaysLayout = true,
            ) {
                QuietButton(stringResource(Res.string.search_clear), { model.search("") })
            }
        state.filter != CommunityFilter.ALL ->
            EmptyState(
                Illustration.Community,
                stringResource(Res.string.social_filter_empty),
                title = stringResource(Res.string.community_filter_empty_title),
                sidewaysLayout = true,
            ) {
                QuietButton(
                    stringResource(Res.string.social_all),
                    { model.filter(CommunityFilter.ALL) },
                )
            }
        else ->
            EmptyState(
                Illustration.Community,
                stringResource(Res.string.social_community_empty),
                title = stringResource(Res.string.community_empty_title),
                sidewaysLayout = true,
            )
    }
}

private fun CommunityFilter.label() = workshop?.labelResource() ?: Res.string.social_all

private fun CommunitySort.label() =
    when (this) {
        CommunitySort.RECENT -> Res.string.community_recent
        CommunitySort.POPULAR -> Res.string.social_popular
    }

private val DISCOVERY_TOOLBAR_MIN = 720.dp
private val DISCOVERY_CATEGORY_MIN = 380.dp
