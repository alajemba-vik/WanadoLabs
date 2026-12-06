package com.wanadolabs.data.activity

import com.wanadolabs.data.remote.firestore.PageCursor

/**
 * The signed-in learner's activity feed (users/{uid}/activity), and the one way any feature puts an
 * event into someone's feed. Only the recipient reads their feed; the rules let others write into
 * it only with the relationship each [ActivityCategory] needs, never from a learner the recipient
 * blocked, and never a category the recipient turned off. There are no push notifications (the free
 * Spark plan has no messaging server); the feed works without them.
 *
 * Signed out, every call fails with [ActivityException] ([ActivityProblem.SIGN_IN_FIRST]).
 */
interface ActivityRepository {
    /** The activity screen: one page of the feed, newest first, continuing after [after]. */
    suspend fun feed(after: PageCursor? = null): Result<ActivityPage>

    /**
     * The unread badge: how many entries are unread. It is a count, not a read of the feed, so it
     * costs one read per thousand entries.
     */
    suspend fun unreadCount(): Result<Int>

    /** Opening an entry: marks [entryId] read. */
    suspend fun markRead(entryId: String): Result<Unit>

    /** "Mark all as read": every unread entry, page by page. */
    suspend fun markAllRead(): Result<Unit>

    /**
     * After the learner accepted or declined the invitation an entry asked about (through the
     * challenge or league repository), records [action] on [entryId] so the feed stops asking.
     */
    suspend fun recordAnswer(entryId: String, action: ActivityAction): Result<Unit>

    /**
     * Puts each of [notices] into its recipient's feed, each in its own commit, after the event's
     * own commit succeeded. Called by the challenge, league, community and progression features.
     *
     * A notice already delivered (same event, same id) is left as it is. A notice the recipient's
     * rules refuse is skipped on purpose: the recipient blocked the sender or turned that category
     * off, and the event itself already happened, so neither is the sender's failure. Any other
     * failure ends the delivery and is returned.
     */
    suspend fun deliver(notices: List<ActivityNotice>): Result<Unit>
}
