package com.wanadolabs.data.identity

import com.wanadolabs.data.progression.LevelPolicy
import com.wanadolabs.data.progression.Rank
import kotlin.time.Instant

/*
 * A learner's identity in the two shapes its visibility contexts need. Both come from the public
 * profile (profiles/{uid}), which holds nothing private: no email, no real name, no account state.
 * - OwnProfile: the learner's own page and identity editor.
 * - LearnerSummary: anyone else seeing them, as a lab's author in the community library, a member
 *   of a league or a participant in a challenge. Those three contexts show the same fields.
 * Level and rank are derived from XP every time, never stored.
 */

/** The signed-in learner's own profile. */
data class OwnProfile(
    val uid: String,
    val username: String,
    val displayName: String,
    val avatar: Avatar,
    val xp: Int,
    val createdAt: Instant?,
    /**
     * When the username may change again ([UsernamePolicy.CHANGE_INTERVAL] after the last change),
     * or null when it has never changed and may change now.
     */
    val nextUsernameChange: Instant?,
) {
    val level: Int
        get() = LevelPolicy.levelOf(xp)

    val rank: Rank
        get() = Rank.of(xp)
}

/**
 * Another learner, as the community library, a league or a challenge shows them. A learner whose
 * account was deleted has no summary: screens show them as "Former learner".
 */
data class LearnerSummary(
    val uid: String,
    val username: String,
    val displayName: String,
    val avatar: Avatar,
    val xp: Int,
) {
    val level: Int
        get() = LevelPolicy.levelOf(xp)

    val rank: Rank
        get() = Rank.of(xp)
}

/** What a learner chooses at identity setup. Each part is checked before anything is sent. */
data class IdentityChoice(val username: String, val displayName: String, val avatar: Avatar)
