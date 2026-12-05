package com.wanadolabs

object AppConfig {
    /**
     * Where content packs are downloaded from, for example "https://your-project.web.app/packs".
     * Packs whose version matches the copy bundled inside the app are read from the app; only new
     * or updated packs are downloaded. Leave blank to use only the bundled copy (no server needed).
     * This is a public address, not a secret.
     */
    const val PACKS_BASE_URL = "https://wanadolabs.web.app/packs"
    const val MASCOT_NAME = "Puff-Puff"

    /**
     * Accounts and "My labs" use Firebase Authentication and Cloud Firestore through their plain
     * web APIs. Both values come from Firebase console > Project settings > General > "Your apps"
     * (Web app). They identify the project; they are not secrets (the Firestore rules in
     * firebase/firestore.rules are what keep each person's labs private). Leave blank to hide
     * accounts entirely.
     */
    const val FIREBASE_API_KEY = "AIzaSyC05QbDGhpZmLviqVg1BURs54WFgBAwlx8"
    const val FIREBASE_PROJECT_ID = "wanadolabs"

    /** Where the web build is hosted, shown on phones as the place to create labs. */
    const val WEB_APP_URL = ""

    val accountsEnabled: Boolean
        get() = FIREBASE_API_KEY.isNotBlank() && FIREBASE_PROJECT_ID.isNotBlank()
}
