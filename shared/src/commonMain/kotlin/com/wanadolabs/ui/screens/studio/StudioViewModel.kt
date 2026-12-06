package com.wanadolabs.ui.screens.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.community.LabListing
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
import wanadolabs.shared.generated.resources.studio_delete_failed
import wanadolabs.shared.generated.resources.studio_open_failed

data class StudioUiState(
    val workshops: List<WorkshopInfo> = emptyList(),
    val myLabs: MyLabsState = MyLabsState(),
    /** A saved lab is being deleted; Studio waits, so the lab on screen can't change meanwhile. */
    val deleting: Boolean = false,
    /** Why the last saved lab could not be opened or deleted, shown in My labs until the next. */
    val myLabsProblem: UiText? = null,
)

/**
 * Lab Studio. The conversation and the lab being made live in [session], and sharing it in
 * [publishing]; both outlive this screen so a draft can be tried on the bench and resumed. This
 * ViewModel adds the workshops and the saved labs.
 */
class StudioViewModel(
    val session: StudioSession,
    val publishing: StudioPublishing,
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
        viewModelScope.launch {
            if (auth.signedIn) {
                userLabs.refresh()
                publishing.load()
            }
        }
    }

    fun send() = unlessDeleting { session.send() }

    fun playExample() = unlessDeleting { session.playExample() }

    fun drawPicture() = unlessDeleting { session.drawPicture() }

    fun save() = unlessDeleting { session.save() }

    /** Opens the saved lab to anyone with its link, with [listing] as its card and page. */
    fun shareByLink(listing: LabListing) = unlessDeleting { publishing.shareByLink(listing) }

    /** Sends the saved lab to moderators for the community library. */
    fun submitToLibrary(listing: LabListing) = unlessDeleting {
        publishing.submitToLibrary(listing)
    }

    /** Shares the saved lab's changes as a new version of its publication. */
    fun updatePublication(listing: LabListing) = unlessDeleting { publishing.update(listing) }

    /** Turns the publication's link off. */
    fun stopSharing() = unlessDeleting { publishing.stopSharing() }

    /** Withdraws the publication for good. */
    fun withdraw() = unlessDeleting { publishing.withdraw() }

    /**
     * Opens a saved lab for changes and says whether it opened. One whose file no longer reads
     * stays closed, and My labs says so.
     */
    fun open(saved: UserLab): Boolean {
        if (_uiState.value.deleting || !session.idle || publishing.busy) return false
        val opened = session.edit(saved)
        val problem = if (opened) null else UiText.Resource(Res.string.studio_open_failed)
        _uiState.update { it.copy(myLabsProblem = problem) }
        if (opened) viewModelScope.launch { publishing.load() }
        return opened
    }

    /** Deletes a saved lab; if it is the one open in Studio, Studio starts over. */
    fun delete(lab: UserLab) {
        if (_uiState.value.deleting || !session.idle || publishing.busy) return
        _uiState.update { it.copy(deleting = true, myLabsProblem = null) }
        viewModelScope.launch {
            try {
                userLabs
                    .delete(lab.id)
                    .onSuccess { if (session.savedId == lab.id) session.startOver() }
                    .onFailure { error ->
                        val problem = UiText.of(error, Res.string.studio_delete_failed)
                        _uiState.update { it.copy(myLabsProblem = problem) }
                    }
            } finally {
                _uiState.update { it.copy(deleting = false) }
            }
        }
    }

    /** Runs [action] unless a saved lab is being deleted, which could change the lab on screen. */
    private fun unlessDeleting(action: suspend () -> Unit) = viewModelScope.launch {
        if (!_uiState.value.deleting) action()
    }
}
