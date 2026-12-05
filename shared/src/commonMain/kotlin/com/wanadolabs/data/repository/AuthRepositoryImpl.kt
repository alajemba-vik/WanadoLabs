package com.wanadolabs.data.repository

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wanadolabs.AppConfig
import com.wanadolabs.core.json.get
import com.wanadolabs.core.json.jsonOf
import com.wanadolabs.core.json.parseJson
import com.wanadolabs.core.json.str
import com.wanadolabs.core.json.toJson
import com.wanadolabs.data.httpRequest
import com.wanadolabs.data.local.PreferencesManager
import com.wanadolabs.data.model.Account
import com.wanadolabs.data.model.AuthException
import com.wanadolabs.data.nowMillis
import kotlinx.serialization.json.JsonElement

/**
 * Email-and-password accounts through Firebase Authentication's REST API, so the same code runs on
 * Android, iOS and the web without a Firebase SDK. Signing up is optional: everything except saving
 * your own labs works without an account.
 */
class AuthRepositoryImpl(private val prefs: PreferencesManager) : AuthRepository {
    override var account by mutableStateOf(restore())
        private set

    override val signedIn: Boolean
        get() = account != null

    private val key
        get() = AppConfig.FIREBASE_API_KEY

    private val base = "https://identitytoolkit.googleapis.com/v1/accounts"

    override suspend fun signUp(name: String, email: String, password: String) {
        val j =
            call(
                "$base:signUp?key=$key",
                jsonOf(
                    "email" to email.trim(),
                    "password" to password,
                    "returnSecureToken" to true,
                ),
            )
        var a = fromAuthResponse(j, name.trim())
        if (name.isNotBlank()) {
            // Store the display name on the account so it follows the person to their other
            // devices.
            val u =
                call(
                    "$base:update?key=$key",
                    jsonOf(
                        "idToken" to a.idToken,
                        "displayName" to name.trim(),
                        "returnSecureToken" to true,
                    ),
                )
            a = fromAuthResponse(u, name.trim(), a)
        }
        set(a)
    }

    override suspend fun signIn(email: String, password: String) {
        set(
            fromAuthResponse(
                call(
                    "$base:signInWithPassword?key=$key",
                    jsonOf(
                        "email" to email.trim(),
                        "password" to password,
                        "returnSecureToken" to true,
                    ),
                ),
                "",
            )
        )
    }

    override suspend fun sendPasswordReset(email: String) {
        call(
            "$base:sendOobCode?key=$key",
            jsonOf("requestType" to "PASSWORD_RESET", "email" to email.trim()),
        )
    }

    override fun signOut() = set(null)

    /** A valid ID token for Firestore calls, refreshed a minute before it would expire. */
    override suspend fun token(): String {
        val a = account ?: throw AuthException("Sign in to use your labs.")
        if (nowMillis() < a.expiresAt - 60_000) return a.idToken
        val r =
            httpRequest(
                "POST",
                "https://securetoken.googleapis.com/v1/token?key=$key",
                mapOf("Content-Type" to "application/x-www-form-urlencoded"),
                "grant_type=refresh_token&refresh_token=${a.refreshToken}",
            )
        val j = runCatching { parseJson(r.body) }.getOrNull()
        if (!r.ok || j == null) {
            // A revoked or expired refresh token means the person has to sign in again.
            if (r.status in 400..403) signOut()
            throw AuthException(
                friendly(j) ?: "Could not refresh your sign-in. Check your connection."
            )
        }
        val fresh =
            a.copy(
                idToken = j["id_token"].str(),
                refreshToken = j["refresh_token"].str(a.refreshToken),
                expiresAt =
                    nowMillis() + (j["expires_in"].str("3600").toLongOrNull() ?: 3600L) * 1000,
            )
        set(fresh)
        return fresh.idToken
    }

    private suspend fun call(url: String, body: JsonElement): JsonElement {
        val r = httpRequest("POST", url, mapOf("Content-Type" to "application/json"), body.toJson())
        val j = runCatching { parseJson(r.body) }.getOrNull()
        if (!r.ok || j == null)
            throw AuthException(friendly(j) ?: "Something went wrong (${r.status}). Try again.")
        return j
    }

    private fun fromAuthResponse(j: JsonElement, name: String, previous: Account? = null) =
        Account(
            uid = j["localId"].str(previous?.uid ?: ""),
            email = j["email"].str(previous?.email ?: ""),
            name = j["displayName"].str("").ifBlank { name.ifBlank { previous?.name ?: "" } },
            idToken = j["idToken"].str(previous?.idToken ?: ""),
            refreshToken = j["refreshToken"].str(previous?.refreshToken ?: ""),
            expiresAt = nowMillis() + (j["expiresIn"].str("3600").toLongOrNull() ?: 3600L) * 1000,
        )

    private fun set(a: Account?) {
        account = a
        prefs.putString(
            PREF,
            if (a == null) ""
            else
                jsonOf(
                        "uid" to a.uid,
                        "email" to a.email,
                        "name" to a.name,
                        "idToken" to a.idToken,
                        "refreshToken" to a.refreshToken,
                        "expiresAt" to a.expiresAt.toString(),
                    )
                    .toJson(),
        )
    }

    private fun restore(): Account? {
        val text = prefs.getString(PREF)?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            val j = parseJson(text)
            Account(
                j["uid"].str(),
                j["email"].str(),
                j["name"].str(),
                j["idToken"].str(),
                j["refreshToken"].str(),
                j["expiresAt"].str("0").toLong(),
            )
        }
            .getOrNull()
            ?.takeIf { it.uid.isNotBlank() && it.refreshToken.isNotBlank() }
    }

    companion object {
        private const val PREF = "account"

        /** Firebase answers with codes like EMAIL_EXISTS; people should see a sentence instead. */
        fun friendly(j: JsonElement?): String? {
            val code = j?.get("error")?.get("message").str("").ifBlank { j?.get("error").str("") }
            if (code.isBlank()) return null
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
