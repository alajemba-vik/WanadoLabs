package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.Composable
import com.wanadolabs.core.lab.CoachMessage
import com.wanadolabs.core.lab.NudgeKind
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.coach_answer_first
import wanadolabs.shared.generated.resources.coach_connects_nothing
import wanadolabs.shared.generated.resources.coach_earlier_placement
import wanadolabs.shared.generated.resources.coach_goal
import wanadolabs.shared.generated.resources.coach_goal_not_met
import wanadolabs.shared.generated.resources.coach_loop_open
import wanadolabs.shared.generated.resources.coach_minus_rail
import wanadolabs.shared.generated.resources.coach_nudge_continue
import wanadolabs.shared.generated.resources.coach_nudge_hint
import wanadolabs.shared.generated.resources.coach_nudge_step
import wanadolabs.shared.generated.resources.coach_other_half
import wanadolabs.shared.generated.resources.coach_pick_right
import wanadolabs.shared.generated.resources.coach_pick_right_named
import wanadolabs.shared.generated.resources.coach_pick_wrong
import wanadolabs.shared.generated.resources.coach_plus_rail
import wanadolabs.shared.generated.resources.coach_same_fault
import wanadolabs.shared.generated.resources.coach_stay_in_column
import wanadolabs.shared.generated.resources.coach_wrong_removal
import wanadolabs.shared.generated.resources.coach_wrong_spot
import wanadolabs.shared.generated.resources.guide_not_quite
import wanadolabs.shared.generated.resources.guide_right

/**
 * What Puff-Puff says, in the app's language. A line with an empty explanation ("Right. ") loses
 * its trailing space, as the lab's own words do.
 */
@Composable
internal fun CoachMessage.words(): String =
    when (this) {
        is CoachMessage.Text -> text
        is CoachMessage.Right -> stringResource(Res.string.guide_right, why).trim()
        is CoachMessage.NotQuite -> stringResource(Res.string.guide_not_quite, why).trim()
        is CoachMessage.RightPick ->
            if (part == null) stringResource(Res.string.coach_pick_right)
            else stringResource(Res.string.coach_pick_right_named, part)
        is CoachMessage.WrongPick -> stringResource(Res.string.coach_pick_wrong, picked)
        is CoachMessage.StayInColumn -> stringResource(Res.string.coach_stay_in_column, column)
        is CoachMessage.Goal -> stringResource(Res.string.coach_goal, goal)
        is CoachMessage.GoalNotMet -> stringResource(Res.string.coach_goal_not_met, goal)
        is CoachMessage.WrongSpot ->
            stringResource(Res.string.coach_wrong_spot, part, placed, wanted)
        is CoachMessage.OtherHalf ->
            stringResource(Res.string.coach_other_half, part, placed, wanted)
        is CoachMessage.WrongRemoval ->
            stringResource(Res.string.coach_wrong_removal, removed, wanted)
        is CoachMessage.EarlierPlacement ->
            stringResource(Res.string.coach_earlier_placement, part, sockets)
        is CoachMessage.SameFault -> stringResource(Res.string.coach_same_fault, part)
        is CoachMessage.Nudge ->
            stringResource(
                when (kind) {
                    NudgeKind.CONTINUE -> Res.string.coach_nudge_continue
                    NudgeKind.HINT -> Res.string.coach_nudge_hint
                    NudgeKind.STEP -> Res.string.coach_nudge_step
                }
            )
        CoachMessage.AnswerFirst -> stringResource(Res.string.coach_answer_first)
        CoachMessage.ConnectsNothing -> stringResource(Res.string.coach_connects_nothing)
        is CoachMessage.LoopOpen ->
            stringResource(
                Res.string.coach_loop_open,
                fromPlus ?: stringResource(Res.string.coach_plus_rail),
                fromMinus ?: stringResource(Res.string.coach_minus_rail),
            )
    }

/** True when there is nothing to say: finished words that are blank. */
internal val CoachMessage.isBlank: Boolean
    get() = this is CoachMessage.Text && text.isBlank()
