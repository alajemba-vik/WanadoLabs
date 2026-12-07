package com.wanadolabs.ui.screens.studio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.community.LabListing
import com.wanadolabs.data.community.Publication
import com.wanadolabs.data.community.PublishingRepository
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.library.MineEntry
import com.wanadolabs.ui.screens.library.allMyPublications
import com.wanadolabs.ui.screens.library.mineEntries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_unavailable_lab
import wanadolabs.shared.generated.resources.studio_delete_failed
import wanadolabs.shared.generated.resources.studio_open_failed

data class StudioUiState(
    val workshops: List<WorkshopInfo> = emptyList(),
    val myLabs: MyLabsState = MyLabsState(),
    /** A saved lab is being deleted; Studio waits, so the lab on screen can't change meanwhile. */
    val deleting: Boolean = false,
    /** Why the last saved lab could not be opened or deleted, shown in My labs until the next. */
    val myLabsProblem: UiText? = null,
    /** True once the saved labs have been read from the account (or there is no account). */
    val labsChecked: Boolean = false,
    /** Where each saved lab stands (shared, in review, published...), by its id. */
    val statuses: Map<String, MineEntry> = emptyMap(),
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
    private val sharing: PublishingRepository,
) : ViewModel() {
    /**
     * The learner's publications once read (null until then), to give each saved lab its status.
     */
    private var publications: List<Publication>? = null

    private val _uiState =
        MutableStateFlow(StudioUiState(workshops = content.catalog?.activeFields.orEmpty()))
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    init {
        if (session.fieldId.isEmpty())
            session.fieldId = _uiState.value.workshops.firstOrNull()?.id.orEmpty()
        viewModelScope.launch {
            myLabsState(auth, userLabs).collect { mine ->
                _uiState.update { it.copy(myLabs = mine) }
                regroup()
            }
        }
        viewModelScope.launch {
            if (auth.signedIn) userLabs.refresh()
            // The labs as read, not as the collector above may yet pass them on, so a lab that is
            // there is never taken for gone.
            _uiState.update {
                it.copy(labsChecked = true, myLabs = it.myLabs.copy(labs = userLabs.labs))
            }
            if (auth.signedIn) publishing.load()
        }
        loadStatuses()
    }

    /**
     * Reads where each saved lab stands, for My labs' status chips. Without a connection the chips
     * keep what they showed; a lab with none read yet shows none.
     */
    fun loadStatuses() {
        if (!auth.signedIn) return
        viewModelScope.launch {
            sharing.allMyPublications().onSuccess {
                publications = it
                regroup()
            }
        }
    }

    /**
     * Puts the saved labs and their publications together, hashing lab files off the main thread.
     */
    private suspend fun regroup() {
        val shared = publications ?: return
        val labs = _uiState.value.myLabs.labs
        val statuses =
            withContext(Dispatchers.Default) {
                mineEntries(labs, shared).mapNotNull { entry -> entry.lab?.let { it.id to entry } }
            }
        _uiState.update { it.copy(statuses = statuses.toMap()) }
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

    /** Says in My labs that the saved lab Studio was asked to open is gone (deleted elsewhere). */
    fun savedLabMissing() {
        _uiState.update {
            it.copy(myLabsProblem = UiText.Resource(Res.string.social_unavailable_lab))
        }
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
