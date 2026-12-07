package com.wanadolabs

/**
 * Switches derived from [BuildKonfig], whose values come from local.properties or the defaults in
 * shared/build.gradle.kts.
 */
object AppConfig {
    /** Accounts and "My labs" are offered only when a Firebase project is configured. */
    val accountsEnabled: Boolean
        get() =
            BuildKonfig.FIREBASE_API_KEY.isNotBlank() &&
                BuildKonfig.FIREBASE_PROJECT_ID.isNotBlank()

    /**
     * For the contest: a lab submitted to Explore is approved by its author at once, so judges can
     * see their own lab listed. Moderators can still restrict it, and reports still reach them.
     * Mirrors `autoPublish()` in firebase/firestore.rules; turn both off together.
     */
    const val AUTO_PUBLISH: Boolean = true

    /**
     * Reporting and blocking other learners (the ⋯ menu on a learner, "Report this lab", Blocked
     * learners in Settings). Off for the contest launch because they could not be tested end to
     * end; the data layer and the rules stay, so turning this on brings them back as they were.
     */
    const val SAFETY_TOOLS: Boolean = false

    /**
     * The Activity centre: the bell, its notifications and their settings, and invitations sent
     * straight to a learner (which arrive there). Off for the contest launch because it could not
     * be tested end to end; invitation links still work without it.
     */
    const val ACTIVITY_CENTRE: Boolean = false
}
