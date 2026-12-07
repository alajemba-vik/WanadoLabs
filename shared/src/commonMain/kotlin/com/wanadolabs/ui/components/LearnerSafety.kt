package com.wanadolabs.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wanadolabs.AppConfig
import com.wanadolabs.data.safety.ReportKind
import com.wanadolabs.ui.theme.Dim
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.social_block_confirm_named
import wanadolabs.shared.generated.resources.social_block_named
import wanadolabs.shared.generated.resources.social_cancel
import wanadolabs.shared.generated.resources.social_done
import wanadolabs.shared.generated.resources.social_learner_actions
import wanadolabs.shared.generated.resources.social_report_named
import wanadolabs.shared.generated.resources.social_report_or_block
import wanadolabs.shared.generated.resources.social_report_sent
import wanadolabs.shared.generated.resources.social_reported

/** Something a learner's menu offers besides reporting and blocking, such as challenging them. */
class LearnerAction(val label: String, val onClick: () -> Unit)

/** The dialogs of a learner's menu, one at a time. */
private enum class SafetyStep {
    OPTIONS,
    BLOCK,
    REPORT,
    REPORTED,
}

/**
 * The ⋯ button at the end of another learner's row (never the reader's own). It opens a menu named
 * for them: any [actions] (challenge them), then "Report {name}" and "Block {name}", each behind
 * its own confirmation. [onBlocked] lets the page read again without them.
 */
@Composable
fun LearnerMenu(
    id: String,
    name: String,
    onBlocked: () -> Unit,
    actions: List<LearnerAction> = emptyList(),
) {
    // Actions such as "Challenge {name}" send an invitation that arrives in the Activity centre.
    val offered = actions.takeIf { AppConfig.ACTIVITY_CENTRE }.orEmpty()
    if (!AppConfig.SAFETY_TOOLS && offered.isEmpty()) return
    var step by remember(id) { mutableStateOf<SafetyStep?>(null) }
    CircleButton(
        stringResource(Res.string.social_learner_actions, name),
        Glyph.More,
        { step = SafetyStep.OPTIONS },
        fill = Ink.surfaceMuted,
        size = Dim.touch,
    )
    step?.let { SafetyDialogs(id, name, it, offered, { next -> step = next }, onBlocked) }
}

/**
 * "Report or block {name}" under a learner's name where there is no row for a menu, such as a lab's
 * author. Opens the same dialogs as [LearnerMenu].
 */
@Composable
fun LearnerSafetyLink(
    id: String,
    name: String,
    onBlocked: () -> Unit,
) {
    if (!AppConfig.SAFETY_TOOLS) return
    var step by remember(id) { mutableStateOf<SafetyStep?>(null) }
    LinkButton(
        stringResource(Res.string.social_report_or_block, name),
        { step = SafetyStep.OPTIONS },
        style = Type.captionStrong,
    )
    step?.let { SafetyDialogs(id, name, it, emptyList(), { next -> step = next }, onBlocked) }
}

@Composable
private fun SafetyDialogs(
    id: String,
    name: String,
    step: SafetyStep,
    actions: List<LearnerAction>,
    go: (SafetyStep?) -> Unit,
    onBlocked: () -> Unit,
) {
    val model: LearnerSafetyViewModel = koinViewModel(key = "safety-$id")
    val state by model.state.collectAsStateWithLifecycle()
    val close = { go(null) }
    when (step) {
        SafetyStep.OPTIONS ->
            WorkshopDialog(name, close) {
                actions.forEach { action ->
                    QuietButton(
                        action.label,
                        {
                            close()
                            action.onClick()
                        },
                        Modifier.fillMaxWidth(),
                    )
                }
                if (AppConfig.SAFETY_TOOLS) {
                    QuietButton(
                        stringResource(Res.string.social_report_named, name),
                        { go(SafetyStep.REPORT) },
                        Modifier.fillMaxWidth(),
                    )
                    QuietButton(
                        stringResource(Res.string.social_block_named, name),
                        { go(SafetyStep.BLOCK) },
                        Modifier.fillMaxWidth(),
                    )
                }
            }
        SafetyStep.BLOCK ->
            WorkshopDialog(
                stringResource(Res.string.social_block_named, name),
                { if (!state.busy) close() },
            ) {
                Txt(
                    stringResource(Res.string.social_block_confirm_named, name),
                    Type.body,
                    Ink.ink2,
                )
                state.problem?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
                DialogActions(
                    primary = stringResource(Res.string.social_block_named, name),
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
                stringResource(Res.string.social_report_named, name),
                ReportKind.LEARNER,
                state.busy,
                state.problem,
                { reason, note -> model.report(id, reason, note) { go(SafetyStep.REPORTED) } },
                close,
            )
        SafetyStep.REPORTED ->
            WorkshopDialog(stringResource(Res.string.social_reported), close) {
                Txt(stringResource(Res.string.social_report_sent, name), Type.body, Ink.ink2)
                DialogActions(stringResource(Res.string.social_done), close)
            }
    }
}
