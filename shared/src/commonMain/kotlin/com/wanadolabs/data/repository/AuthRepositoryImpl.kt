package com.wanadolabs.data.repository

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.BuildKonfig
import com.wanadolabs.data.local.DeviceProgress
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.Account
import com.wanadolabs.data.model.AccountEnding
import com.wanadolabs.data.model.AccountException
import com.wanadolabs.data.model.AccountProblem
import com.wanadolabs.data.remote.FirebaseUrls
import com.wanadolabs.data.remote.NetworkJson
import com.wanadolabs.data.remote.bodyOr
import com.wanadolabs.data.remote.dto.AccountDeleteDto
import com.wanadolabs.data.remote.dto.AccountLookupDto
import com.wanadolabs.data.remote.dto.AuthReplyDto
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

    override var ending by mutableStateOf<AccountEnding?>(null)
        private set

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

    override suspend fun deleteAccount(): Result<Unit> = networkResult {
        post("delete", AccountDeleteDto(token().getOrThrow()))
        signOut()
        ending = AccountEnding.DELETED_HERE
    }

    override suspend fun verify(): Result<Unit> = networkResult {
        if (account == null) return@networkResult
        try {
            post("lookup", AccountLookupDto(token().getOrThrow()))
        } catch (ended: AccountException) {
            if (ended.problem in ENDED) {
                signOut()
                ending = AccountEnding.ENDED_ELSEWHERE
            }
            throw ended
        }
    }

    override fun dismissEnding() {
        ending = null
    }

    /** A valid ID token for Firestore calls, refreshed a minute before it would expire. */
    override suspend fun token(): Result<String> = networkResult {
        val current = account ?: throw AccountException(AccountProblem.SIGN_IN_FOR_LABS)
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
            throw accountError(response.errorMessage())
                ?: AccountException(AccountProblem.REFRESH_FAILED)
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
     * Calls one of the accounts endpoints, such as `signUp`. A failure throws the problem
     * Firebase's error code names.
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
            throw accountError(response.errorMessage())
                ?: AccountException(AccountProblem.SERVER_ERROR, response.status.value)
        return response
    }

    private suspend inline fun <reified T> HttpResponse.reply(): T = bodyOr {
        AccountException(AccountProblem.SERVER_ERROR, status.value)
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
        // Before the account changes, so nothing shows another account's stars in between.
        if (signedIn != null) DeviceProgress.claim(prefs, signedIn.uid)
        else DeviceProgress.release(prefs)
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
            ?.also { DeviceProgress.claim(prefs, it.uid) }
    }

    companion object {
        private val ACCOUNTS_URL = FirebaseUrls.accounts
        private val TOKEN_URL = FirebaseUrls.token
        private val TOKEN_LIFETIME = 1.hours
        private val REFRESH_MARGIN = 1.minutes
        private const val PREF_ACCOUNT = "account"

        /** Problems that mean this account can't be used here any more. */
        private val ENDED =
            setOf(
                AccountProblem.ACCOUNT_GONE,
                AccountProblem.USER_DISABLED,
                AccountProblem.SIGN_IN_AGAIN,
            )

        /**
         * The failure a Firebase error [code] such as EMAIL_EXISTS names (the code may carry
         * details after a space or colon), or null when there is no code.
         */
        internal fun accountError(code: String?): AccountException? {
            if (code.isNullOrBlank()) return null
            val problem =
                when (code.substringBefore(' ').substringBefore(':')) {
                    "EMAIL_EXISTS" -> AccountProblem.EMAIL_EXISTS
                    "EMAIL_NOT_FOUND",
                    "INVALID_PASSWORD",
                    "INVALID_LOGIN_CREDENTIALS" -> AccountProblem.WRONG_CREDENTIALS
                    "INVALID_EMAIL" -> AccountProblem.INVALID_EMAIL
                    "WEAK_PASSWORD" -> AccountProblem.WEAK_PASSWORD
                    "MISSING_PASSWORD" -> AccountProblem.MISSING_PASSWORD
                    "TOO_MANY_ATTEMPTS_TRY_LATER" -> AccountProblem.TOO_MANY_ATTEMPTS
                    "USER_DISABLED" -> AccountProblem.USER_DISABLED
                    "TOKEN_EXPIRED",
                    "INVALID_REFRESH_TOKEN",
                    "INVALID_ID_TOKEN" -> AccountProblem.SIGN_IN_AGAIN
                    "USER_NOT_FOUND" -> AccountProblem.ACCOUNT_GONE
                    "OPERATION_NOT_ALLOWED" -> AccountProblem.EMAIL_SIGN_IN_OFF
                    else ->
                        return AccountException(
                            AccountProblem.OTHER_CODE,
                            detail =
                                code.replace('_', ' ').lowercase().replaceFirstChar {
                                    it.uppercase()
                                },
                        )
                }
            return AccountException(problem)
        }
    }
}
