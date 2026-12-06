package com.wanadolabs.data.remote

import com.wanadolabs.BuildKonfig

/**
 * Where the app reaches Firebase: Google's servers, or the local emulators when the build sets
 * FIREBASE_EMULATOR_HOST (ports as in firebase/firebase.json). The emulators serve the same paths
 * under their own address, so only the start of each URL changes.
 */
object FirebaseUrls {
    private const val AUTH_EMULATOR_PORT = 9099
    private const val FIRESTORE_EMULATOR_PORT = 8181

    private val emulatorHost = BuildKonfig.FIREBASE_EMULATOR_HOST

    private fun auth(service: String): String =
        if (emulatorHost.isBlank()) "https://$service"
        else "http://$emulatorHost:$AUTH_EMULATOR_PORT/$service"

    val accounts: String = auth("identitytoolkit.googleapis.com") + "/v1/accounts"
    val token: String = auth("securetoken.googleapis.com") + "/v1/token"
    val firestore: String =
        if (emulatorHost.isBlank()) "https://firestore.googleapis.com/v1"
        else "http://$emulatorHost:$FIRESTORE_EMULATOR_PORT/v1"
}
