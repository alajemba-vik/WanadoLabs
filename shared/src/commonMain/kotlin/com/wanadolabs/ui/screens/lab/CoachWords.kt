package com.wanadolabs.ui.screens.lab

import androidx.compose.runtime.Composable
import com.wanadolabs.core.lab.CoachMessage
import org.jetbrains.compose.resources.stringResource
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.coach_goal_not_met
import wanadolabs.shared.generated.resources.coach_pick_right
import wanadolabs.shared.generated.resources.coach_pick_right_named
import wanadolabs.shared.generated.resources.coach_pick_wrong
import wanadolabs.shared.generated.resources.coach_stay_in_column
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
        is CoachMessage.GoalNotMet -> stringResource(Res.string.coach_goal_not_met, goal)
    }

/** True when there is nothing to say: finished words that are blank. */
internal val CoachMessage.isBlank: Boolean
    get() = this is CoachMessage.Text && text.isBlank()
