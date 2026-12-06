package com.wanadolabs.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.data.safety.AccountDeletion
import com.wanadolabs.data.safety.BlockedLearner
import com.wanadolabs.data.safety.SafetyRepository
import com.wanadolabs.data.safety.SocialPreferences
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.components.dataProblemWords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_error

data class SocialSettingsState(
    val preferences: SocialPreferences? = null,
    val blocked: List<BlockedLearner> = emptyList(),
    val names: Map<String, LearnerSummary?> = emptyMap(),
    val next: PageCursor? = null,
    val busy: Boolean = false,
    val deleting: Boolean = false,
    val problem: UiText? = null,
)

/** Account-wide social preferences are saved through the backend, not local switch flags. */
class SocialSettingsViewModel(
    private val safety: SafetyRepository,
    private val profiles: ProfileRepository,
    private val deletion: AccountDeletion,
    private val auth: AuthRepository,
    private val labs: UserLabsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(SocialSettingsState())
    val state = _state.asStateFlow()

    fun refresh() {
        if (!auth.signedIn) {
            _state.value = SocialSettingsState()
            return
        }
        perform {
            val preferences = safety.preferences().getOrThrow()
            val deleting = deletion.unfinished().getOrThrow()
            _state.update { it.copy(preferences = preferences, deleting = deleting) }
            readBlocked(false)
        }
    }

    private suspend fun readBlocked(append: Boolean) {
        val page = safety.blocked(if (append) _state.value.next else null).getOrThrow()
        val names = profiles.learners(page.learners.map { it.uid }).getOrThrow()
        _state.update {
            it.copy(
                blocked = if (append) it.blocked + page.learners else page.learners,
                next = page.next,
                names = it.names + names,
            )
        }
    }

    fun more() = perform { readBlocked(true) }

    fun toggleRematch() = save { it.copy(allowRematchInvites = !it.allowRematchInvites) }

    fun toggleCategories(categories: Set<ActivityCategory>) = save {
        val enabled = categories.none { category -> category in it.mutedActivity }
        it.copy(
            mutedActivity =
                if (enabled) it.mutedActivity + categories else it.mutedActivity - categories
        )
    }

    private fun save(change: (SocialPreferences) -> SocialPreferences) = perform {
        val current = _state.value.preferences ?: return@perform
        val updated = change(current)
        safety.savePreferences(updated).getOrThrow()
        _state.update { it.copy(preferences = updated) }
    }

    fun unblock(id: String) = perform {
        safety.unblock(id).getOrThrow()
        _state.update { it.copy(blocked = it.blocked.filterNot { learner -> learner.uid == id }) }
    }

    fun delete(password: String, onDone: () -> Unit) = perform {
        deletion.delete(password).getOrThrow()
        labs.clear()
        _state.value = SocialSettingsState()
        onDone()
    }

    private fun perform(action: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, problem = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update {
                    it.copy(
                        problem =
                            dataProblemWords(error) ?: UiText.Resource(Res.string.social_error)
                    )
                }
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }
}
