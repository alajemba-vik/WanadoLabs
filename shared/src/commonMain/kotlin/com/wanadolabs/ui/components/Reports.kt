package com.wanadolabs.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.wanadolabs.data.community.ModerationReason
import com.wanadolabs.data.safety.ReportKind
import com.wanadolabs.data.safety.ReportReason
import com.wanadolabs.data.safety.SafetyPolicy
import com.wanadolabs.ui.theme.Ink
import com.wanadolabs.ui.theme.Space
import com.wanadolabs.ui.theme.Type
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.reason_broken
import wanadolabs.shared.generated.resources.reason_harassment
import wanadolabs.shared.generated.resources.reason_harmful
import wanadolabs.shared.generated.resources.reason_inappropriate
import wanadolabs.shared.generated.resources.reason_misleading_science
import wanadolabs.shared.generated.resources.reason_personal_info
import wanadolabs.shared.generated.resources.reason_promotion
import wanadolabs.shared.generated.resources.social_report_note
import wanadolabs.shared.generated.resources.social_report_reason
import wanadolabs.shared.generated.resources.social_send_report

/** The words for why something is reported. */
fun ReportReason.label(): StringResource =
    when (this) {
        ReportReason.INAPPROPRIATE -> Res.string.reason_inappropriate
        ReportReason.HARASSMENT -> Res.string.reason_harassment
        ReportReason.PERSONAL_INFO -> Res.string.reason_personal_info
        ReportReason.PROMOTION -> Res.string.reason_promotion
        ReportReason.HARMFUL -> Res.string.reason_harmful
        ReportReason.MISLEADING_SCIENCE -> Res.string.reason_misleading_science
        ReportReason.BROKEN -> Res.string.reason_broken
    }

/** The words for why a moderator turned a lab down or took it down: a report's words. */
fun ModerationReason.label(): StringResource =
    when (this) {
        ModerationReason.INAPPROPRIATE -> Res.string.reason_inappropriate
        ModerationReason.HARASSMENT -> Res.string.reason_harassment
        ModerationReason.PERSONAL_INFO -> Res.string.reason_personal_info
        ModerationReason.PROMOTION -> Res.string.reason_promotion
        ModerationReason.HARMFUL -> Res.string.reason_harmful
        ModerationReason.MISLEADING_SCIENCE -> Res.string.reason_misleading_science
        ModerationReason.BROKEN -> Res.string.reason_broken
    }

/** The reasons [kind] can be reported for, as the safety policy allows them. */
fun reportReasons(kind: ReportKind): List<ReportReason> =
    ReportReason.entries.filter { kind in it.kinds }

/** One reason out of [reasons], as chips that wrap; none [chosen] yet when it is null. */
@Composable
fun <T> ReasonChooser(
    reasons: List<T>,
    chosen: T?,
    label: (T) -> StringResource,
    choose: (T) -> Unit,
) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        reasons.forEach { reason ->
            Chip(stringResource(label(reason)), reason == chosen, { choose(reason) })
        }
    }
}

/**
 * Reporting a lab or a learner: a reason (those [kind] allows; Send waits for one) and an optional
 * note. [busy] keeps the report from being sent twice; [problem] says why the last one failed.
 */
@Composable
fun ReportDialog(
    title: String,
    kind: ReportKind,
    busy: Boolean,
    problem: UiText?,
    onSend: (ReportReason, String) -> Unit,
    onClose: () -> Unit,
) {
    val reasons = remember(kind) { reportReasons(kind) }
    // Nothing chosen at first: the reporter picks the reason, never a default.
    var reason by remember { mutableStateOf<ReportReason?>(null) }
    var note by remember { mutableStateOf("") }
    WorkshopDialog(title, { if (!busy) onClose() }) {
        Txt(stringResource(Res.string.social_report_reason), Type.body)
        ReasonChooser(reasons, reason, { it.label() }) { reason = it }
        TextInput(
            stringResource(Res.string.social_report_note),
            note,
            { note = it.take(SafetyPolicy.REPORT_NOTE_MAX) },
            Modifier.fillMaxWidth(),
            minLines = 3,
            maxLines = 8,
            enabled = !busy,
        )
        problem?.let { Txt(it.resolve(), Type.caption, Ink.bad) }
        PushButton(
            stringResource(Res.string.social_send_report),
            { reason?.let { onSend(it, note.trim()) } },
            Modifier.fillMaxWidth(),
            enabled = !busy && reason != null,
        )
    }
}
