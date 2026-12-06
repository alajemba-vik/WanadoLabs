package com.wanadolabs.ui.screens.library

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.community.CommunityRepository
import com.wanadolabs.data.community.Publication
import com.wanadolabs.data.community.PublishingRepository
import com.wanadolabs.data.community.SavedCommunityLab
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.ui.components.UiText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_error

/** The Library's own tabs, Mine and Saved, and what they hold. */
data class LibraryUiState(
    val tab: LibraryTab = LibraryTab.MINE,
    val created: List<UserLab> = emptyList(),
    val publications: List<Publication> = emptyList(),
    val mine: List<MineEntry> = emptyList(),
    val saved: List<SavedCommunityLab> = emptyList(),
    val authors: Map<String, LearnerSummary?> = emptyMap(),
    val next: PageCursor? = null,
    val signedIn: Boolean = false,
    val loading: Boolean = false,
    val problem: UiText? = null,
)

/**
 * The Library's Mine and Saved tabs: the learner's own labs, each once with where it stands (from
 * its publication, if shared), and the labs they saved, read a page at a time. Explore is
 * Community's own model.
 */
class LibraryViewModel(
    private val userLabs: UserLabsRepository,
    private val community: CommunityRepository,
    private val publishing: PublishingRepository,
    private val profiles: ProfileRepository,
    private val progress: ProgressRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(LibraryUiState(signedIn = auth.signedIn))
    val state: StateFlow<LibraryUiState> = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            snapshotFlow { auth.account to userLabs.labs }
                .collect { (account, labs) ->
                    _state.update { it.copy(signedIn = account != null, created = labs) }
                    regroup()
                }
        }
    }

    /** Opens [tab] (Mine or Saved) and reads it. */
    fun select(tab: LibraryTab) {
        if (tab == LibraryTab.EXPLORE) return
        if (tab == _state.value.tab && _state.value.loading) return
        _state.update { it.copy(tab = tab, next = null, problem = null) }
        refresh()
    }

    /** The stars the learner has on their own lab [id]. */
    fun stars(id: String): Int = progress.stars(id)

    /** Reads the open tab again. */
    fun refresh() = load(false)

    /** Reads Saved's next page. */
    fun more() {
        if (!_state.value.loading && _state.value.next != null) load(true)
    }

    private fun load(append: Boolean) {
        job?.cancel()
        if (!auth.signedIn) return
        val current = _state.value
        _state.update { it.copy(loading = true, problem = null) }
        job = viewModelScope.launch {
            when (current.tab) {
                LibraryTab.EXPLORE -> Unit
                LibraryTab.MINE -> loadMine()
                LibraryTab.SAVED -> loadSaved(current.next.takeIf { append }, append)
            }
            _state.update { it.copy(loading = false) }
        }
    }

    /** The learner's labs and every publication of theirs, a page at a time up to a limit. */
    private suspend fun loadMine() {
        userLabs.refresh()
        userLabs.error?.let(::problem)
        val all = mutableListOf<Publication>()
        var cursor: PageCursor? = null
        var pages = 0
        do {
            val page =
                publishing.myPublications(cursor).getOrElse { error ->
                    problem(error)
                    return
                }
            all += page.items
            cursor = page.next
            pages += 1
        } while (cursor != null && pages < MAX_PUBLICATION_PAGES)
        _state.update { it.copy(publications = all.distinctBy { item -> item.id }) }
        regroup()
    }

    /** Puts the labs and their publications together, hashing lab files off the main thread. */
    private suspend fun regroup() {
        val now = _state.value
        val mine = withContext(Dispatchers.Default) { mineEntries(now.created, now.publications) }
        _state.update { it.copy(mine = mine) }
    }

    private suspend fun loadSaved(cursor: PageCursor?, append: Boolean) {
        community
            .savedLabs(cursor)
            .onSuccess { page ->
                val ids = page.items.mapNotNull { it.lab?.authorId }.distinct()
                val authors =
                    profiles.learners(ids).getOrElse { error ->
                        problem(error)
                        return
                    }
                _state.update {
                    it.copy(
                        saved =
                            (if (append) it.saved + page.items else page.items).distinctBy { item ->
                                item.labId
                            },
                        next = page.next,
                        authors = it.authors + authors,
                    )
                }
            }
            .onFailure(::problem)
    }

    /** Takes saved lab [id] out of Saved. */
    fun remove(id: String) {
        if (_state.value.loading) return
        viewModelScope.launch {
            _state.update { it.copy(loading = true, problem = null) }
            community
                .removeSave(id)
                .onSuccess {
                    _state.update { it.copy(saved = it.saved.filterNot { lab -> lab.labId == id }) }
                }
                .onFailure(::problem)
            _state.update { it.copy(loading = false) }
        }
    }

    private fun problem(error: Throwable) {
        _state.update { it.copy(problem = UiText.of(error, Res.string.social_error)) }
    }

    private companion object {
        /** How many pages of publications Mine reads; far more than anyone shares. */
        const val MAX_PUBLICATION_PAGES = 10
    }
}
