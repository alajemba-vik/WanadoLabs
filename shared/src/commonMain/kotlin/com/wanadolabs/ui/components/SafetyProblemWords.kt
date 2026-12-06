package com.wanadolabs.ui.components

import com.wanadolabs.data.activity.ActivityException
import com.wanadolabs.data.activity.ActivityProblem
import com.wanadolabs.data.safety.SafetyException
import com.wanadolabs.data.safety.SafetyPolicy
import com.wanadolabs.data.safety.SafetyProblem
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.problem_activity_sign_in
import wanadolabs.shared.generated.resources.problem_already_reported
import wanadolabs.shared.generated.resources.problem_report_limit
import wanadolabs.shared.generated.resources.problem_report_note_too_long
import wanadolabs.shared.generated.resources.problem_safety_sign_in

// area E (activity, safety, links): the words for its problems, used by dataProblemWords.

internal fun ActivityException.words(): UiText =
    when (problem) {
        ActivityProblem.SIGN_IN_FIRST -> UiText.Resource(Res.string.problem_activity_sign_in)
    }

internal fun SafetyException.words(): UiText =
    when (problem) {
        SafetyProblem.SIGN_IN_FIRST -> UiText.Resource(Res.string.problem_safety_sign_in)
        SafetyProblem.ALREADY_REPORTED -> UiText.Resource(Res.string.problem_already_reported)
        SafetyProblem.REPORT_LIMIT_REACHED -> UiText.Resource(Res.string.problem_report_limit)
        SafetyProblem.NOTE_TOO_LONG ->
            UiText.Resource(Res.string.problem_report_note_too_long, SafetyPolicy.REPORT_NOTE_MAX)
    }
