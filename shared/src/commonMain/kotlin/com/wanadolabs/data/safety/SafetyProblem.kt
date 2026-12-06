package com.wanadolabs.data.safety

/**
 * Why a safety or account-deletion call failed before or beyond what Firestore says
 * ([com.wanadolabs.data.remote.firestore.FirestoreProblem] covers the rest). The screens put each
 * into words (strings_social.xml).
 */
enum class SafetyProblem {
    /** Nobody is signed in. */
    SIGN_IN_FIRST,
    /** The learner already reported this lab or learner; one report per target is enough. */
    ALREADY_REPORTED,
    /** The learner filed [SafetyPolicy.REPORTS_PER_DAY] reports in the current window. */
    REPORT_LIMIT_REACHED,
    /** The note is longer than [SafetyPolicy.REPORT_NOTE_MAX] characters. */
    NOTE_TOO_LONG,
}

/** A safety call failed because of [problem]. The message is for logs only. */
class SafetyException(val problem: SafetyProblem) : Exception(problem.name)
