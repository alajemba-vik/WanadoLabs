package com.wanadolabs.data.safety

import com.wanadolabs.data.remote.firestore.PageCursor

/**
 * Keeping learners safe: blocking, reports, and the learner's own social settings. The rules in
 * firebase/firestore.rules enforce each of these; the app only asks.
 *
 * Signed out, every call fails with [SafetyException] ([SafetyProblem.SIGN_IN_FIRST]).
 */
interface SafetyRepository {
    /**
     * Blocks [learnerId]. From then on the rules refuse their direct invitations and their activity
     * in the learner's feed; the screens also hide their labs and results.
     */
    suspend fun block(learnerId: String): Result<Unit>

    suspend fun unblock(learnerId: String): Result<Unit>

    /** Whether the learner blocked [learnerId], for the block or unblock button on a profile. */
    suspend fun isBlocked(learnerId: String): Result<Boolean>

    /** The settings screen's blocked list: one page, continuing after [after]. */
    suspend fun blocked(after: PageCursor? = null): Result<BlockedPage>

    /** The learner's social settings; the defaults until they change one. */
    suspend fun preferences(): Result<SocialPreferences>

    suspend fun savePreferences(preferences: SocialPreferences): Result<Unit>

    /**
     * Reports learner [learnerId] for [reason], with an optional [note] in the reporter's words.
     * Fails with [SafetyProblem.ALREADY_REPORTED], [SafetyProblem.REPORT_LIMIT_REACHED] or
     * [SafetyProblem.NOTE_TOO_LONG] when those apply.
     */
    suspend fun reportLearner(learnerId: String, reason: ReportReason, note: String): Result<Unit>

    /** Reports community lab [labId], as [reportLearner] does for a learner. */
    suspend fun reportLab(labId: String, reason: ReportReason, note: String): Result<Unit>

    /** Moderators only: open reports, oldest first, continuing after [after]. */
    suspend fun openReports(after: PageCursor? = null): Result<ReportPage>

    /** Moderators only: closes report [reportId] with [outcome]. */
    suspend fun closeReport(reportId: String, outcome: ReportOutcome): Result<Unit>
}

/** One page of blocked learners, most recent first; [next] is null on the last page. */
data class BlockedPage(val learners: List<BlockedLearner>, val next: PageCursor?)

/** One page of reports; [next] is null on the last page. */
data class ReportPage(val reports: List<Report>, val next: PageCursor?)
