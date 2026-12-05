package com.wanadolabs.data.repository

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.BuildKonfig
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.Account
import com.wanadolabs.data.model.AccountException
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.bodyOr
import com.wanadolabs.data.remote.dto.AuthReplyDto
import com.wanadolabs.data.remote.dto.ErrorReplyDto
import com.wanadolabs.data.remote.dto.PasswordResetDto
import com.wanadolabs.data.remote.dto.PasswordSignInDto
import com.wanadolabs.data.remote.dto.ProfileUpdateDto
import com.wanadolabs.data.remote.dto.TokenRefreshReplyDto
import com.wanadolabs.data.remote.errorMessage
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.remote.send
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.serialization.json.JsonElement

/**
 * Email-and-password accounts through Firebase Authentication's REST API, so the same code runs on
 * Android, iOS and the web without a Firebase SDK. Signing up is optional: everything except saving
 * your own labs works without an account.
 */
class AuthRepositoryImpl(
    private val prefs: PreferencesManager,
    private val http: HttpClient,
) : AuthRepository {
    override var account by mutableStateOf(restore())
        private set

    override val signedIn: Boolean
        get() = account != null

    override suspend fun signUp(name: String, email: String, password: String) = networkResult {
        val displayName = name.trim()
        val created =
            post("signUp", PasswordSignInDto(email.trim(), password))
                .reply<AuthReplyDto>()
                .toAccount(displayName)
        // The display name is stored on the account so it follows the person to their devices.
        val named =
            if (displayName.isEmpty()) created
            else
                post("update", ProfileUpdateDto(created.idToken, displayName))
                    .reply<AuthReplyDto>()
                    .toAccount(displayName, previous = created)
        named.also(::remember)
    }

    override suspend fun signIn(email: String, password: String) = networkResult {
        post("signInWithPassword", PasswordSignInDto(email.trim(), password))
            .reply<AuthReplyDto>()
            .toAccount(name = "")
            .also(::remember)
    }

    override suspend fun sendPasswordReset(email: String) = networkResult {
        post("sendOobCode", PasswordResetDto(email.trim()))
        Unit
    }

    override fun signOut() = remember(null)

    /** A valid ID token for Firestore calls, refreshed a minute before it would expire. */
    override suspend fun token(): Result<String> = networkResult {
        val current = account ?: throw AccountException("Sign in to use your labs.")
        val expires = Instant.fromEpochMilliseconds(current.expiresAt)
        if (Clock.System.now() < expires - REFRESH_MARGIN) return@networkResult current.idToken
        val response =
            http.send(TOKEN_URL) {
                method = HttpMethod.Post
                withApiKey()
                setBody(
                    FormDataContent(
                        parameters {
                            append("grant_type", "refresh_token")
                            append("refresh_token", current.refreshToken)
                        }
                    )
                )
            }
        if (!response.status.isSuccess()) {
            // A revoked or expired refresh token means the person has to sign in again.
            if (response.status.value in 400..403) signOut()
            throw AccountException(
                sentenceFor(response.errorMessage())
                    ?: "Could not refresh your sign-in. Check your connection."
            )
        }
        val reply = response.reply<TokenRefreshReplyDto>()
        val fresh =
            current.copy(
                idToken = reply.idToken,
                refreshToken = reply.refreshToken.ifEmpty { current.refreshToken },
                expiresAt = expiresAt(reply.expiresIn),
            )
        remember(fresh)
        fresh.idToken
    }

    /**
     * Calls one of the accounts endpoints, such as `signUp`. A failure throws the sentence for
     * Firebase's error code.
     */
    private suspend inline fun <reified B : Any> post(endpoint: String, request: B): HttpResponse {
        val response =
            http.send("$ACCOUNTS_URL:$endpoint") {
                method = HttpMethod.Post
                withApiKey()
                contentType(ContentType.Application.Json)
                setBody(request)
            }
        if (!response.status.isSuccess())
            throw AccountException(
                sentenceFor(response.errorMessage())
                    ?: "Something went wrong (${response.status.value}). Try again."
            )
        return response
    }

    private suspend inline fun <reified T> HttpResponse.reply(): T = bodyOr {
        AccountException("Something went wrong (${status.value}). Try again.")
    }

    /** Firebase's REST endpoints identify the project by its web API key. */
    private fun HttpRequestBuilder.withApiKey() =
        url.parameters.append("key", BuildKonfig.FIREBASE_API_KEY)

    /**
     * When a token that lasts [seconds] (as Firebase writes it; an hour when missing) runs out, in
     * milliseconds since 1970.
     */
    private fun expiresAt(seconds: String): Long {
        val lifetime = seconds.toLongOrNull()?.seconds ?: TOKEN_LIFETIME
        return (Clock.System.now() + lifetime).toEpochMilliseconds()
    }

    /** Reads a sign-in reply, keeping what [previous] knew for anything the reply leaves out. */
    private fun AuthReplyDto.toAccount(name: String, previous: Account? = null) =
        Account(
            uid = localId.ifEmpty { previous?.uid.orEmpty() },
            email = email.ifEmpty { previous?.email.orEmpty() },
            name = displayName.ifBlank { name.ifBlank { previous?.name.orEmpty() } },
            idToken = idToken.ifEmpty { previous?.idToken.orEmpty() },
            refreshToken = refreshToken.ifEmpty { previous?.refreshToken.orEmpty() },
            expiresAt = expiresAt(expiresIn),
        )

    /** Makes [signedIn] the current account and keeps it on the device (null signs out). */
    private fun remember(signedIn: Account?) {
        account = signedIn
        prefs.putString(
            PREF_ACCOUNT,
            signedIn?.let { NetworkJson.encodeToString(Account.serializer(), it) }.orEmpty(),
        )
    }

    private fun restore(): Account? {
        val saved = prefs.getString(PREF_ACCOUNT)?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { NetworkJson.decodeFromString(Account.serializer(), saved) }
            .getOrNull()
            ?.takeIf { it.uid.isNotBlank() && it.refreshToken.isNotBlank() }
    }

    companion object {
        private const val ACCOUNTS_URL = "https://identitytoolkit.googleapis.com/v1/accounts"
        private const val TOKEN_URL = "https://securetoken.googleapis.com/v1/token"
        private val TOKEN_LIFETIME = 1.hours
        private val REFRESH_MARGIN = 1.minutes
        private const val PREF_ACCOUNT = "account"

        /** Firebase answers with codes like EMAIL_EXISTS; people should see a sentence instead. */
        fun friendly(reply: JsonElement?): String? =
            reply
                ?.let {
                    runCatching {
                        NetworkJson.decodeFromJsonElement(ErrorReplyDto.serializer(), it)
                    }
                }
                ?.getOrNull()
                ?.message
                .let(::sentenceFor)

        /**
         * The sentence for a Firebase error [code] (which may carry details after a space or
         * colon), or null when there is no code.
         */
        private fun sentenceFor(code: String?): String? {
            if (code.isNullOrBlank()) return null
            return when (code.substringBefore(' ').substringBefore(':')) {
                "EMAIL_EXISTS" -> "There is already an account with that email. Try signing in."
                "EMAIL_NOT_FOUND",
                "INVALID_PASSWORD",
                "INVALID_LOGIN_CREDENTIALS" -> "That email and password don't match an account."
                "INVALID_EMAIL" -> "That doesn't look like an email address."
                "WEAK_PASSWORD" -> "Choose a password with at least 6 characters."
                "MISSING_PASSWORD" -> "Enter a password."
                "TOO_MANY_ATTEMPTS_TRY_LATER" -> "Too many tries. Wait a few minutes and try again."
                "USER_DISABLED" -> "This account has been turned off."
                "TOKEN_EXPIRED",
                "INVALID_REFRESH_TOKEN",
                "USER_NOT_FOUND" -> "Please sign in again."
                "OPERATION_NOT_ALLOWED" -> "Email sign-in is not switched on for this app yet."
                else -> code.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
            }
        }
    }
}
