package com.wanadolabs.ui.screens.studio

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.model.FieldInfo
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.UserLabsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class StudioUiState(
    val fields: List<FieldInfo> = emptyList(),
    val signedIn: Boolean = false,
    val myLabs: List<UserLab> = emptyList(),
    val myLabsSyncing: Boolean = false,
    val myLabsError: String = "",
)

/**
 * Lab Studio. The conversation and the lab being made live in [session], which outlives this screen
 * so a draft can be tried on the bench and resumed; this ViewModel adds the workshops and the saved
 * labs.
 */
class StudioViewModel(
    val session: StudioSession,
    content: ContentRepository,
    private val auth: AuthRepository,
    private val userLabs: UserLabsRepository,
) : ViewModel() {
    private val _uiState =
        MutableStateFlow(
            StudioUiState(fields = content.catalog?.fields.orEmpty().filter { it.active })
        )
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        if (session.fieldId.isEmpty())
            session.fieldId = _uiState.value.fields.firstOrNull()?.id.orEmpty()
        viewModelScope.launch {
            snapshotFlow {
                StudioUiState(
                    _uiState.value.fields,
                    auth.signedIn,
                    userLabs.labs,
                    userLabs.syncing,
                    userLabs.error,
                )
            }
                .collect { next -> _uiState.value = next }
        }
        viewModelScope.launch { if (auth.signedIn) userLabs.refresh() }
    }

    fun save() = viewModelScope.launch { session.save() }

    /** Deletes a saved lab; if it is the one open in Studio, Studio starts over. */
    fun delete(lab: UserLab) = viewModelScope.launch {
        // A lab that couldn't be deleted stays in the list, which is the feedback.
        userLabs.delete(lab.id)
        if (session.savedId == lab.id) session.startOver()
    }
}
