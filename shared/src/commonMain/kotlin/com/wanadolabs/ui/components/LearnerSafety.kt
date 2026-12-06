package com.wanadolabs.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.wanadolabs.data.safety.ReportReason
import com.wanadolabs.data.safety.SafetyPolicy
import com.wanadolabs.data.safety.SafetyRepository
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.*

data class LearnerSafetyState(val busy: Boolean = false, val problem: UiText? = null)

/** Safety operations target an explicitly selected learner; no public contact directory. */
class LearnerSafetyViewModel(private val safety: SafetyRepository) : ViewModel() {
    private val _state = MutableStateFlow(LearnerSafetyState())
    val state = _state.asStateFlow()

    fun block(id: String, onDone: () -> Unit) = perform({ safety.block(id) }, onDone)

    fun report(id: String, reason: ReportReason, note: String, onDone: () -> Unit) =
        perform({ safety.reportLearner(id, reason, note) }, onDone)

    private fun perform(action: suspend () -> Result<Unit>, onDone: () -> Unit) {
        if (_state.value.busy) return
        _state.value = LearnerSafetyState(busy = true)
        viewModelScope.launch {
            action()
                .fold(
                    {
                        _state.value = LearnerSafetyState()
                        onDone()
                    },
                    {
                        _state.value =
                            LearnerSafetyState(
                                problem =
                                    dataProblemWords(it) ?: UiText.Resource(Res.string.social_error)
                            )
                    },
                )
        }
    }
}

private enum class SafetyStep {
    OPTIONS,
    BLOCK,
    REPORT,
}

/** Reporting and blocking are separate, deliberate actions with confirmation. */
@Composable
fun LearnerSafetyLink(id: String, onBlocked: () -> Unit) {
    var step by remember(id) { mutableStateOf<SafetyStep?>(null) }
    var reported by remember(id) { mutableStateOf(false) }
    LinkButton(
        stringResource(Res.string.social_safety_actions),
        { step = SafetyStep.OPTIONS },
        style = Type.captionStrong,
    )
    if (reported) Txt(stringResource(Res.string.social_reported), Type.caption, Ink.mintDark)
    val opened = step ?: return
    val model: LearnerSafetyViewModel = koinViewModel(key = "safety-$id")
    val state by model.state.collectAsStateWithLifecycle()
    WorkshopDialog(stringResource(Res.string.social_safety), { if (!state.busy) step = null }) {
        when (opened) {
            SafetyStep.OPTIONS -> {
                QuietButton(
                    stringResource(Res.string.social_report_learner),
                    { step = SafetyStep.REPORT },
                    Modifier.fillMaxWidth(),
                )
                QuietButton(
                    stringResource(Res.string.social_block),
                    { step = SafetyStep.BLOCK },
                    Modifier.fillMaxWidth(),
                )
            }
            SafetyStep.BLOCK -> {
                Txt(stringResource(Res.string.social_block_confirm), Type.body, Ink.ink2)
                if (!state.busy)
                    DialogActions(
                        primary = stringResource(Res.string.social_block),
                        onPrimary = {
                            model.block(id) {
                                step = null
                                onBlocked()
                            }
                        },
                        secondary = stringResource(Res.string.social_cancel),
                        onSecondary = { step = null },
                        destructive = true,
                    )
            }
            SafetyStep.REPORT -> {
                var reason by remember { mutableStateOf(ReportReason.INAPPROPRIATE) }
                var note by remember { mutableStateOf("") }
                val options =
                    listOf(
                        ReportReason.INAPPROPRIATE,
                        ReportReason.HARASSMENT,
                        ReportReason.PERSONAL_INFO,
                    )
                options.forEach { option ->
                    Chip(
                        stringResource(
                            when (option) {
                                ReportReason.HARASSMENT -> Res.string.social_report_harassment
                                ReportReason.PERSONAL_INFO -> Res.string.social_report_personal
                                else -> Res.string.social_report_inappropriate
                            }
                        ),
                        option == reason,
                        { reason = option },
                        Modifier.fillMaxWidth(),
                    )
                }
                TextInput(
                    stringResource(Res.string.social_report_learner_note),
                    note,
                    { note = it.take(SafetyPolicy.REPORT_NOTE_MAX) },
                    Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 8,
                    enabled = !state.busy,
                )
                PushButton(
                    stringResource(Res.string.social_send_report),
                    {
                        model.report(id, reason, note) {
                            step = null
                            reported = true
                        }
                    },
                    Modifier.fillMaxWidth(),
                    enabled = !state.busy,
                )
            }
        }
        SocialProblem(state.problem, state.busy) { step = SafetyStep.OPTIONS }
    }
}
