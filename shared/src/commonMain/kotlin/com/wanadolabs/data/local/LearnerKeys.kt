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

    /**
     * Completions made signed out, waiting for the next account that syncs on this device
     * ([com.wanadolabs.data.progression.PendingCompletions]).
     */
    const val PENDING_ON_DEVICE = "progression.pending.device"

    /** The device's stars from before syncing were added to [PENDING_ON_DEVICE], once. */
    const val PROGRESS_SEEDED = "progression.seeded"

    /** The best stars for [labId], a catalog lab or one of the learner's own. */
    fun stars(labId: String) = STARS + labId

    /** Puff-Puff's [tip] about a control was shown. */
    fun coachSeen(tip: String) = COACH_SEEN + tip

    /** Where the learner moved the bench's panels on one [layout] of screen. */
    fun workspace(layout: String) = WORKSPACE + layout

    fun isLearnerState(key: String): Boolean =
        key in SINGLE_KEYS || PREFIXES.any { key.startsWith(it) }

    /** Local completion of a workshop's current safety induction. */
    fun safetyCompleted(field: String) = SAFETY + field

    private const val SAFETY = "safety.v1."
    private const val STARS = "stars."
    private const val COACH_SEEN = "coach."
    private const val WORKSPACE = "bench.workspace."
    private val SINGLE_KEYS =
        setOf(
            WELCOME_SEEN,
            ROTATE_HINT_SEEN,
            STREAK_DAY,
            STREAK_COUNT,
            PENDING_ON_DEVICE,
            PROGRESS_SEEDED,
        )
    private val PREFIXES = listOf(STARS, COACH_SEEN, WORKSPACE, SAFETY)
}
