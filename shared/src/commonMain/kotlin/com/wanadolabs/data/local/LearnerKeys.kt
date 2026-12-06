package com.wanadolabs.data.local

/**
 * The device keys that hold what the learner has done and seen, as opposed to their settings, their
 * account and their own labs. A reset ([com.wanadolabs.data.repository.ProgressRepository.reset])
 * removes every key [isLearnerState] matches, so each of these keys is named here and nowhere else.
 */
object LearnerKeys {
    /** The welcome flow was finished or skipped. */
    const val WELCOME_SEEN = "onboarding.workshop.v1"

    /** The one-time chip suggesting a phone be turned sideways for the bench was shown. */
    const val ROTATE_HINT_SEEN = "hint.rotate-bench.v1"

    /** The last day the learner finished a lab, and how many days in a row they have. */
    const val STREAK_DAY = "streak.day"
    const val STREAK_COUNT = "streak.count"

    /** The best stars for [labId], a catalog lab or one of the learner's own. */
    fun stars(labId: String) = STARS + labId

    /** Puff-Puff's [tip] about a control was shown. */
    fun coachSeen(tip: String) = COACH_SEEN + tip

    /** Where the learner moved the bench's panels on one [layout] of screen. */
    fun workspace(layout: String) = WORKSPACE + layout

    fun isLearnerState(key: String): Boolean =
        key in SINGLE_KEYS || PREFIXES.any { key.startsWith(it) }

    private const val STARS = "stars."
    private const val COACH_SEEN = "coach."
    private const val WORKSPACE = "bench.workspace."
    private val SINGLE_KEYS = setOf(WELCOME_SEEN, ROTATE_HINT_SEEN, STREAK_DAY, STREAK_COUNT)
    private val PREFIXES = listOf(STARS, COACH_SEEN, WORKSPACE)
}
