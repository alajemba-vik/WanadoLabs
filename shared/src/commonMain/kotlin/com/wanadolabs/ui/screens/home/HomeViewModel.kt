package com.wanadolabs.ui.screens.home

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.LabInfo
import com.wanadolabs.data.model.LabProgress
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
     * The first unfinished lab across the workshops, and its workshop: Home's one primary
     * destination.
     */
    val next: Pair<FieldInfo, LabInfo>?
        get() = fields.firstNotNullOfOrNull { field ->
            field.labs
                .sortedBy { it.order }
                .firstOrNull { !progress.completed(it.id) }
                ?.let { field to it }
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
