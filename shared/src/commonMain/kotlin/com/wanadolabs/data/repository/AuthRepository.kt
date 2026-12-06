package com.wanadolabs.data.repository

import com.wanadolabs.data.model.Account

/**
 * Email-and-password accounts. Signing up is optional: everything except saving your own labs works
 * without an account. [account] is observable Compose state, so screens update when it changes.
 * Calls that go over the network return a [Result] whose failure carries a sentence people can
 * read.
 */
interface AuthRepository {
    val account: Account?
    val signedIn: Boolean

    suspend fun signUp(name: String, email: String, password: String): Result<Account>

    suspend fun signIn(email: String, password: String): Result<Account>

    suspend fun sendPasswordReset(email: String): Result<Unit>

    fun signOut()

    /**
     * A valid ID token for calls made on the person's behalf, refreshed when it is about to expire.
     */
    suspend fun token(): Result<String>

    /**
     * Deletes the signed-in Firebase Authentication account, email included, and signs out on this
     * device. It is the last step of account deletion
     * ([com.wanadolabs.data.safety.AccountDeletion]), which signs in again just before so Firebase
     * sees a recent sign-in.
     */
    suspend fun deleteAccount(): Result<Unit>
}
