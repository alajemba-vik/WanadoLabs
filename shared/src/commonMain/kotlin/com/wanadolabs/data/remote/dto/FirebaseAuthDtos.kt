package com.wanadolabs.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Firebase Authentication REST: signUp and signInWithPassword. */
@Serializable
data class PasswordSignInDto(
    val email: String,
    val password: String,
    val returnSecureToken: Boolean = true,
)

/** Firebase Authentication REST: update, used to store the display name on a new account. */
@Serializable
data class ProfileUpdateDto(
    val idToken: String,
    val displayName: String,
    val returnSecureToken: Boolean = true,
)

/** Firebase Authentication REST: sendOobCode for a password reset email. */
@Serializable
data class PasswordResetDto(val email: String, val requestType: String = "PASSWORD_RESET")

/** Firebase Authentication REST: delete, which removes the account the token belongs to. */
@Serializable data class AccountDeleteDto(val idToken: String)

/** Firebase Authentication REST: lookup, which fails once the token's account is gone. */
@Serializable data class AccountLookupDto(val idToken: String)

/** What signUp, signInWithPassword and update answer. Fields a reply leaves out read as "". */
@Serializable
data class AuthReplyDto(
    val localId: String = "",
    val email: String = "",
    val displayName: String = "",
    val idToken: String = "",
    val refreshToken: String = "",
    val expiresIn: String = "",
)

/** What the secure token endpoint answers to a refresh; it names its fields in snake case. */
@Serializable
data class TokenRefreshReplyDto(
    @SerialName("id_token") val idToken: String = "",
    @SerialName("refresh_token") val refreshToken: String = "",
    @SerialName("expires_in") val expiresIn: String = "",
)
