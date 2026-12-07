package com.wanadolabs.data.community

import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor

/**
 * Moderation of the community library, for the people listed in `admins/` (set by hand in the
 * Firebase console; docs/SOCIAL_BACKEND.md, section 13). Only they may write the `moderation` log
 * and decide a lab; the security rules refuse everyone else, whatever the app shows.
 *
 * Each decision is one commit: an entry in the moderation log (outcome, reason, moderator, time)
 * and the lab moved to match it. While no moderator exists, submitted labs simply wait: public
 * publishing is reviewed-only, and sharing by link keeps working.
 */
interface ModerationRepository {
    /** Whether the signed-in learner is a moderator. */
    suspend fun isModerator(): Result<Boolean>

    /** One page of the labs waiting for a decision, oldest first. */
    suspend fun queue(after: PageCursor? = null): Result<ItemPage<Publication>>

    /**
     * The version of [labId] waiting for a decision (its latest), to read and try before deciding.
     */
    suspend fun versionToReview(labId: String): Result<CommunityLabVersion>

    /**
     * Approves [labId]'s latest version for the public library: the lab becomes public and shows
     * that version's listing. Fails with [CommunityProblem.ALREADY_REVIEWED] when it isn't waiting.
     */
    suspend fun approve(labId: String): Result<Unit>

    /**
     * The author approves their own [labId] while [com.wanadolabs.AppConfig.AUTO_PUBLISH] is on:
     * the same move as [approve], without the contribution XP that only a moderator's approval
     * pays.
     */
    suspend fun approveOwn(labId: String): Result<Unit>

    /**
     * Turns [labId]'s latest version down for [reason]. A lab already in the library stays there
     * with its approved version; any other stays shared as it was (link sharing may go on).
     */
    suspend fun reject(labId: String, reason: ModerationReason): Result<Unit>

    /** Takes [labId] down for [reason], in any state: nobody but its author opens it again. */
    suspend fun restrict(labId: String, reason: ModerationReason): Result<Unit>
}
