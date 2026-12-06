package com.wanadolabs.data.identity

/**
 * Why a profile or progression call failed, when the reason is about the learner's identity. The
 * screens put each into words (IdentityProblemWords.kt). Database failures the repository can't
 * explain better stay a [com.wanadolabs.data.remote.firestore.FirestoreException].
 */
enum class ProfileProblem {
    /** The call needs a signed-in learner. */
    SIGN_IN_FIRST,
    /**
     * The learner hasn't set up their profile yet (it is optional until they want to take part).
     */
    NOT_SET_UP,
    /** The learner already has a profile, under another username. */
    ALREADY_SET_UP,
    /** The account is being deleted, so nothing new may be written for it. */
    ACCOUNT_CLOSING,
    /** Shorter than [UsernamePolicy.MIN_LENGTH]. */
    USERNAME_TOO_SHORT,
    /** Longer than [UsernamePolicy.MAX_LENGTH]. */
    USERNAME_TOO_LONG,
    /** A character outside lower-case letters, digits and the underscore. */
    USERNAME_CHARACTERS,
    /** One of [UsernamePolicy.RESERVED], kept for the app and its moderators. */
    USERNAME_RESERVED,
    /** Someone else holds it. */
    USERNAME_TAKEN,
    /** The last change was less than [UsernamePolicy.CHANGE_INTERVAL] ago. */
    USERNAME_CHANGE_TOO_SOON,
    /**
     * Shorter than [DisplayNamePolicy.MIN_LENGTH] or longer than [DisplayNamePolicy.MAX_LENGTH].
     */
    DISPLAY_NAME_LENGTH,
    /** It starts with something other than a letter or digit, or has a character not allowed. */
    DISPLAY_NAME_CHARACTERS,
    /** It looks like contact details: a long number, a web address or a domain. */
    DISPLAY_NAME_CONTACT,
    /** It holds a word on [BlockedWords]. */
    DISPLAY_NAME_WORDS,
}

/**
 * A profile call failed because of [problem]. [status] is the HTTP status when a server refusal led
 * to it; [detail] is for logs. The message is for logs only: what people read comes from [problem].
 */
class ProfileException(
    val problem: ProfileProblem,
    val status: Int? = null,
    val detail: String = "",
) : Exception(listOfNotNull(problem.name, status, detail.ifBlank { null }).joinToString(" "))
