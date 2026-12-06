package com.wanadolabs.data.repository

import com.wanadolabs.data.model.Account
import com.wanadolabs.data.model.AccountEnding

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

    /**
     * Checks that the signed-in account still exists. One deleted on another device, or turned off,
     * is signed out here, and [ending] says why. A failure to reach the server changes nothing.
     */
    suspend fun verify(): Result<Unit> = Result.success(Unit)

    /**
     * Why the app last signed the learner out without being asked, until [dismissEnding]; null
     * otherwise. Observable Compose state, like [account].
     */
    val ending: AccountEnding?
        get() = null

    /** The learner has read why they were signed out. */
    fun dismissEnding() {}
}
