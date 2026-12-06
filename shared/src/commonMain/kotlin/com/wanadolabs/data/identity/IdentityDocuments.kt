package com.wanadolabs.data.identity

import kotlin.time.Instant
import kotlinx.serialization.Serializable

/*
 * The identity documents as Firestore stores them (docs/SOCIAL_BACKEND.md, section 3). Internal to
 * the data layer: screens see OwnProfile and LearnerSummary instead. Server-set timestamps are null
 * when written and filled by a FieldTransform.ServerTime.
 */

/** Where identity lives in Firestore. */
internal object IdentityPaths {
    fun account(uid: String) = "accounts/$uid"

    fun profile(uid: String) = "profiles/$uid"

    fun username(username: String) = "usernames/$username"
}

/** accounts/{uid}: the private account record. Its rules are the foundation's. */
@Serializable
internal data class AccountDocument(val status: String, val createdAt: Instant? = null) {
    companion object {
        /** A learner taking part normally; `deleting` and `deleted` belong to account deletion. */
        const val ACTIVE = "active"
    }
}

/**
 * profiles/{uid}: the public profile. It holds nothing private, so anyone may read it by uid (no
 * one may list profiles). [xp] changes only with a reward ([lastRewardId] names it).
 */
@Serializable
internal data class ProfileDocument(
    val username: String,
    val displayName: String,
    val avatarId: String,
    val xp: Int = 0,
    val lastRewardId: String? = null,
    val createdAt: Instant? = null,
    val usernameChangedAt: Instant? = null,
)

/** The part of a profile the learner edits freely. */
@Serializable internal data class IdentityEdit(val displayName: String, val avatarId: String)

/** The part of a profile a username change moves; the time is set by the server. */
@Serializable
internal data class UsernameChange(val username: String, val usernameChangedAt: Instant? = null)

/** usernames/{username}: who holds a normalised username. */
@Serializable internal data class UsernameDocument(val uid: String, val createdAt: Instant? = null)
