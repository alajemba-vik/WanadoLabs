package com.wanadolabs.data.model

import kotlinx.serialization.Serializable

/**
 * Who is signed in, kept on the device between launches. [idToken] is short-lived;
 * [com.wanadolabs.data.repository.AuthRepository.token] refreshes it when needed. [expiresAt] is in
 * milliseconds since 1970.
 */
@Serializable
data class Account(
    val uid: String,
    val email: String,
    val name: String,
    val idToken: String,
    val refreshToken: String,
    val expiresAt: Long,
)

/** An account or saved-labs call failed; the message is a sentence to show as is. */
class AccountException(message: String) : Exception(message)
