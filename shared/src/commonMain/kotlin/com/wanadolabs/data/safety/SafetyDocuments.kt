package com.wanadolabs.data.safety

import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.data.activity.storedCode
import kotlin.time.Instant
import kotlinx.serialization.Serializable

/** users/{uid}/blocks/{blockedUid}: the block itself is the document; it only says when. */
@Serializable internal data class BlockDocument(val createdAt: Instant? = null)

/**
 * users/{uid}/settings/preferences. [activity] holds `false` for each category code the learner
 * turned off; a category not listed is on. The rules read both fields (`activityWanted`, and the
 * rematch rule of the challenge invitations).
 */
@Serializable
internal data class PreferencesDocument(
    val allowRematchInvites: Boolean = true,
    val activity: Map<String, Boolean> = emptyMap(),
) {
    fun toPreferences() =
        SocialPreferences(
            allowRematchInvites = allowRematchInvites,
            mutedActivity = ActivityCategory.entries.filter { activity[it.code] == false }.toSet(),
        )

    companion object {
        fun of(preferences: SocialPreferences) =
            PreferencesDocument(
                allowRematchInvites = preferences.allowRematchInvites,
                activity = preferences.mutedActivity.associate { it.code to false },
            )
    }
}

/**
 * reports/{reporterId}~{kind}~{targetId}. One per reporter and target, so reporting twice can't
 * pile up; [outcome] and [closedAt] are set by the moderator who closes it.
 */
@Serializable
internal data class ReportDocument(
    val reporterId: String,
    val kind: ReportKind,
    val targetId: String,
    val reason: ReportReason,
    val note: String = "",
    val createdAt: Instant? = null,
    val status: ReportStatus = ReportStatus.OPEN,
    val outcome: ReportOutcome? = null,
    val closedAt: Instant? = null,
) {
    fun toReport(id: String) =
        Report(id, reporterId, kind, targetId, reason, note, createdAt, status, outcome)

    companion object {
        /** The report's id: who reported what. */
        fun idOf(reporterId: String, kind: ReportKind, targetId: String) =
            "$reporterId~${kind.storedCode()}~$targetId"
    }
}

/** What closing a report changes, and nothing else. */
@Serializable
internal data class ReportClosing(
    val status: ReportStatus,
    val outcome: ReportOutcome,
    val closedAt: Instant? = null,
)
