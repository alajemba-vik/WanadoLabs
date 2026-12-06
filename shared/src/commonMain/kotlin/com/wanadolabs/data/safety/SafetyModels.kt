package com.wanadolabs.data.safety

import com.wanadolabs.data.activity.ActivityCategory
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * The numbers safety decides. The rules repeat them (`reportsPerDay()`, `reportNoteMax()` in
 * firebase/firestore.rules) and RulesMirrorTest fails when the two differ.
 */
object SafetyPolicy {
    /** Reports one learner may file in a rate window, so reporting can't become harassment. */
    const val REPORTS_PER_DAY = 10

    /** The longest note a report may carry, in characters. */
    const val REPORT_NOTE_MAX = 500

    /** The rate-limit action reports count under (limits/{uid}/actions/report). */
    internal const val REPORT_ACTION = "report"
}

/** A learner the signed-in learner blocked, by uid, and since when (the server's time). */
data class BlockedLearner(val uid: String, val since: Instant?)

/**
 * The signed-in learner's own social settings. [allowRematchInvites] lets previous opponents invite
 * them directly again; [mutedActivity] lists the categories that never reach their feed (the rules
 * refuse them, so it holds on every device).
 */
data class SocialPreferences(
    val allowRematchInvites: Boolean = true,
    val mutedActivity: Set<ActivityCategory> = emptySet(),
)

/** What a report is about. */
@Serializable
enum class ReportKind {
    /** A community lab, by its id. */
    @SerialName("lab") LAB,
    /** A learner, by uid: their profile, names or behaviour in challenges and leagues. */
    @SerialName("learner") LEARNER,
}

/** Why something was reported; the same codes moderators give for their decisions. */
@Serializable
enum class ReportReason(val kinds: Set<ReportKind>) {
    @SerialName("inappropriate") INAPPROPRIATE(ReportKind.entries.toSet()),
    @SerialName("harassment") HARASSMENT(ReportKind.entries.toSet()),
    @SerialName("personal_info") PERSONAL_INFO(ReportKind.entries.toSet()),
    @SerialName("promotion") PROMOTION(ReportKind.entries.toSet()),
    @SerialName("harmful") HARMFUL(ReportKind.entries.toSet()),
    /** Only a lab can teach wrong science. */
    @SerialName("misleading_science") MISLEADING_SCIENCE(setOf(ReportKind.LAB)),
    /** Only a lab can be broken. */
    @SerialName("broken") BROKEN(setOf(ReportKind.LAB)),
}

/** How a moderator closed a report. */
@Serializable
enum class ReportOutcome {
    /** Nothing broke the rules. */
    @SerialName("no_action") NO_ACTION,
    /** The moderator acted: a lab restricted through moderation, for example. */
    @SerialName("action_taken") ACTION_TAKEN,
}

/** Whether a moderator has dealt with a report yet. */
@Serializable
enum class ReportStatus {
    @SerialName("open") OPEN,
    @SerialName("closed") CLOSED,
}

/**
 * A report as moderators see it. [reporterId] and [targetId] are uids or a lab id; [note] is the
 * reporter's own words, possibly empty.
 */
data class Report(
    val id: String,
    val reporterId: String,
    val kind: ReportKind,
    val targetId: String,
    val reason: ReportReason,
    val note: String,
    val createdAt: Instant?,
    val status: ReportStatus,
    val outcome: ReportOutcome?,
)
