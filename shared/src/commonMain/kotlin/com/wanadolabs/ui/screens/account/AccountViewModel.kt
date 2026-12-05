package com.wanadolabs.ui.screens.account

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.model.Account
import com.wanadolabs.data.model.LabProgress
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.model.WorkshopInfo
import com.wanadolabs.data.model.labId
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.ContentRepository
import com.wanadolabs.data.repository.ProgressRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.navigation.ProfileMode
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
const val MIN_PASSWORD_LENGTH = 6

/** What the sign-in form says: a problem to fix, or good news such as a reset email sent. */
data class FormMessage(val text: UiText, val isGood: Boolean)

data class AccountUiState(
    val account: Account? = null,
    val fields: List<WorkshopInfo> = emptyList(),
    /** Catalog labs only: the learning journey. */
    val journey: LabProgress = LabProgress(),
    /** Catalog and own labs, for the tiles. */
    val progress: LabProgress = LabProgress(),
    val totalLabs: Int = 0,
    val myLabs: List<UserLab> = emptyList(),
    /** The sign-in or sign-up form: waiting for the server, and what it said. */
    val formBusy: Boolean = false,
    val formMessage: FormMessage? = null,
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
        val catalog = content.catalog
        val ids = catalog?.labs.orEmpty().map { it.id }
        val mine = userLabs.labs.map { it.labId }
        _uiState.update {
            it.copy(
                fields = catalog?.activeFields.orEmpty().filter { it.labs.isNotEmpty() },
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
    fun submit(form: ProfileMode, name: String, email: String, password: String) {
        if (_uiState.value.formBusy) return
        val signUp = form == ProfileMode.SIGN_UP
        when {
            email.isBlank() || password.isBlank() ->
                return problem(UiText.Resource(Res.string.account_error_missing))
            signUp && password.length < MIN_PASSWORD_LENGTH ->
                return problem(UiText.Resource(Res.string.account_error_short, MIN_PASSWORD_LENGTH))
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
        it.copy(formMessage = FormMessage(text, good))
    }
}
