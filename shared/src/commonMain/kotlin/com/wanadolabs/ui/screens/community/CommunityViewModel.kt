package com.wanadolabs.ui.screens.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.community.CommunityLabCard
import com.wanadolabs.data.community.CommunityLabDetail
import com.wanadolabs.data.community.CommunityRepository
import com.wanadolabs.data.community.CommunityWorkshop
import com.wanadolabs.data.community.LabPermission
import com.wanadolabs.data.community.LibraryShelf
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.safety.ReportReason
import com.wanadolabs.data.safety.SafetyRepository
import com.wanadolabs.data.safety.blockedIds
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.components.dataProblemWords
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_error
import wanadolabs.shared.generated.resources.social_reported
import wanadolabs.shared.generated.resources.social_unavailable_lab

/** Filter options correspond to the repository's indexed shelves. */
enum class CommunityFilter {
    ALL,
    ELECTRONICS,
    HARDWARE,
    POPULAR,
}

/** Independent list and detail states keep an interrupted read from replacing a newer selection. */
data class CommunityUiState(
    val cards: List<CommunityLabCard> = emptyList(),
    val authors: Map<String, LearnerSummary?> = emptyMap(),
    val filter: CommunityFilter = CommunityFilter.ALL,
    val query: String = "",
    val selectedId: String? = null,
    val detail: CommunityLabDetail? = null,
    val next: PageCursor? = null,
    val loading: Boolean = true,
    val detailLoading: Boolean = false,
    val changing: Boolean = false,
    val listProblem: UiText? = null,
    val detailProblem: UiText? = null,
    val notice: UiText? = null,
    val likeMoment: Int = 0,
)

