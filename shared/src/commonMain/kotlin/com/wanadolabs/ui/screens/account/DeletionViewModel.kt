package com.wanadolabs.ui.screens.account

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.model.AccountException
import com.wanadolabs.data.model.AccountProblem
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.data.safety.AccountDeletion
import com.wanadolabs.ui.components.UiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.problem_wrong_password
import wanadolabs.shared.generated.resources.social_error

/** Deleting the account: whether an earlier deletion stopped part way, and the one under way. */
data class DeletionState(
    val unfinished: Boolean = false,
    val busy: Boolean = false,
    val problem: UiText? = null,
)

/**
 * Deletes the signed-in learner's account after they confirm their password. When they sign in (or
 * open the app signed in) it checks whether an earlier deletion stopped part way, so the app can
 * ask them to finish it.
 */
class DeletionViewModel(
    private val deletion: AccountDeletion,
    private val auth: AuthRepository,
    private val labs: UserLabsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(DeletionState())
    val state: StateFlow<DeletionState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            snapshotFlow { auth.account?.uid }
                .distinctUntilChanged()
                .collect { uid -> if (uid == null) _state.value = DeletionState() else check() }
        }
    }

    private suspend fun check() {
        deletion
            .unfinished()
            .onSuccess { unfinished -> _state.update { it.copy(unfinished = unfinished) } }
            .onFailure { error -> _state.update { it.copy(problem = error.words()) } }
    }

    /** Deletes the account with [password], then calls [onDeleted]; a failure is said. */
    fun delete(password: String, onDeleted: () -> Unit) {
        if (_state.value.busy || password.isBlank()) return
        _state.update { it.copy(busy = true, problem = null) }
        viewModelScope.launch {
            try {
                deletion.delete(password).getOrThrow()
                labs.clear()
                _state.value = DeletionState()
                onDeleted()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _state.update { it.copy(busy = false, problem = error.words()) }
            }
        }
    }

    /** Signs out instead of finishing an interrupted deletion; it is asked again next sign-in. */
    fun signOut() {
        auth.signOut()
        labs.clear()
        _state.value = DeletionState()
    }

    /** Clears the last failure, when the dialog closes. */
    fun dismissProblem() = _state.update { it.copy(problem = null) }

    /** The email is the account's own, so a refused sign-in can only be the password. */
    private fun Throwable.words(): UiText =
        if ((this as? AccountException)?.problem == AccountProblem.WRONG_CREDENTIALS)
            UiText.Resource(Res.string.problem_wrong_password)
        else UiText.of(this, Res.string.social_error)
}
