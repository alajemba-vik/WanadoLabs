package com.wanadolabs.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.safety.ReportReason
import com.wanadolabs.data.safety.SafetyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_error

/** Blocking or reporting one learner: whether it is being sent, and why it last failed. */
data class LearnerSafetyState(val busy: Boolean = false, val problem: UiText? = null)

/**
 * Blocks or reports the learner a page shows (a standing, a lab's author). There is no directory of
 * learners: only someone the reader can already see can be blocked or reported.
 */
class LearnerSafetyViewModel(private val safety: SafetyRepository) : ViewModel() {
    private val _state = MutableStateFlow(LearnerSafetyState())
    val state: StateFlow<LearnerSafetyState> = _state.asStateFlow()

    /** Blocks learner [id], then calls [onDone]. */
    fun block(id: String, onDone: () -> Unit) = send({ safety.block(id) }, onDone)

    /** Reports learner [id] for [reason] with [note], then calls [onDone]. */
    fun report(
        id: String,
        reason: ReportReason,
        note: String,
        onDone: () -> Unit,
    ) = send({ safety.reportLearner(id, reason, note) }, onDone)

    private fun send(action: suspend () -> Result<Unit>, onDone: () -> Unit) {
        if (_state.value.busy) return
        _state.value = LearnerSafetyState(busy = true)
        viewModelScope.launch {
            action()
                .onSuccess {
                    _state.value = LearnerSafetyState()
                    onDone()
                }
                .onFailure {
                    _state.value =
                        LearnerSafetyState(problem = UiText.of(it, Res.string.social_error))
                }
        }
    }
}
