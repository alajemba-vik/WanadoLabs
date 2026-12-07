package com.wanadolabs.ui.screens.lab.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.wanadolabs.ui.components.PushButton
import com.wanadolabs.ui.screens.lab.LabSession
import com.wanadolabs.ui.screens.lab.LabUi
import com.wanadolabs.ui.theme.Space
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.camera_current_step
import wanadolabs.shared.generated.resources.guide_another_hint
import wanadolabs.shared.generated.resources.guide_continue
import wanadolabs.shared.generated.resources.guide_hint
import wanadolabs.shared.generated.resources.guide_next
import wanadolabs.shared.generated.resources.guide_previous

/** One quiet action in the guide's footer: its [label] and what it does. */
internal class QuietAction(val label: String, val onClick: () -> Unit)

/** The footer's actions: quiet ones, and Continue when the step can move on. */
internal class GuideActions(val quiet: List<QuietAction>, val continues: Boolean) {
    val any: Boolean
        get() = continues || quiet.isNotEmpty()
}

/**
 * The actions the guide offers for the step being [viewed]: moving between the steps already done
 * ([setReview], null for the [current] one), the hints, and Continue.
 */
@Composable
internal fun guideActions(
    session: LabSession,
    ui: LabUi,
    viewed: Int,
    current: Boolean,
    setReview: (Int?) -> Unit,
): GuideActions {
    val working = current && !ui.completed
    val canHint = working && session.hints.count > 0
    val previous = stringResource(Res.string.guide_previous)
    val next = stringResource(Res.string.guide_next)
    val backToCurrent = stringResource(Res.string.camera_current_step)
    val hint = stringResource(Res.string.guide_hint)
    val anotherHint = stringResource(Res.string.guide_another_hint)
    // Turning to another step is an action: the reaction showing has been read.
    val turnTo: (Int?) -> Unit = { step ->
        session.browse()
        setReview(step)
    }
    val quiet = buildList {
        if (viewed > 0 && !(current && ui.completed))
            add(QuietAction(previous) { turnTo(viewed - 1) })
        if (!current) {
            if (viewed + 1 < ui.step) add(QuietAction(next) { turnTo(viewed + 1) })
            add(QuietAction(backToCurrent) { turnTo(null) })
        }
        // Once the hint is open it stays open for this step: there is nothing to gain from
        // hiding what was already read.
        if (canHint && !session.hints.open) add(QuietAction(hint, session::toggleHint))
        if (canHint && session.hints.open && session.hints.hasAnother)
            add(QuietAction(anotherHint, session::anotherHint))
    }
    return GuideActions(quiet, continues = working && ui.canContinue)
}

/**
 * Continue is the one primary action and always sits trailing; the quieter ones lead. With a single
 * quiet action and no Continue, that action takes the trailing spot.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GuideFooter(actions: GuideActions, onContinue: () -> Unit) {
    val leading = if (actions.continues) actions.quiet else actions.quiet.dropLast(1)
    val trailing = if (actions.continues) null else actions.quiet.last()
    Row(
        // The card's content padding on both sides, so the first and last actions line up with
        // the edges of the hint, the feedback and the divider above them. The resize grip only
        // shows while the learner arranges the workspace, when no one is pressing Continue.
        Modifier.fillMaxWidth().padding(horizontal = Space.lg, vertical = Space.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        // Quiet actions wrap onto a second line rather than squeezing Continue at narrow widths
        // or large text.
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            leading.forEach { GuideAction(it.label, it.onClick) }
        }
        trailing?.let { GuideAction(it.label, it.onClick) }
        if (actions.continues)
            PushButton(
                stringResource(Res.string.guide_continue),
                onContinue,
                fillOnCompact = false,
            )
    }
}
