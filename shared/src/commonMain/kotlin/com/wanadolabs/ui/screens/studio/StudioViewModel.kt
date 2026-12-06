package com.wanadolabs.ui.screens.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.ui.components.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.studio_workspace_delete_failed
import wanadolabs.shared.generated.resources.studio_workspace_open_failed

data class StudioUiState(
    val workshops: List<WorkshopInfo> = emptyList(),
    val myLabs: MyLabsState = MyLabsState(),
    val deletingId: String? = null,
    val deleteMessage: UiText? = null,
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
        MutableStateFlow(StudioUiState(workshops = content.catalog?.activeFields.orEmpty()))
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        if (session.fieldId.isEmpty())
            session.fieldId = _uiState.value.workshops.firstOrNull()?.id.orEmpty()
        viewModelScope.launch {
            myLabsState(auth, userLabs).collect { mine ->
                _uiState.update { it.copy(myLabs = mine) }
            }
        }
        viewModelScope.launch { if (auth.signedIn) userLabs.refresh() }
    }

    fun send() = viewModelScope.launch {
        if (_uiState.value.deletingId == null) session.send()
    }

    fun playExample() = viewModelScope.launch {
        if (_uiState.value.deletingId == null) session.playExample()
    }

    fun drawPicture() = viewModelScope.launch {
        if (_uiState.value.deletingId == null) session.drawPicture()
    }

    fun save() = viewModelScope.launch {
        if (_uiState.value.deletingId == null) session.save()
    }

    fun reportOpenFailure() {
        _uiState.update {
            it.copy(deleteMessage = UiText.Resource(Res.string.studio_workspace_open_failed))
        }
    }

    /** Deletes a saved lab; if it is the one open in Studio, Studio starts over. */
    fun delete(lab: UserLab) = viewModelScope.launch {
        if (_uiState.value.deletingId != null || session.busy || session.drawing) return@launch
        _uiState.update { it.copy(deletingId = lab.id, deleteMessage = null) }
        try {
            userLabs
                .delete(lab.id)
                .onSuccess {
                    if (session.savedId == lab.id) session.startOver()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            deleteMessage =
                                UiText.of(error, Res.string.studio_workspace_delete_failed)
                        )
                    }
                }
        } finally {
            _uiState.update { it.copy(deletingId = null) }
        }
    }
}
