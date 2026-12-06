package com.wanadolabs.ui.components

import com.wanadolabs.data.activity.ActivityException
import com.wanadolabs.data.challenge.ChallengeException
import com.wanadolabs.data.community.CommunityException
import com.wanadolabs.data.identity.ProfileException
import com.wanadolabs.data.invitation.InvitationException
import com.wanadolabs.data.invitation.InvitationProblem
import com.wanadolabs.data.league.LeagueException
import com.wanadolabs.data.model.AccountException
import com.wanadolabs.data.model.AccountProblem
import com.wanadolabs.data.remote.NetworkException
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.repository.PackException
import com.wanadolabs.data.repository.PackProblem
import com.wanadolabs.data.safety.SafetyException
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.problem_account_gone
import wanadolabs.shared.generated.resources.problem_conflict
import wanadolabs.shared.generated.resources.problem_download_stopped
import wanadolabs.shared.generated.resources.problem_email_exists
import wanadolabs.shared.generated.resources.problem_email_sign_in_off
import wanadolabs.shared.generated.resources.problem_invalid_email
import wanadolabs.shared.generated.resources.problem_invitation_closed
import wanadolabs.shared.generated.resources.problem_invitation_expired
import wanadolabs.shared.generated.resources.problem_invitation_invalid
import wanadolabs.shared.generated.resources.problem_invitation_not_for_you
import wanadolabs.shared.generated.resources.problem_invitation_revoked
import wanadolabs.shared.generated.resources.problem_invitation_sign_in
import wanadolabs.shared.generated.resources.problem_invitation_unavailable
import wanadolabs.shared.generated.resources.problem_invitation_used_up
import wanadolabs.shared.generated.resources.problem_lab_file_missing
import wanadolabs.shared.generated.resources.problem_missing_index
import wanadolabs.shared.generated.resources.problem_missing_password
import wanadolabs.shared.generated.resources.problem_no_database
import wanadolabs.shared.generated.resources.problem_not_allowed
import wanadolabs.shared.generated.resources.problem_not_found
import wanadolabs.shared.generated.resources.problem_pack_http
import wanadolabs.shared.generated.resources.problem_rate_limited
import wanadolabs.shared.generated.resources.problem_refresh_failed
import wanadolabs.shared.generated.resources.problem_server_error
import wanadolabs.shared.generated.resources.problem_sign_in_again
import wanadolabs.shared.generated.resources.problem_sign_in_for_labs
import wanadolabs.shared.generated.resources.problem_sign_in_to_save
import wanadolabs.shared.generated.resources.problem_too_many_attempts
import wanadolabs.shared.generated.resources.problem_unavailable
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
        is FirestoreException -> error.words()
        is InvitationException -> error.words()
        // Social areas: each adds one branch for its own problem family, inside its markers.
        // area A (identity, progression): begin
        is ProfileException -> error.words()
        // area A: end
        // area B (challenges, invitations): begin
        is ChallengeException -> error.words()
        // area B: end
        // area C (leagues): begin
        is LeagueException -> error.words()
        // area C: end
        // area D (community library): begin
        is CommunityException -> error.words()
        // area D: end
        // area E (activity, safety, links): begin
        is ActivityException -> error.words()
        is SafetyException -> error.words()
        // area E: end
        else -> null
    }

/**
 * Whether trying again could help: the connection or the server failed on the way. A lab, an
 * invitation or a page that is gone, refused or damaged stays so, and then there is no retry.
 */
internal fun Throwable.worthRetrying(): Boolean =
    when (this) {
        is NetworkException -> true
        is FirestoreException ->
            problem == FirestoreProblem.UNAVAILABLE ||
                problem == FirestoreProblem.RATE_LIMITED ||
                problem == FirestoreProblem.UNEXPECTED
        else -> false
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
        AccountProblem.ACCOUNT_GONE -> UiText.Resource(Res.string.problem_account_gone)
        AccountProblem.SIGN_IN_AGAIN -> UiText.Resource(Res.string.problem_sign_in_again)
        AccountProblem.EMAIL_SIGN_IN_OFF -> UiText.Resource(Res.string.problem_email_sign_in_off)
        // Text from the server itself, shown as it came.
        AccountProblem.OTHER_CODE -> UiText.Plain(detail)
    }

private fun FirestoreException.words(): UiText =
    when (problem) {
        FirestoreProblem.PERMISSION_DENIED -> UiText.Resource(Res.string.problem_not_allowed)
        FirestoreProblem.NOT_FOUND -> UiText.Resource(Res.string.problem_not_found)
        FirestoreProblem.NO_DATABASE -> UiText.Resource(Res.string.problem_no_database)
        FirestoreProblem.CONFLICT -> UiText.Resource(Res.string.problem_conflict)
        FirestoreProblem.MISSING_INDEX -> UiText.Resource(Res.string.problem_missing_index)
        FirestoreProblem.RATE_LIMITED -> UiText.Resource(Res.string.problem_rate_limited)
        FirestoreProblem.UNAVAILABLE -> UiText.Resource(Res.string.problem_unavailable)
        // The server's own explanation when it gave one.
        FirestoreProblem.UNEXPECTED ->
            if (detail.isNotBlank()) UiText.Plain(detail)
            else UiText.Resource(Res.string.problem_server_error, status ?: 0)
    }

private fun PackException.words(): UiText =
    when (problem) {
        PackProblem.UNKNOWN_PACK -> UiText.Resource(Res.string.problem_unknown_pack, detail)
        PackProblem.DOWNLOAD_STOPPED -> UiText.Resource(Res.string.problem_download_stopped)
        PackProblem.LAB_FILE_MISSING -> UiText.Resource(Res.string.problem_lab_file_missing, detail)
        PackProblem.HTTP_FAILED ->
            UiText.Resource(Res.string.problem_pack_http, status ?: 0, detail)
    }

private fun InvitationException.words(): UiText =
    UiText.Resource(
        when (problem) {
            InvitationProblem.INVALID -> Res.string.problem_invitation_invalid
            InvitationProblem.EXPIRED -> Res.string.problem_invitation_expired
            InvitationProblem.REVOKED -> Res.string.problem_invitation_revoked
            InvitationProblem.USED_UP -> Res.string.problem_invitation_used_up
            InvitationProblem.NOT_FOR_YOU -> Res.string.problem_invitation_not_for_you
            InvitationProblem.CLOSED -> Res.string.problem_invitation_closed
            InvitationProblem.UNAVAILABLE -> Res.string.problem_invitation_unavailable
            InvitationProblem.SIGN_IN_FIRST -> Res.string.problem_invitation_sign_in
        }
    )
