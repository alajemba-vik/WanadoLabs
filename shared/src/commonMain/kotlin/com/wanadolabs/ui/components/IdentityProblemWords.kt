package com.wanadolabs.ui.components

import com.wanadolabs.data.identity.DisplayNamePolicy
import com.wanadolabs.data.identity.ProfileException
import com.wanadolabs.data.identity.ProfileProblem
import com.wanadolabs.data.identity.UsernamePolicy
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.problem_display_name_characters
import wanadolabs.shared.generated.resources.problem_display_name_contact
import wanadolabs.shared.generated.resources.problem_display_name_length
import wanadolabs.shared.generated.resources.problem_display_name_words
import wanadolabs.shared.generated.resources.problem_profile_account_closing
import wanadolabs.shared.generated.resources.problem_profile_already_set_up
import wanadolabs.shared.generated.resources.problem_profile_not_set_up
import wanadolabs.shared.generated.resources.problem_profile_sign_in
import wanadolabs.shared.generated.resources.problem_username_characters
import wanadolabs.shared.generated.resources.problem_username_reserved
import wanadolabs.shared.generated.resources.problem_username_taken
import wanadolabs.shared.generated.resources.problem_username_too_long
import wanadolabs.shared.generated.resources.problem_username_too_short
import wanadolabs.shared.generated.resources.problem_username_too_soon

/** The words for a [ProfileException] (area A), used by [dataProblemWords]. */
internal fun ProfileException.words(): UiText =
    when (problem) {
        ProfileProblem.SIGN_IN_FIRST -> UiText.Resource(Res.string.problem_profile_sign_in)
        ProfileProblem.NOT_SET_UP -> UiText.Resource(Res.string.problem_profile_not_set_up)
        ProfileProblem.ALREADY_SET_UP -> UiText.Resource(Res.string.problem_profile_already_set_up)
        ProfileProblem.ACCOUNT_CLOSING ->
            UiText.Resource(Res.string.problem_profile_account_closing)
        ProfileProblem.USERNAME_TOO_SHORT ->
            UiText.Resource(Res.string.problem_username_too_short, UsernamePolicy.MIN_LENGTH)
        ProfileProblem.USERNAME_TOO_LONG ->
            UiText.Resource(Res.string.problem_username_too_long, UsernamePolicy.MAX_LENGTH)
        ProfileProblem.USERNAME_CHARACTERS ->
            UiText.Resource(Res.string.problem_username_characters)
        ProfileProblem.USERNAME_RESERVED -> UiText.Resource(Res.string.problem_username_reserved)
        ProfileProblem.USERNAME_TAKEN -> UiText.Resource(Res.string.problem_username_taken)
        ProfileProblem.USERNAME_CHANGE_TOO_SOON ->
            UiText.Resource(
                Res.string.problem_username_too_soon,
                UsernamePolicy.CHANGE_INTERVAL.inWholeDays.toInt(),
            )
        ProfileProblem.DISPLAY_NAME_LENGTH ->
            UiText.Resource(
                Res.string.problem_display_name_length,
                DisplayNamePolicy.MIN_LENGTH,
                DisplayNamePolicy.MAX_LENGTH,
            )
        ProfileProblem.DISPLAY_NAME_CHARACTERS ->
            UiText.Resource(Res.string.problem_display_name_characters)
        ProfileProblem.DISPLAY_NAME_CONTACT ->
            UiText.Resource(Res.string.problem_display_name_contact)
        ProfileProblem.DISPLAY_NAME_WORDS -> UiText.Resource(Res.string.problem_display_name_words)
    }
