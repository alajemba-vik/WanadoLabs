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
    /** The dialog asking to reset WanadoLabs is open. */
    val confirmingReset: Boolean = false,
    /** The last reset failed; the dialog stays open and says so. */
    val resetFailed: Boolean = false,
    /** The dialog asking to sign out is open. */
    val confirmingSignOut: Boolean = false,
)

/**
 * The learner's preferences for coaching, the bench and motion, their account, and starting again
 * from scratch.
 */
class SettingsViewModel(
    private val progress: ProgressRepository,
    private val auth: AuthRepository,
    private val userLabs: UserLabsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState().withStoredPreferences())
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
        _uiState.update { it.withStoredPreferences() }
    }

    private fun SettingsUiState.withStoredPreferences() =
        copy(
            puffPuffOn = progress.puffPuffOn,
            walkthroughsOn = progress.walkthroughsOn,
            hapticsOn = progress.hapticsOn,
            namesOn = progress.namesOn,
            reduceMotion = Motion.reduced,
        )

    fun askToReset() = _uiState.update { it.copy(confirmingReset = true, resetFailed = false) }

    fun cancelReset() = _uiState.update { it.copy(confirmingReset = false) }

    /**
     * Clears the learner's progress (their settings, account and own labs stay), then calls
     * [onReset] to start them afresh. A failure keeps the dialog open and says so.
     */
    fun reset(onReset: () -> Unit) {
        progress
            .reset()
            .onSuccess {
                _uiState.update { it.copy(confirmingReset = false) }
                onReset()
            }
            .onFailure { _uiState.update { it.copy(resetFailed = true) } }
    }

    fun askToSignOut() = _uiState.update { it.copy(confirmingSignOut = true) }

    fun cancelSignOut() = _uiState.update { it.copy(confirmingSignOut = false) }

    /** Signs out and forgets the device copy of the person's labs. */
    fun signOut() {
        _uiState.update { it.copy(confirmingSignOut = false) }
        auth.signOut()
        userLabs.clear()
    }
}
