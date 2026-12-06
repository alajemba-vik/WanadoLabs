package com.wanadolabs.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.data.safety.ReportKind
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_block
import wanadolabs.shared.generated.resources.social_block_confirm
import wanadolabs.shared.generated.resources.social_cancel
import wanadolabs.shared.generated.resources.social_report_learner
import wanadolabs.shared.generated.resources.social_reported
import wanadolabs.shared.generated.resources.social_safety
import wanadolabs.shared.generated.resources.social_safety_actions

/** The dialogs of [LearnerSafetyLink], one at a time. */
private enum class SafetyStep {
    OPTIONS,
    BLOCK,
    REPORT,
}

/**
 * A small link under a learner's name that offers reporting them or blocking them, each behind its
 * own confirmation. [onBlocked] lets the page read again without them.
 */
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
    val close = { step = null }
    when (opened) {
        SafetyStep.OPTIONS ->
            WorkshopDialog(stringResource(Res.string.social_safety), close) {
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
        SafetyStep.BLOCK ->
            WorkshopDialog(stringResource(Res.string.social_block), { if (!state.busy) close() }) {
                Txt(stringResource(Res.string.social_block_confirm), Type.body, Ink.ink2)
                state.problem?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
                DialogActions(
                    primary = stringResource(Res.string.social_block),
                    onPrimary = {
                        model.block(id) {
                            close()
                            onBlocked()
                        }
                    },
                    secondary = stringResource(Res.string.social_cancel),
                    onSecondary = close,
                    destructive = true,
                )
            }
        SafetyStep.REPORT ->
            ReportDialog(
                stringResource(Res.string.social_report_learner),
                ReportKind.LEARNER,
                state.busy,
                state.problem,
                { reason, note ->
                    model.report(id, reason, note) {
                        close()
                        reported = true
                    }
                },
                close,
            )
    }
}
