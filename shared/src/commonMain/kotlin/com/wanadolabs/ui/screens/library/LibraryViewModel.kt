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
import com.wanadolabs.ui.components.dataProblemWords
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_error

enum class LibrarySection {
    CREATED,
    SAVED,
    PUBLISHED,
}

data class LibraryUiState(
    val section: LibrarySection = LibrarySection.CREATED,
    val created: List<UserLab> = emptyList(),
    val saved: List<SavedCommunityLab> = emptyList(),
    val published: List<Publication> = emptyList(),
    val authors: Map<String, LearnerSummary?> = emptyMap(),
    val next: PageCursor? = null,
    val signedIn: Boolean = false,
    val loading: Boolean = false,
    val problem: UiText? = null,
)

/** The three library shelves retain ownership and publication state from the real repositories. */
class LibraryViewModel(
    private val userLabs: UserLabsRepository,
    private val community: CommunityRepository,
    private val publishing: PublishingRepository,
    private val profiles: ProfileRepository,
    private val progress: ProgressRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(LibraryUiState(signedIn = auth.signedIn))
    val state = _state.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch {
            snapshotFlow { auth.account to userLabs.labs }
                .collect { (account, labs) ->
                    _state.update { it.copy(signedIn = account != null, created = labs) }
                }
        }
        refresh()
    }

    fun select(section: LibrarySection) {
        _state.update { it.copy(section = section, next = null, problem = null) }
        refresh()
    }

    fun stars(id: String): Int = progress.stars(id)

    fun refresh() = load(false)

    fun more() {
        if (!_state.value.loading && _state.value.next != null) load(true)
    }

    private fun load(append: Boolean) {
        job?.cancel()
        if (!auth.signedIn) return
        val current = _state.value
        _state.update { it.copy(loading = true, problem = null) }
        job = viewModelScope.launch {
            val cursor = current.next.takeIf { append }
            when (current.section) {
                LibrarySection.CREATED -> {
                    userLabs.refresh()
                    userLabs.error?.let(::problem)
                }
                LibrarySection.SAVED ->
                    community
                        .savedLabs(cursor)
                        .onSuccess { page ->
                            val authors =
                                profiles.learners(
                                    page.items.mapNotNull { it.lab?.authorId }.distinct()
                                )
                            _state.update {
                                it.copy(
                                    saved =
                                        (if (append) it.saved + page.items else page.items)
                                            .distinctBy { item -> item.labId },
                                    next = page.next,
                                    authors = it.authors + authors.getOrDefault(emptyMap()),
                                )
                            }
                        }
                        .onFailure(::problem)
                LibrarySection.PUBLISHED ->
                    publishing
                        .myPublications(cursor)
                        .onSuccess { page ->
                            _state.update {
                                it.copy(
                                    published =
                                        (if (append) it.published + page.items else page.items)
                                            .distinctBy { item -> item.id },
                                    next = page.next,
                                )
                            }
                        }
                        .onFailure(::problem)
            }
            _state.update { it.copy(loading = false) }
        }
    }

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
        _state.update {
            it.copy(problem = dataProblemWords(error) ?: UiText.Resource(Res.string.social_error))
        }
    }
}
