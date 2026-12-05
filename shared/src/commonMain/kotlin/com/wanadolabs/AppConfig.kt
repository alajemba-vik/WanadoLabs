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
}
