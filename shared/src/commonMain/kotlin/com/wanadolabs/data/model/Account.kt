package com.wanadolabs.data.model

import kotlinx.serialization.Serializable

/**
 * Who is signed in, kept on the device between launches. [idToken] is short-lived;
 * [com.wanadolabs.data.repository.AuthRepository.token] refreshes it when needed. [expiresAt] is in
 * milliseconds since 1970.
 */
@Serializable
data class Account(
    val uid: String,
    val email: String,
    val name: String,
    val idToken: String,
    val refreshToken: String,
    val expiresAt: Long,
)

/**
 * Why an account call failed. The screens put each into words (strings_screens.xml). Database
 * failures are a [com.wanadolabs.data.remote.firestore.FirestoreProblem].
 */
enum class AccountProblem {
    /** A call that needs an account was made while nobody is signed in. */
    SIGN_IN_FOR_LABS,
    SIGN_IN_TO_SAVE,
    /** The short-lived sign-in could not be renewed. */
    REFRESH_FAILED,
    /** The server failed without saying why; the status says how. */
    SERVER_ERROR,
    // Firebase's error codes, in the person's words.
    EMAIL_EXISTS,
    WRONG_CREDENTIALS,
    INVALID_EMAIL,
    WEAK_PASSWORD,
    MISSING_PASSWORD,
    TOO_MANY_ATTEMPTS,
    USER_DISABLED,
    /** The account was deleted (on another device, say) while this one was still signed in. */
    ACCOUNT_GONE,
    SIGN_IN_AGAIN,
    EMAIL_SIGN_IN_OFF,
    /** A Firebase code the app has no sentence for; the detail is the code made readable. */
    OTHER_CODE,
}

/**
 * An account call failed because of [problem]. [status] is the HTTP status where it matters to the
 * words; [detail] is text from the server for [AccountProblem.OTHER_CODE]. The message is for logs
 * only: what people read comes from [problem].
 */
class AccountException(
    val problem: AccountProblem,
    val status: Int? = null,
    val detail: String = "",
) : Exception(listOfNotNull(problem.name, status, detail.ifBlank { null }).joinToString(" "))

/** Why the app signed the learner out without them asking, for the notice that says so. */
enum class AccountEnding {
    /** They deleted their account on this device. */
    DELETED_HERE,

    /** The account was deleted elsewhere, or turned off, or its sign-in can't be renewed. */
    ENDED_ELSEWHERE,
}