/** Community discovery and interactions use the authenticated repository's canonical records. */
class CommunityViewModel(
    private val repository: CommunityRepository,
    private val profiles: ProfileRepository,
    private val auth: AuthRepository,
    private val safety: SafetyRepository,
    private val challenges: com.wanadolabs.data.challenge.ChallengeRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(CommunityUiState())
    val state = _state.asStateFlow()
    private var listJob: Job? = null
    private var detailJob: Job? = null

    val signedIn: Boolean
        get() = auth.signedIn

    init {
        refresh()
    }

    /** Replaces discovery results, keeping the selected item only if it still exists. */
    fun refresh() = load(append = false)

    fun search(query: String) {
        _state.update { it.copy(query = query, filter = CommunityFilter.ALL) }
        load(append = false, debounce = true)
    }

    fun filter(filter: CommunityFilter) {
        _state.update { it.copy(filter = filter, query = "") }
        refresh()
    }

    fun more() {
        if (!_state.value.loading && _state.value.next != null) load(append = true)
    }

    private fun load(append: Boolean, debounce: Boolean = false) {
        listJob?.cancel()
        if (!append) {
            detailJob?.cancel()
            _state.update {
                it.copy(cards = emptyList(), detail = null, selectedId = null, next = null)
            }
        }
        val snapshot = _state.value
        _state.update { it.copy(loading = true, listProblem = null) }
        listJob = viewModelScope.launch {
            if (debounce) delay(250.milliseconds)
            repository
                .discover(snapshot.shelf(), if (append) snapshot.next else null)
                .onSuccess { page ->
                    val blocked =
                        if (signedIn)
                            safety.blockedIds().getOrElse { error ->
                                _state.update {
                                    it.copy(loading = false, listProblem = error.words())
                                }
                                return@onSuccess
                            }
                        else emptySet()
                    val visible = page.items.filterNot { it.authorId in blocked }
                    val authors = profiles.learners(visible.map { it.authorId }.distinct())
                    _state.update {
                        it.copy(
                            cards =
                                (if (append) it.cards + visible else visible).distinctBy { c ->
                                    c.id
                                },
                            authors = it.authors + authors.getOrDefault(emptyMap()),
                            next = page.next,
                            loading = false,
                        )
                    }
                }
                .onFailure { error ->
                    _state.update { it.copy(loading = false, listProblem = error.words()) }
                }
        }
    }

    /** Loads the full description only when a learner chooses or opens a lab. */
    fun select(id: String, force: Boolean = false) {
        if (!force && _state.value.selectedId == id && _state.value.detail != null) return
        detailJob?.cancel()
        _state.update {
            it.copy(
                selectedId = id,
                detail = null,
                detailLoading = true,
                detailProblem = null,
                notice = null,
            )
        }
        detailJob = viewModelScope.launch {
            repository
                .detail(id)
                .onSuccess { detail ->
                    val blocked =
                        if (signedIn)
                            safety.blockedIds().getOrElse { error ->
                                _state.update {
                                    it.copy(detailLoading = false, detailProblem = error.words())
                                }
                                return@onSuccess
                            }
                        else emptySet()
                    if (detail.card.authorId in blocked) {
                        _state.update {
                            it.copy(
                                detailLoading = false,
                                detailProblem = UiText.Resource(Res.string.social_unavailable_lab),
                            )
                        }
                        return@onSuccess
                    }
                    val authors = profiles.learners(listOf(detail.card.authorId))
                    _state.update {
                        if (it.selectedId != id) it
                        else
                            it.copy(
                                detail = detail,
                                authors = it.authors + authors.getOrDefault(emptyMap()),
                                detailLoading = false,
                            )
                    }
                    if (signedIn)
                        repository.recordOpen(detail).onFailure { error ->
                            _state.update {
                                if (it.selectedId == id) it.copy(notice = error.words()) else it
                            }
                        }
                }
                .onFailure { error ->
                    _state.update {
                        if (it.selectedId == id)
                            it.copy(detailLoading = false, detailProblem = error.words())
                        else it
                    }
                }
        }
    }

    /** One local animation per like; failures restore the earlier state. */
    fun toggleLike() =
        change(
            LabPermission.LIKE,
            { detail ->
                val liked = !detail.viewer.liked
                val stats = detail.card.stats
                detail.copy(
                    viewer = detail.viewer.copy(liked = liked),
                    card =
                        detail.card.copy(
                            stats =
                                stats.copy(
                                    likes = (stats.likes + if (liked) 1 else -1).coerceAtLeast(0),
                                )
                        ),
                )
            },
        ) { detail ->
            if (detail.viewer.liked) repository.like(detail.card.id)
            else repository.unlike(detail.card.id)
        }

    fun toggleSave() =
        change(
            LabPermission.SAVE,
            { detail ->
                val saved = !detail.viewer.saved
                val stats = detail.card.stats
                detail.copy(
                    viewer = detail.viewer.copy(saved = saved),
                    card =
                        detail.card.copy(
                            stats =
                                stats.copy(
                                    saves = (stats.saves + if (saved) 1 else -1).coerceAtLeast(0),
                                )
                        ),
                )
            },
        ) { detail ->
            if (detail.viewer.saved) repository.save(detail.card.id)
            else repository.removeSave(detail.card.id)
        }

    private fun change(
        permission: LabPermission,
        transform: (CommunityLabDetail) -> CommunityLabDetail,
        write: suspend (CommunityLabDetail) -> Result<Unit>,
    ) {
        val detail = _state.value.detail ?: return
        if (_state.value.changing || permission !in detail.viewer.permissions) return
        val next = transform(detail)
        _state.update { it.copy(changing = true, detailProblem = null, notice = null) }
        applyDetail(next, next.viewer.liked && !detail.viewer.liked)
        viewModelScope.launch {
            write(next)
                .onSuccess {
                    repository
                        .detail(detail.card.id)
                        .onSuccess { refreshed ->
                            applyDetail(refreshed, false)
                        }
                        .onFailure { error ->
                            _state.update {
                                if (it.selectedId == detail.card.id) it.copy(notice = error.words())
                                else it
                            }
                        }
                }
                .onFailure { error ->
                    applyDetail(detail, false)
                    _state.update {
                        if (it.selectedId == detail.card.id) it.copy(notice = error.words()) else it
                    }
                }
            _state.update { it.copy(changing = false) }
        }
    }

    private fun applyDetail(detail: CommunityLabDetail, animate: Boolean) {
        _state.update { state ->
            val same = state.selectedId == detail.card.id
            state.copy(
                cards = state.cards.map { if (it.id == detail.card.id) detail.card else it },
                detail = if (same) detail else state.detail,
                likeMoment = if (same && animate) state.likeMoment + 1 else state.likeMoment,
            )
        }
    }

    /** Friendly competition uses the lab version already visible to this learner. */
    fun challenge(onOpen: (String) -> Unit) {
        val detail = _state.value.detail ?: return
        if (_state.value.changing || LabPermission.START !in detail.viewer.permissions) return
        _state.update { it.copy(changing = true, notice = null) }
        viewModelScope.launch {
            challenges
                .createCustom(
                    detail.card.id,
                    detail.servedVersion,
                    detail.card.difficulty,
                    2,
                )
                .onSuccess { onOpen(it.id) }
                .onFailure { error ->
                    _state.update { it.copy(notice = error.words()) }
                }
            _state.update { it.copy(changing = false) }
        }
    }

    fun report(reason: ReportReason, note: String) {
        val detail = _state.value.detail ?: return
        if (_state.value.changing || LabPermission.REPORT !in detail.viewer.permissions) return
        _state.update { it.copy(changing = true) }
        viewModelScope.launch {
            val notice =
                safety
                    .reportLab(detail.card.id, reason, note)
                    .fold(
                        { UiText.Resource(Res.string.social_reported) },
                        { it.words() },
                    )
            _state.update {
                it.copy(
                    changing = false,
                    notice = if (it.selectedId == detail.card.id) notice else it.notice,
                )
            }
        }
    }

    private fun CommunityUiState.shelf(): LibraryShelf =
        when {
            query.isNotBlank() -> LibraryShelf.Search(query.trim())
            filter == CommunityFilter.ELECTRONICS ->
                LibraryShelf.Recent(CommunityWorkshop.ELECTRONICS)
            filter == CommunityFilter.HARDWARE -> LibraryShelf.Recent(CommunityWorkshop.HARDWARE)
            filter == CommunityFilter.POPULAR -> LibraryShelf.Popular()
            else -> LibraryShelf.Recent()
        }

    private fun Throwable.words() =
        dataProblemWords(this) ?: UiText.Resource(Res.string.social_error)
}
