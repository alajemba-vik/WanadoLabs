package com.wanadolabs.data.activity

/**
 * Why an activity call failed before reaching Firestore; Firestore's own refusals are a
 * [com.wanadolabs.data.remote.firestore.FirestoreProblem]. The screens put each into words
 * (strings_social.xml).
 */
enum class ActivityProblem {
    /** Nobody is signed in, and a feed belongs to an account. */
    SIGN_IN_FIRST,
}

/** An activity call failed because of [problem]. The message is for logs only. */
class ActivityException(val problem: ActivityProblem) : Exception(problem.name)
