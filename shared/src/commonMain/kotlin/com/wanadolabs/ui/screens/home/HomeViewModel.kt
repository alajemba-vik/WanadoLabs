package com.wanadolabs.ui.screens.home

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.ProjectInfo
import com.wanadolabs.data.model.USER_LAB_PREFIX
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.data.repository.UserLabsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val fields: List<FieldInfo> = emptyList(),
    /** Stars for catalog labs and the learner's own labs, for every tile. */
    val progress: LabProgress = LabProgress(),
    /** Catalog labs only: the learning journey in the progress card. */
    val journey: LabProgress = LabProgress(),
    val totalLabs: Int = 0,
    val signedIn: Boolean = false,
    val myLabs: List<UserLab> = emptyList(),
    val myLabsSyncing: Boolean = false,
    val myLabsError: String = "",
) {
    /**
     * The first unfinished lab across the workshops, with where it sits: Home's one primary
     * destination.
     */
    val next: NextLab?
        get() = fields.firstNotNullOfOrNull { field ->
            val labs = field.labs.sortedBy { it.order }
            labs
                .firstOrNull { !progress.completed(it.id) }
                ?.let { lab -> NextLab(field, lab, labs, progress) }
        }

    /** True when there are labs and every one of them is done. */
    val allDone: Boolean
        get() = next == null && fields.any { it.labs.isNotEmpty() }
}

/**
 * The lab Home leads with, its workshop, the rest of its chapter, and the unfinished lab after it.
 * [workshopLabs] are the workshop's labs in path order.
 */
class NextLab(
    val field: FieldInfo,
    val lab: LabInfo,
    workshopLabs: List<LabInfo>,
    progress: LabProgress,
) {
    private val chapterIndex = field.projects.indexOfFirst { c -> c.labs.any { it.id == lab.id } }

    /** The chapter holding the lab, if the catalogue places it in one. */
    val chapter: ProjectInfo? = field.projects.getOrNull(chapterIndex)

    /** The chapter's place in its workshop, from 1. */
    val chapterNumber: Int = chapterIndex + 1

    /** The chapter's labs in path order. */
    val chapterLabs: List<LabInfo> = chapter?.labs.orEmpty().sortedBy { it.order }

    /** The unfinished lab after this one in the same workshop: a quiet preview below the hero. */
    val upAfter: LabInfo? = workshopLabs.firstOrNull {
        it.order > lab.order && !progress.completed(it.id)
    }
}

/**
 * Home: the next lab, the workshops, progress, and the learner's own labs when they are signed in.
 */
class HomeViewModel(
    private val content: ContentRepository,
    private val progress: ProgressRepository,
    private val auth: AuthRepository,
    private val userLabs: UserLabsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        refresh()
        // The account and the synced labs are observable state in their repositories.
        viewModelScope.launch {
            snapshotFlow { MyLabs(auth.signedIn, userLabs.labs, userLabs.syncing, userLabs.error) }
                .collect { mine ->
                    _uiState.update {
                        it.copy(
                            signedIn = mine.signedIn,
                            myLabs = mine.labs,
                            myLabsSyncing = mine.syncing,
                            myLabsError = mine.error,
                        )
                    }
                    refresh()
                }
        }
        // Whenever someone signs in, fetch their labs.
        viewModelScope.launch {
            snapshotFlow { auth.account?.uid }
                .distinctUntilChanged()
                .collect { uid -> if (uid != null) userLabs.refresh() }
        }
    }

    /** Reads progress again, e.g. when the learner comes back from a lab. */
    fun refresh() {
        val fields = content.catalog?.fields.orEmpty().filter { it.active }
        val ids = content.catalog?.fields.orEmpty().flatMap { it.labs }.map { it.id }
        // The learner's own labs earn stars too, shown on their tiles; they don't count towards the
        // catalog total.
        val mine = userLabs.labs.map { USER_LAB_PREFIX + it.id }
        val all = progress.snapshot(ids + mine)
        _uiState.update {
            it.copy(
                fields = fields,
                progress = all,
                journey = progress.snapshot(ids),
                totalLabs = ids.size,
            )
        }
    }

    private data class MyLabs(
        val signedIn: Boolean,
        val labs: List<UserLab>,
        val syncing: Boolean,
        val error: String,
    )
}
