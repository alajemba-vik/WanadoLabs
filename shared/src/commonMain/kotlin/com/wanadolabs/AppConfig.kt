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
}
