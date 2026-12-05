package com.wanadolabs.ui.screens.account

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.model.Account
import com.wanadolabs.data.model.FieldInfo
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountUiState(
    val account: Account? = null,
    val fields: List<FieldInfo> = emptyList(),
    /** Catalog labs only: the learning journey. */
    val journey: LabProgress = LabProgress(),
    /** Catalog and own labs, for the tiles. */
    val progress: LabProgress = LabProgress(),
    val totalLabs: Int = 0,
    val myLabs: List<UserLab> = emptyList(),
    /** The sign-in or sign-up form: waiting for the server, and what it said. */
    val formBusy: Boolean = false,
    val formMessage: String = "",
    val formMessageIsGood: Boolean = false,
)

/**
 * The profile page: who is signed in, progress kept on this device, the person's own labs, and
 * signing in.
 */
class AccountViewModel(
    private val content: ContentRepository,
    private val progress: ProgressRepository,
    private val auth: AuthRepository,
    private val userLabs: UserLabsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AccountUiState())
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    init {
        refresh()
        viewModelScope.launch {
            snapshotFlow { auth.account to userLabs.labs }
                .collect { (account, labs) ->
                    _uiState.update { it.copy(account = account, myLabs = labs) }
                    refresh()
                }
        }
    }

    fun refresh() {
        val ids = content.catalog?.fields.orEmpty().flatMap { it.labs }.map { it.id }
        val mine = userLabs.labs.map { USER_LAB_PREFIX + it.id }
        _uiState.update {
            it.copy(
                fields =
                    content.catalog?.fields.orEmpty().filter { f ->
                        f.active && f.labs.isNotEmpty()
                    },
                journey = progress.snapshot(ids),
                progress = progress.snapshot(ids + mine),
                totalLabs = ids.size,
            )
        }
    }

    /**
     * Creates an account or signs in, then fetches the person's labs. Problems are shown on the
     * form.
     */
    fun submit(signUp: Boolean, name: String, email: String, password: String) {
        val state = _uiState.value
        if (state.formBusy) return
        when {
            email.isBlank() || password.isBlank() ->
                return formMessage("Enter your email and a password.", good = false)
            signUp && password.length < 6 ->
                return formMessage("Your password needs at least 6 characters.", good = false)
        }
        _uiState.update { it.copy(formBusy = true, formMessage = "") }
        viewModelScope.launch {
            try {
                if (signUp) auth.signUp(name, email, password) else auth.signIn(email, password)
                userLabs.refresh()
            } catch (e: Exception) {
                formMessage(e.message ?: "Something went wrong.", good = false)
            }
            _uiState.update { it.copy(formBusy = false) }
        }
    }

    fun sendPasswordReset(email: String) {
        if (email.isBlank()) return formMessage("Type your email above first.", good = false)
        viewModelScope.launch {
            try {
                auth.sendPasswordReset(email)
                formMessage("We sent a reset link to $email.", good = true)
            } catch (e: Exception) {
                formMessage(e.message ?: "Could not send the email.", good = false)
            }
        }
    }

    fun clearFormMessage() = _uiState.update { it.copy(formMessage = "") }

    private fun formMessage(text: String, good: Boolean) = _uiState.update {
        it.copy(formMessage = text, formMessageIsGood = good)
    }
}
