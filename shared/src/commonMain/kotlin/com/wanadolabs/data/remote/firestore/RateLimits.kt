package com.wanadolabs.data.remote.firestore

import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/**
 * How often a learner has done one limited action (sent an invitation, filed a report, earned a
 * capped reward) in the current window, at limits/{uid}/actions/{action}. [start] is set by the
 * server when a window opens.
 */
@Serializable data class RateWindow(val count: Int, val start: Instant? = null)

/**
 * Rate limits the security rules enforce without server code: an action's write must, in the same
 * commit, count itself in its [RateWindow] (`withinRateLimit` in firebase/firestore.rules). Every
 * limit counts in one [WINDOW]; each area names its actions and their maximum.
 *
 * A repository reads the window first ([path]); [isSpent] then explains a refusal before the rules
 * would give a bare permission error, and [countOne] is the write to add to the commit.
 */
object RateLimits {
    /** Must equal `rateWindowHours()` in firebase/firestore.rules (RulesMirrorTest checks it). */
    val WINDOW = 24.hours

    fun path(uid: String, action: String) = "limits/$uid/actions/$action"

    /** Whether [window] (as last read; null when never used) has no room for one more at [now]. */
    fun isSpent(window: FirestoreDocument<RateWindow>?, now: Instant, max: Int): Boolean =
        window != null && isOpen(window.data, now) && window.data.count >= max

    /**
     * The write that counts one more [action] for [uid], given its [window] as last read. A window
     * that has run out starts again at 1. The precondition makes a concurrent count fail as a
     * conflict instead of being lost.
     */
    fun countOne(
        uid: String,
        action: String,
        window: FirestoreDocument<RateWindow>?,
        now: Instant,
    ): DocumentWrite {
        val path = path(uid, action)
        val unchanged =
            window?.let { Precondition.UpdatedAt(it.updateTime) } ?: Precondition.Exists(false)
        return if (window != null && isOpen(window.data, now))
            DocumentWrite.transform(
                path,
                listOf(FieldTransform.Increment(RateWindow::count.name, 1)),
                unchanged,
            )
        else
            DocumentWrite.set(
                path,
                RateWindow(count = 1),
                transforms = listOf(FieldTransform.ServerTime(RateWindow::start.name)),
                precondition = unchanged,
            )
    }

    private fun isOpen(window: RateWindow, now: Instant): Boolean =
        window.start != null && now < window.start + WINDOW
}
