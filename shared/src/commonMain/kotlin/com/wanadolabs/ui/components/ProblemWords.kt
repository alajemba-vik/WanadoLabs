package com.wanadolabs.ui.components

import com.wanadolabs.data.model.AccountException
import com.wanadolabs.data.model.AccountProblem
import com.wanadolabs.data.remote.NetworkException
import com.wanadolabs.data.repository.PackException
import com.wanadolabs.data.repository.PackProblem
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.problem_download_stopped
import wanadolabs.shared.generated.resources.problem_email_exists
import wanadolabs.shared.generated.resources.problem_email_sign_in_off
import wanadolabs.shared.generated.resources.problem_invalid_email
import wanadolabs.shared.generated.resources.problem_lab_file_missing
import wanadolabs.shared.generated.resources.problem_lab_not_found
import wanadolabs.shared.generated.resources.problem_labs_unreachable
import wanadolabs.shared.generated.resources.problem_missing_password
import wanadolabs.shared.generated.resources.problem_no_database
import wanadolabs.shared.generated.resources.problem_not_allowed
import wanadolabs.shared.generated.resources.problem_pack_http
import wanadolabs.shared.generated.resources.problem_refresh_failed
import wanadolabs.shared.generated.resources.problem_server_error
import wanadolabs.shared.generated.resources.problem_sign_in_again
import wanadolabs.shared.generated.resources.problem_sign_in_for_labs
import wanadolabs.shared.generated.resources.problem_sign_in_to_save
import wanadolabs.shared.generated.resources.problem_too_many_attempts
import wanadolabs.shared.generated.resources.problem_unknown_pack
import wanadolabs.shared.generated.resources.problem_unreachable
import wanadolabs.shared.generated.resources.problem_user_disabled
import wanadolabs.shared.generated.resources.problem_weak_password
import wanadolabs.shared.generated.resources.problem_wrong_credentials

/**
 * The words for a typed failure from the data layer, or null for any other error. [UiText.of] uses
 * it, so every screen words the same failure the same way.
 */
internal fun dataProblemWords(error: Throwable): UiText? =
    when (error) {
        is NetworkException -> UiText.Resource(Res.string.problem_unreachable, error.host)
        is AccountException -> error.words()
        is PackException -> error.words()
        else -> null
    }

private fun AccountException.words(): UiText =
    when (problem) {
        AccountProblem.SIGN_IN_FOR_LABS -> UiText.Resource(Res.string.problem_sign_in_for_labs)
        AccountProblem.SIGN_IN_TO_SAVE -> UiText.Resource(Res.string.problem_sign_in_to_save)
        AccountProblem.REFRESH_FAILED -> UiText.Resource(Res.string.problem_refresh_failed)
        AccountProblem.SERVER_ERROR -> UiText.Resource(Res.string.problem_server_error, status ?: 0)
        AccountProblem.EMAIL_EXISTS -> UiText.Resource(Res.string.problem_email_exists)
        AccountProblem.WRONG_CREDENTIALS -> UiText.Resource(Res.string.problem_wrong_credentials)
        AccountProblem.INVALID_EMAIL -> UiText.Resource(Res.string.problem_invalid_email)
        AccountProblem.WEAK_PASSWORD -> UiText.Resource(Res.string.problem_weak_password)
        AccountProblem.MISSING_PASSWORD -> UiText.Resource(Res.string.problem_missing_password)
        AccountProblem.TOO_MANY_ATTEMPTS -> UiText.Resource(Res.string.problem_too_many_attempts)
        AccountProblem.USER_DISABLED -> UiText.Resource(Res.string.problem_user_disabled)
        AccountProblem.SIGN_IN_AGAIN -> UiText.Resource(Res.string.problem_sign_in_again)
        AccountProblem.EMAIL_SIGN_IN_OFF -> UiText.Resource(Res.string.problem_email_sign_in_off)
        AccountProblem.NOT_ALLOWED -> UiText.Resource(Res.string.problem_not_allowed)
        AccountProblem.NO_DATABASE -> UiText.Resource(Res.string.problem_no_database)
        AccountProblem.LAB_NOT_FOUND -> UiText.Resource(Res.string.problem_lab_not_found)
        AccountProblem.LABS_UNREACHABLE ->
            UiText.Resource(Res.string.problem_labs_unreachable, status ?: 0)
        // Text from the server itself, shown as it came.
        AccountProblem.OTHER_CODE,
        AccountProblem.SERVER_MESSAGE -> UiText.Plain(detail)
    }

private fun PackException.words(): UiText =
    when (problem) {
        PackProblem.UNKNOWN_PACK -> UiText.Resource(Res.string.problem_unknown_pack, detail)
        PackProblem.DOWNLOAD_STOPPED -> UiText.Resource(Res.string.problem_download_stopped)
        PackProblem.LAB_FILE_MISSING -> UiText.Resource(Res.string.problem_lab_file_missing, detail)
        PackProblem.HTTP_FAILED ->
            UiText.Resource(Res.string.problem_pack_http, status ?: 0, detail)
    }
