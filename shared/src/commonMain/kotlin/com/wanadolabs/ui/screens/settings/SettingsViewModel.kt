package com.wanadolabs.ui.screens.settings

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.ui.theme.Motion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val puffPuffOn: Boolean = true,
    val walkthroughsOn: Boolean = true,
    val hapticsOn: Boolean = true,
    val namesOn: Boolean = false,
    val reduceMotion: Boolean = false,
    /** The signed-in account's email, or null when nobody is signed in. */
    val signedInAs: String? = null,
)

/** The learner's preferences for coaching, the bench and motion, and their account. */
class SettingsViewModel(
    private val progress: ProgressRepository,
    private val auth: AuthRepository,
    private val userLabs: UserLabsRepository,
) : ViewModel() {
    private val _uiState =
        MutableStateFlow(
            SettingsUiState(
                progress.puffPuffOn,
                progress.walkthroughsOn,
                progress.hapticsOn,
                progress.namesOn,
                Motion.reduced,
            )
        )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            snapshotFlow { auth.account?.email }
                .collect { email -> _uiState.update { it.copy(signedInAs = email) } }
        }
    }

    fun togglePuffPuff() = change { progress.puffPuffOn = !progress.puffPuffOn }

    fun toggleWalkthroughs() = change { progress.walkthroughsOn = !progress.walkthroughsOn }

    fun toggleHaptics() = change { progress.hapticsOn = !progress.hapticsOn }

    fun toggleNames() = change { progress.namesOn = !progress.namesOn }

    fun toggleReduceMotion() = change { Motion.reduce(!Motion.reduced) }

    /** Applies one preference change, then publishes every preference from where it is stored. */
    private fun change(apply: () -> Unit) {
        apply()
        _uiState.update {
            it.copy(
                puffPuffOn = progress.puffPuffOn,
                walkthroughsOn = progress.walkthroughsOn,
                hapticsOn = progress.hapticsOn,
                namesOn = progress.namesOn,
                reduceMotion = Motion.reduced,
            )
        }
    }

    /** Signs out and forgets the device copy of the person's labs. */
    fun signOut() {
        auth.signOut()
        userLabs.clear()
    }
}
