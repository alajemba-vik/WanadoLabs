package com.wanadolabs.data.repository

import com.wanadolabs.data.model.Account

/**
 * Email-and-password accounts. Signing up is optional: everything except saving your own labs works
 * without an account. [account] is observable Compose state, so screens update when it changes.
 */
interface AuthRepository {
    val account: Account?
    val signedIn: Boolean

    suspend fun signUp(name: String, email: String, password: String)

    suspend fun signIn(email: String, password: String)

    suspend fun sendPasswordReset(email: String)

    fun signOut()

    /**
     * A valid ID token for calls made on the person's behalf, refreshed when it is about to expire.
     */
    suspend fun token(): String
}
