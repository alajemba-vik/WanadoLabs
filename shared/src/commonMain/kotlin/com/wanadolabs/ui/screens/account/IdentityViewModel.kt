package com.wanadolabs.ui.screens.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.community.CommunityRepository
import com.wanadolabs.data.community.CreatorSummary
import com.wanadolabs.data.identity.Avatar
import com.wanadolabs.data.identity.IdentityChoice
import com.wanadolabs.data.identity.OwnProfile
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.progression.Progression
import com.wanadolabs.data.progression.ProgressionRepository
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.ui.components.UiText
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_error

/** The learner's identity, rank and contributions, as Profile shows them. */
data class IdentityUiState(
    val profile: OwnProfile? = null,
    /** Whether [profile] has been read from the server, so a null one means there is none. */
    val profileChecked: Boolean = false,
    val progression: Progression? = null,
    val contributions: CreatorSummary? = null,
    val busy: Boolean = false,
    val problem: UiText? = null,
)

/** The learner's public identity (name, username, avatar), their rank and their creator counts. */
class IdentityViewModel(
    private val profiles: ProfileRepository,
    private val progression: ProgressionRepository,
    private val community: CommunityRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(IdentityUiState())
    val state: StateFlow<IdentityUiState> = _state.asStateFlow()
    private var loading: Job? = null

    /** Refreshes after sign-in or a completed experiment. */
    fun refresh() {
        loading?.cancel()
        if (!auth.signedIn) {
            _state.value = IdentityUiState()
            return
        }
        loading = viewModelScope.launch {
            _state.update { it.copy(busy = true, problem = null) }
            read()
            _state.update { it.copy(busy = false) }
        }
    }

    private suspend fun read() {
        val uid = auth.account?.uid ?: return
        profiles
            .ownProfile()
            .onSuccess { profile ->
                if (auth.account?.uid != uid) return@onSuccess
                _state.update { it.copy(profile = profile, profileChecked = true) }
                if (profile != null) {
                    progression
                        .progression()
                        .onSuccess { value ->
                            _state.update { it.copy(progression = value) }
                        }
                        .onFailure(::problem)
                    community
                        .creatorSummary(profile.uid)
                        .onSuccess { value ->
                            _state.update { it.copy(contributions = value) }
                        }
                        .onFailure(::problem)
                }
            }
            .onFailure(::problem)
    }

    /**
     * Sets up or changes the learner's identity. A username change is its own write: if it fails
     * after the name and avatar saved, the page says so rather than hiding it.
     */
    fun save(name: String, username: String, avatar: Avatar, onSaved: () -> Unit) {
        if (_state.value.busy || !auth.signedIn) return
        val profile = _state.value.profile
        viewModelScope.launch {
            _state.update { it.copy(busy = true, problem = null) }
            val result =
                if (profile == null) {
                    profiles.setUp(IdentityChoice(username, name, avatar)).map {}
                } else {
                    val identity = profiles.updateIdentity(name, avatar)
                    if (identity.isSuccess && username != profile.username)
                        profiles.changeUsername(username)
                    else identity
                }
            result.onFailure(::problem)
            read()
            _state.update { it.copy(busy = false) }
            if (result.isSuccess) onSaved()
        }
    }

    /** Marks the announcement of [rank] as seen. */
    fun acknowledge(rank: Rank) {
        progression.acknowledgeRank(rank)
        _state.update { state ->
            state.copy(progression = state.progression?.copy(newRank = null))
        }
    }

    private fun problem(error: Throwable) {
        _state.update { it.copy(problem = UiText.of(error, Res.string.social_error)) }
    }
}
