package com.wanadolabs.data.activity

import kotlin.time.Instant
import kotlinx.serialization.Serializable

/**
 * An activity entry as users/{uid}/activity/{entryId} stores it. The field names are the ones
 * `isActivityShape` in firebase/firestore.rules allows; [createdAt] is left null when writing and
 * set by the server.
 */
@Serializable
internal data class ActivityDocument(
    val category: ActivityCategory,
    val resourceKind: ResourceKind,
    val resourceId: String,
    val actorId: String? = null,
    val detail: String? = null,
    val createdAt: Instant? = null,
    val read: Boolean = false,
    val action: ActivityAction? = null,
) {
    /**
     * The entry's id, `{category}~{resourceId}~{detail or -}~{actorId or self}`. The same event
     * always gets the same id, so a retried or repeated delivery lands on the entry already there;
     * the rules recompute it (`activityEntryId`).
     */
    val entryId: String
        get() =
            listOf(category.code, resourceId, detail ?: NO_DETAIL, actorId ?: NO_ACTOR)
                .joinToString(ID_SEPARATOR)

    fun toEntry(id: String, readerId: String) =
        ActivityEntry(
            id = id,
            category = category,
            resource = ActivityResource(resourceKind, resourceId),
            actorId = actorId,
            detail = detail,
            createdAt = createdAt,
            read = read,
            action = action,
            // A direct invitation's id is `{resource}~{recipient}` (docs/SOCIAL_BACKEND.md).
            invitationId =
                if (category.asksForAnswer) resourceId + ID_SEPARATOR + readerId else null,
        )

    companion object {
        private const val ID_SEPARATOR = "~"
        private const val NO_DETAIL = "-"
        private const val NO_ACTOR = "self"

        /** The document for [notice], written by [writerId] into [recipientId]'s feed. */
        fun of(notice: ActivityNotice, writerId: String, recipientId: String) =
            ActivityDocument(
                category = notice.category,
                resourceKind = notice.category.resource,
                resourceId = notice.resourceId ?: recipientId,
                actorId = writerId.takeIf { notice.category.writer == ActivityWriter.PEER },
                detail = notice.detail,
                action = ActivityAction.PENDING.takeIf { notice.category.asksForAnswer },
            )
    }
}

/** What marking an entry read changes, and nothing else. */
@Serializable internal data class ActivityReadMark(val read: Boolean)

/** What answering an entry changes, and nothing else. */
@Serializable internal data class ActivityAnswer(val action: ActivityAction)
