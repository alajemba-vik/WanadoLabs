package com.wanadolabs.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlin.time.Duration.Companion.minutes
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

/**
 * How the app's requests and replies are written: unknown fields in a reply are skipped, defaults
 * are sent (fixed values such as `"returnSecureToken": true`), and absent optional fields are left
 * out rather than sent as null.
 */
@OptIn(ExperimentalSerializationApi::class)
val NetworkJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

/** An AI answer can take a couple of minutes; nothing else the app asks for comes close. */
private val REQUEST_TIMEOUT = 3.minutes

/**
 * The one HTTP client of the app, shared through Koin. Its engine comes from the platform's own
 * dependency (OkHttp on Android, NSURLSession on iOS, fetch in the browser). Error statuses are
 * returned rather than thrown, because the services explain what went wrong in the body.
 */
fun createHttpClient(): HttpClient = HttpClient {
    expectSuccess = false
    install(ContentNegotiation) { json(NetworkJson) }
    install(HttpTimeout) {
        requestTimeoutMillis = REQUEST_TIMEOUT.inWholeMilliseconds
        // Without this OkHttp (Android) gives up after 10 seconds without a byte, long before an
        // AI answer arrives, and the person reads "Could not reach the AI". The browser's fetch
        // has no such limit and ignores it.
        socketTimeoutMillis = REQUEST_TIMEOUT.inWholeMilliseconds
    }
}
