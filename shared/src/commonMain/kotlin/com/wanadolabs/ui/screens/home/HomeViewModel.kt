package com.wanadolabs.ui.screens.home

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.model.ChapterInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.data.model.inPathOrder
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.ui.screens.studio.MyLabsState
import com.wanadolabs.ui.screens.studio.myLabsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val workshops: List<WorkshopInfo> = emptyList(),
    val progress: ProgressSummary = ProgressSummary(),
    val myLabs: MyLabsState = MyLabsState(),
) {
    /**
     * The first unfinished lab across the workshops, with where it sits: Home's one primary
     * destination.
     */
    val next: NextLab?
        get() = workshops.firstNotNullOfOrNull { workshop ->
            val labs = workshop.labs.inPathOrder()
            labs
                .firstOrNull { !progress.stars.completed(it.id) }
                ?.let { lab -> NextLab(workshop, lab, labs, progress.stars) }
        }

    /** True when there are labs and every one of them is done. */
    val allDone: Boolean
        get() = next == null && workshops.any { it.labs.isNotEmpty() }
}

/**
 * The lab Home leads with, its workshop, the rest of its chapter, and the unfinished lab after it.
 * [workshopLabs] are the workshop's labs in path order.
 */
class NextLab(
    val workshop: WorkshopInfo,
    val lab: LabInfo,
    workshopLabs: List<LabInfo>,
    progress: LabProgress,
) {
    private val chapterIndex = workshop.chapterIndexOf(lab.id)

    /** The chapter holding the lab, if the catalogue places it in one. */
    val chapter: ChapterInfo? = workshop.chapters.getOrNull(chapterIndex)

    /** The chapter's place in its workshop, from 1. */
    val chapterNumber: Int = chapterIndex + 1

    /** The chapter's labs in path order. */
    val chapterLabs: List<LabInfo> = chapter?.labs.orEmpty().inPathOrder()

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
        viewModelScope.launch {
            myLabsState(auth, userLabs).collect { mine ->
                _uiState.update { it.copy(myLabs = mine) }
                // The learner's own labs have stars of their own on their tiles.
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
        _uiState.update {
            it.copy(
                workshops = content.catalog?.activeFields.orEmpty(),
                progress = progress.summary(content, userLabs),
            )
        }
    }
}
