package com.wanadolabs.data.activity

import com.wanadolabs.data.remote.firestore.Direction
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.Filter
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.Operator
import com.wanadolabs.data.remote.firestore.Order
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.SetMode
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository

/** [ActivityRepository] on Firestore; docs/SOCIAL_BACKEND.md, "Activity", has the rules. */
class ActivityRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
) : ActivityRepository {
    override suspend fun feed(after: PageCursor?): Result<ActivityPage> = networkResult {
        val uid = signedInUid()
        val query =
            FirestoreQuery(
                ACTIVITY,
                parent = feedOf(uid),
                orderBy = listOf(Order(CREATED_AT, Direction.DESCENDING)),
            )
        val page = firestore.query<ActivityDocument>(query, after)
        ActivityPage(page.items.map { it.data.toEntry(it.id, uid) }, page.next)
    }

    override suspend fun unreadCount(): Result<Int> = networkResult {
        firestore.count(unreadQuery(signedInUid())).toInt()
    }

    override suspend fun markRead(entryId: String): Result<Unit> = networkResult {
        firestore.commit(readMark(entryPath(signedInUid(), entryId)))
    }

    override suspend fun markAllRead(): Result<Unit> = networkResult {
        val query = unreadQuery(signedInUid()).copy(limit = FirestoreQuery.MAX_LIMIT)
        // Each pass reads unread entries from the top again: the ones just marked no longer match,
        // so the loop ends when none are left.
        do {
            val unread = firestore.query<ActivityDocument>(query).items
            if (unread.isNotEmpty()) firestore.commit(unread.map { readMark(it.path) })
        } while (unread.size == query.limit)
    }

    override suspend fun recordAnswer(entryId: String, action: ActivityAction): Result<Unit> =
        networkResult {
            firestore.commit(
                DocumentWrite.set(
                    entryPath(signedInUid(), entryId),
                    ActivityAnswer(action),
                    SetMode.MERGE,
                    precondition = Precondition.Exists(true),
                )
            )
        }

    override suspend fun deliver(notices: List<ActivityNotice>): Result<Unit> = networkResult {
        val writerId = signedInUid()
        for (notice in notices) {
            val recipientId = notice.recipientId ?: writerId
            val document = ActivityDocument.of(notice, writerId, recipientId)
            val write =
                DocumentWrite.set(
                    entryPath(recipientId, document.entryId),
                    document,
                    transforms = listOf(FieldTransform.ServerTime(CREATED_AT)),
                    precondition = Precondition.Exists(false),
                )
            try {
                firestore.commit(write)
            } catch (refused: FirestoreException) {
                if (refused.problem !in SKIPPED) throw refused
            }
        }
    }

    private fun signedInUid(): String =
        auth.account?.uid ?: throw ActivityException(ActivityProblem.SIGN_IN_FIRST)

    private fun unreadQuery(uid: String) =
        FirestoreQuery(
            ACTIVITY,
            parent = feedOf(uid),
            filters = listOf(Filter(READ, Operator.EQUAL, false)),
            orderBy = listOf(Order(CREATED_AT, Direction.DESCENDING)),
        )

    private fun readMark(path: String) =
        DocumentWrite.set(
            path,
            ActivityReadMark(read = true),
            SetMode.MERGE,
            precondition = Precondition.Exists(true),
        )

    private companion object {
        const val ACTIVITY = "activity"
        val CREATED_AT = ActivityDocument::createdAt.name
        val READ = ActivityDocument::read.name

        /**
         * Delivery refusals that are not failures: [FirestoreProblem.CONFLICT], the entry is
         * already there; [FirestoreProblem.PERMISSION_DENIED], the recipient blocked the sender or
         * turned the category off (see [ActivityRepository.deliver]).
         */
        val SKIPPED = setOf(FirestoreProblem.CONFLICT, FirestoreProblem.PERMISSION_DENIED)

        fun feedOf(uid: String) = "users/$uid"

        fun entryPath(uid: String, entryId: String) = "${feedOf(uid)}/$ACTIVITY/$entryId"
    }
}
