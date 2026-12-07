package com.wanadolabs.ui.screens.home

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.data.model.inPathOrder
import com.wanadolabs.data.progression.Progression
import com.wanadolabs.data.progression.ProgressionRepository
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.ui.screens.pathway.PathwayChapter
import com.wanadolabs.ui.screens.studio.MyLabsState
import com.wanadolabs.ui.screens.studio.myLabsState
import kotlinx.coroutines.Job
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
    /** The workshops whose safety lab the learner has done on this device. */
    val safetyDone: Set<String> = emptySet(),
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
                ?.let { lab ->
                    NextLab(workshop, lab, labs, progress.stars, workshop.id in safetyDone)
                }
        }

    /** True when there are labs and every one of them is done. */
    val allDone: Boolean
        get() = next == null && workshops.any { it.labs.isNotEmpty() }
}

/**
 * The lab Home leads with, its workshop, the rest of its chapter, and the unfinished lab after it.
 * [workshopLabs] are the workshop's labs in path order; [safetyDone] says whether the workshop's
 * safety lab is done.
 */
class NextLab(
    val workshop: WorkshopInfo,
    val lab: LabInfo,
    workshopLabs: List<LabInfo>,
    progress: LabProgress,
    safetyDone: Boolean,
) {
    /**
     * The workshop's safety lab, suggested before a learner's very first lab in it. It is only
     * offered, never required; once any lab of the workshop is done, Home stops suggesting it (the
     * bench offers it again if it refuses an unsafe change).
     */
    val safety: LabInfo? =
        workshop.safety?.labs?.singleOrNull()?.takeIf {
            !safetyDone && workshopLabs.none { lab -> progress.completed(lab.id) }
        }

    /** The chapter holding the lab, with its number and labs, if the catalogue places it in one. */
    val chapter: PathwayChapter? =
        workshop.chapterIndexOf(lab.id)?.let { index -> PathwayChapter.at(workshop, index) }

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
    private val progression: ProgressionRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    /** The signed-in learner's XP and rank as the server confirmed them, once read. */
    private var confirmed: Progression? = null
    private var confirmedJob: Job? = null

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
        if (!auth.signedIn) confirmed = null
        _uiState.update {
            it.copy(
                workshops = content.catalog?.activeFields.orEmpty(),
                progress = progress.summary(content, userLabs).withConfirmed(confirmed),
                safetyDone =
                    content.catalog
                        ?.activeFields
                        .orEmpty()
                        .map { workshop -> workshop.id }
                        .filter(progress::safetyCompleted)
                        .toSet(),
            )
        }
        confirmedJob?.cancel()
        if (auth.signedIn)
            confirmedJob = viewModelScope.launch {
                val uid = auth.account?.uid
                // Unread, Home keeps the device's own numbers; Profile says why it failed.
                progression.progression().onSuccess { value ->
                    if (auth.account?.uid != uid) return@onSuccess
                    confirmed = value
                    // Labs finished on another device count on every page, workshops included.
                    value?.let { progress.adopt(it.officialStars) }
                    _uiState.update {
                        it.copy(progress = progress.summary(content, userLabs).withConfirmed(value))
                    }
                }
            }
    }
}
