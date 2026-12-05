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
import com.wanadolabs.ui.components.UiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.account_error_generic
import wanadolabs.shared.generated.resources.account_error_missing
import wanadolabs.shared.generated.resources.account_error_short
import wanadolabs.shared.generated.resources.account_reset_failed
import wanadolabs.shared.generated.resources.account_reset_need_email
import wanadolabs.shared.generated.resources.account_reset_sent

/** The shortest password the account service accepts. */
const val MIN_PASSWORD = 6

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
    val formMessage: UiText? = null,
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
                return problem(UiText.Resource(Res.string.account_error_missing))
            signUp && password.length < MIN_PASSWORD ->
                return problem(UiText.Resource(Res.string.account_error_short, MIN_PASSWORD))
        }
        _uiState.update { it.copy(formBusy = true, formMessage = null) }
        viewModelScope.launch {
            val signedIn =
                if (signUp) auth.signUp(name, email, password) else auth.signIn(email, password)
            signedIn
                .onSuccess { userLabs.refresh() }
                .onFailure { problem(UiText.of(it, Res.string.account_error_generic)) }
            _uiState.update { it.copy(formBusy = false) }
        }
    }

    fun sendPasswordReset(email: String) {
        if (email.isBlank()) return problem(UiText.Resource(Res.string.account_reset_need_email))
        viewModelScope.launch {
            auth
                .sendPasswordReset(email)
                .onSuccess {
                    formMessage(UiText.Resource(Res.string.account_reset_sent, email), good = true)
                }
                .onFailure { problem(UiText.of(it, Res.string.account_reset_failed)) }
        }
    }

    fun clearFormMessage() = _uiState.update { it.copy(formMessage = null) }

    private fun problem(text: UiText) = formMessage(text, good = false)

    private fun formMessage(text: UiText, good: Boolean) = _uiState.update {
        it.copy(formMessage = text, formMessageIsGood = good)
    }
}
