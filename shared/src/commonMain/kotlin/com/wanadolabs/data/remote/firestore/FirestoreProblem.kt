package com.wanadolabs.data.remote.firestore

/**
 * Why a Firestore call failed, whatever the feature. Repositories may turn one into a problem of
 * their own family when the feature knows more (a [CONFLICT] on a username reservation is a taken
 * name). The screens put each into words (ProblemWords.kt).
 */
enum class FirestoreProblem {
    /**
     * The security rules refused the call. A refusal from a rate limit in the rules looks the same
     * to the app, so repositories check their own limits first to give a clearer reason.
     */
    PERMISSION_DENIED,
    /** The document is not there, or not any more. */
    NOT_FOUND,
    /** The project has no Firestore database yet. */
    NO_DATABASE,
    /**
     * A precondition failed: the document already exists, or changed since it was read. Retrying
     * after reading it again usually works.
     */
    CONFLICT,
    /** Firestore needs a composite index this query uses (see firebase/firestore.indexes.json). */
    MISSING_INDEX,
    /** Too many calls: Firestore's own quota (the free plan's daily limits included). */
    RATE_LIMITED,
    /** Firestore is briefly unavailable or too slow; trying again later may work. */
    UNAVAILABLE,
    /** Anything else; [FirestoreException.detail] carries the server's message when it sent one. */
    UNEXPECTED,
}

/**
 * A Firestore call failed because of [problem]. [status] is the HTTP status; [detail] is the
 * server's own message. The message is for logs only: what people read comes from [problem].
 */
class FirestoreException(
    val problem: FirestoreProblem,
    val status: Int? = null,
    val detail: String = "",
) : Exception(listOfNotNull(problem.name, status, detail.ifBlank { null }).joinToString(" "))
