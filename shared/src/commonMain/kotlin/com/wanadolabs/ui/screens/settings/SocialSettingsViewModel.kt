package com.wanadolabs.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.data.community.ModerationRepository
import com.wanadolabs.data.identity.LearnerSummary
import com.wanadolabs.data.identity.ProfileRepository
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.safety.BlockedLearner
import com.wanadolabs.data.safety.SafetyRepository
import com.wanadolabs.data.safety.SocialPreferences
import com.wanadolabs.ui.components.UiText
import com.wanadolabs.ui.screens.SocialActions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The account's social settings: preferences, blocked learners, and whether they moderate. */
data class SocialSettingsState(
    val preferences: SocialPreferences? = null,
    val blocked: List<BlockedLearner> = emptyList(),
    val names: Map<String, LearnerSummary?> = emptyMap(),
    val next: PageCursor? = null,
    val moderator: Boolean = false,
    val busy: Boolean = false,
    val problem: UiText? = null,
)

/**
 * Settings for a signed-in learner: rematch invitations and which activity they hear about (saved
 * on the server, so they follow the account), and the learners they blocked.
 */
class SocialSettingsViewModel(
    private val safety: SafetyRepository,
    private val profiles: ProfileRepository,
    private val moderation: ModerationRepository,
    private val auth: AuthRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(SocialSettingsState())
    val state: StateFlow<SocialSettingsState> = _state.asStateFlow()
    private val actions =
        SocialActions(
            viewModelScope,
            { busy -> _state.update { it.copy(busy = busy) } },
            { problem -> _state.update { it.copy(problem = problem) } },
        )

    /** Reads the preferences, the first page of blocked learners and the moderator role. */
    fun refresh() {
        if (!auth.signedIn) {
            _state.value = SocialSettingsState()
            return
        }
        actions.run {
            val preferences = safety.preferences().getOrThrow()
            val moderator = moderation.isModerator().getOrThrow()
            _state.update { it.copy(preferences = preferences, moderator = moderator) }
            readBlocked(append = false)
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

    /** Reads the next page of blocked learners. */
    fun more() = actions.run { readBlocked(append = true) }

    /** Turns rematch invitations on or off. */
    fun toggleRematch() = save { it.copy(allowRematchInvites = !it.allowRematchInvites) }

    /** Mutes [categories] of activity, or hears about them again. */
    fun toggleCategories(categories: Set<ActivityCategory>) = save {
        val enabled = categories.none { category -> category in it.mutedActivity }
        it.copy(
            mutedActivity =
                if (enabled) it.mutedActivity + categories else it.mutedActivity - categories
        )
    }

    private fun save(change: (SocialPreferences) -> SocialPreferences) = actions.run {
        val current = _state.value.preferences ?: return@run
        val updated = change(current)
        safety.savePreferences(updated).getOrThrow()
        _state.update { it.copy(preferences = updated) }
    }

    /** Unblocks learner [id]. */
    fun unblock(id: String) = actions.run {
        safety.unblock(id).getOrThrow()
        _state.update { it.copy(blocked = it.blocked.filterNot { learner -> learner.uid == id }) }
    }
}
