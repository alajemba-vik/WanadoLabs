package com.wanadolabs.data.community

/**
 * Why a community library or publishing operation could not happen, when the app knows more than a
 * bare [com.wanadolabs.data.remote.firestore.FirestoreProblem]. The screens put each into words
 * (CommunityProblemWords.kt).
 */
enum class CommunityProblem {
    /** Signed out: liking, saving, playing and publishing need an account. */
    SIGN_IN_FIRST,
    /** The lab in Lab Studio has changes that aren't saved; only a saved lab is shared. */
    SAVE_FIRST,
    /**
     * Lab Studio's checker found problems in the lab ([CommunityException.findings]). Fixing them
     * in Lab Studio is the way on.
     */
    NOT_PUBLISHABLE,
    /** A part of the listing is empty or too long ([CommunityException.part]). */
    LISTING_INVALID,
    /** The lab's workshop has no community library (only Electronics and PC Hardware do). */
    NO_WORKSHOP,
    /** The lab is withdrawn, restricted, private or gone: it can't be opened. */
    UNAVAILABLE,
    /** Moderators restricted this lab, so it can't be shared again. */
    RESTRICTED,
    /** Its author withdrew it; sharing the lab again makes a new link. */
    WITHDRAWN,
    /** A lab in the library stays public until it is withdrawn; its link can't be turned off. */
    IN_LIBRARY,
    /** Nothing changed since the version moderators turned down; change it before sending again. */
    UNCHANGED_SINCE_REJECTED,
    /** The learner wrote as many new versions as one day allows. */
    TOO_MANY_VERSIONS,
    /** The lab was written by a newer app than this one; updating the app opens it. */
    NEEDS_NEWER_APP,
    /** The lab file read doesn't match its checksum; it isn't run. */
    DAMAGED,
    /** The lab was already decided by another moderator, or changed since it was read. */
    ALREADY_REVIEWED,
}

/**
 * A community operation failed because of [problem]. [findings] are the checker's words for
 * [CommunityProblem.NOT_PUBLISHABLE]; [part] names the listing part for
 * [CommunityProblem.LISTING_INVALID]. The message is for logs only.
 */
class CommunityException(
    val problem: CommunityProblem,
    val findings: List<String> = emptyList(),
    val part: ListingPart? = null,
) : Exception(listOfNotNull(problem.name, part?.name, findings.firstOrNull()).joinToString(" "))
