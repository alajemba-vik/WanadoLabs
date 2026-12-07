package com.wanadolabs.ui.screens.community

import com.wanadolabs.data.community.CommunityLabCard
import com.wanadolabs.data.community.CommunityLabDetail
import com.wanadolabs.data.community.CommunityWorkshop
import com.wanadolabs.data.community.LibraryShelf
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.ui.components.UiText

/** The scientific discipline of the Community browse results. */
enum class CommunityFilter(val workshop: CommunityWorkshop?) {
    ALL(null),
    ELECTRONICS(CommunityWorkshop.ELECTRONICS),
    HARDWARE(CommunityWorkshop.HARDWARE),
}

/** The order of the browse results, independently of their scientific discipline. */
enum class CommunitySort {
    RECENT,
    POPULAR,
}

/**
 * The Community page. The list and the open lab load apart, so a slow read never replaces a lab
 * opened since.
 */
data class CommunityUiState(
    val cards: List<CommunityLabCard> = emptyList(),
    val authors: Map<String, LearnerSummary?> = emptyMap(),
    val filter: CommunityFilter = CommunityFilter.ALL,
    val sort: CommunitySort = CommunitySort.RECENT,
    val query: String = "",
    val selectedId: String? = null,
    val detail: CommunityLabDetail? = null,
    val next: PageCursor? = null,
    val loading: Boolean = true,
    val detailLoading: Boolean = false,
    val changing: Boolean = false,
    val listProblem: UiText? = null,
    val detailProblem: UiText? = null,
    /** Whether trying [detailProblem] again could help: false for a lab that is gone. */
    val detailRetry: Boolean = false,
    val notice: UiText? = null,
    val likeMoment: Int = 0,
    /** The learner just blocked from a lab's page (uid and name), until they undo it or move on. */
    val blocked: Pair<String, String>? = null,
)

internal fun CommunityUiState.shelf(): LibraryShelf {
    if (query.isNotBlank()) return LibraryShelf.Search(query.trim())
    return when (sort) {
        CommunitySort.RECENT -> LibraryShelf.Recent(filter.workshop)
        CommunitySort.POPULAR -> LibraryShelf.Popular(filter.workshop)
    }
}
