package com.wanadolabs.data.model

/** Who is signed in. [idToken] is short-lived; [AuthRepository.token] refreshes it when needed. */
data class Account(
    val uid: String,
    val email: String,
    val name: String,
    val idToken: String,
    val refreshToken: String,
    val expiresAt: Long,
)

class AuthException(message: String) : Exception(message)
