package com.wanadolabs.data.safety

import com.wanadolabs.data.activity.storedCode
import com.wanadolabs.data.remote.firestore.Direction
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.Filter
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreQuery
import com.wanadolabs.data.remote.firestore.Operator
import com.wanadolabs.data.remote.firestore.Order
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.RateLimits
import com.wanadolabs.data.remote.firestore.RateWindow
import com.wanadolabs.data.remote.firestore.SetMode
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository
import kotlin.time.Clock

/** [SafetyRepository] on Firestore; docs/SOCIAL_BACKEND.md, "Blocking" and "Reports". */
class SafetyRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val clock: Clock = Clock.System,
) : SafetyRepository {
    override suspend fun block(learnerId: String): Result<Unit> = networkResult {
        val uid = signedInUid()
        require(learnerId != uid) { "A learner can't block themselves" }
        // Blocking again only moves the block's time.
        firestore.commit(
            DocumentWrite.set(
                blockPath(uid, learnerId),
                BlockDocument(),
                transforms = listOf(FieldTransform.ServerTime(CREATED_AT)),
            )
        )
    }

    override suspend fun unblock(learnerId: String): Result<Unit> = networkResult {
        firestore.commit(DocumentWrite.delete(blockPath(signedInUid(), learnerId)))
    }

    override suspend fun isBlocked(learnerId: String): Result<Boolean> = networkResult {
        firestore.get<BlockDocument>(blockPath(signedInUid(), learnerId)) != null
    }

    override suspend fun blocked(after: PageCursor?): Result<BlockedPage> = networkResult {
        val query =
            FirestoreQuery(
                BLOCKS,
                parent = "users/${signedInUid()}",
                orderBy = listOf(Order(CREATED_AT, Direction.DESCENDING)),
            )
        val page = firestore.query<BlockDocument>(query, after)
        BlockedPage(page.items.map { BlockedLearner(it.id, it.data.createdAt) }, page.next)
    }

    override suspend fun preferences(): Result<SocialPreferences> = networkResult {
        val document = firestore.get<PreferencesDocument>(preferencesPath(signedInUid()))
        document?.data?.toPreferences() ?: SocialPreferences()
    }

    override suspend fun savePreferences(preferences: SocialPreferences): Result<Unit> =
        networkResult {
            firestore.commit(
                DocumentWrite.set(
                    preferencesPath(signedInUid()),
                    PreferencesDocument.of(preferences),
                )
            )
        }

    override suspend fun reportLearner(
        learnerId: String,
        reason: ReportReason,
        note: String,
    ): Result<Unit> = report(ReportKind.LEARNER, learnerId, reason, note)

    override suspend fun reportLab(labId: String, reason: ReportReason, note: String) =
        report(ReportKind.LAB, labId, reason, note)

    override suspend fun openReports(after: PageCursor?): Result<ReportPage> = networkResult {
        // Signed out gets the same reason as everywhere else; the rules then check for a moderator.
        signedInUid()
        val query =
            FirestoreQuery(
                REPORTS,
                filters = listOf(Filter(STATUS, Operator.EQUAL, ReportStatus.OPEN.storedCode())),
                orderBy = listOf(Order(CREATED_AT)),
            )
        val page = firestore.query<ReportDocument>(query, after)
        ReportPage(page.items.map { it.data.toReport(it.id) }, page.next)
    }

    override suspend fun closeReport(reportId: String, outcome: ReportOutcome): Result<Unit> =
        networkResult {
            signedInUid()
            // The rules let only a moderator close a report, and only once.
            firestore.commit(
                DocumentWrite.set(
                    "$REPORTS/$reportId",
                    ReportClosing(ReportStatus.CLOSED, outcome),
                    SetMode.MERGE,
                    transforms = listOf(FieldTransform.ServerTime(CLOSED_AT)),
                    precondition = Precondition.Exists(true),
                )
            )
        }

    /**
     * Files one report, counted in the reporter's rate window in the same commit (the rules check
     * both). The report and the window are read first, so a repeat or a spent window gets its own
     * reason instead of the rules' bare refusal.
     */
    private suspend fun report(
        kind: ReportKind,
        targetId: String,
        reason: ReportReason,
        note: String,
    ): Result<Unit> = networkResult {
        val uid = signedInUid()
        require(kind in reason.kinds) { "$reason is not a reason to report a $kind" }
        val words = note.trim()
        if (words.length > SafetyPolicy.REPORT_NOTE_MAX)
            throw SafetyException(SafetyProblem.NOTE_TOO_LONG)
        val path = "$REPORTS/${ReportDocument.idOf(uid, kind, targetId)}"
        if (firestore.get<ReportDocument>(path) != null)
            throw SafetyException(SafetyProblem.ALREADY_REPORTED)
        val windowPath = RateLimits.path(uid, SafetyPolicy.REPORT_ACTION)
        val window = firestore.get<RateWindow>(windowPath)
        val now = clock.now()
        if (RateLimits.isSpent(window, now, SafetyPolicy.REPORTS_PER_DAY))
            throw SafetyException(SafetyProblem.REPORT_LIMIT_REACHED)
        firestore.commit(
            DocumentWrite.set(
                path,
                ReportDocument(uid, kind, targetId, reason, words),
                transforms = listOf(FieldTransform.ServerTime(CREATED_AT)),
                precondition = Precondition.Exists(false),
            ),
            RateLimits.countOne(uid, SafetyPolicy.REPORT_ACTION, window, now),
        )
    }

    private fun signedInUid(): String =
        auth.account?.uid ?: throw SafetyException(SafetyProblem.SIGN_IN_FIRST)

    private companion object {
        const val BLOCKS = "blocks"
        const val REPORTS = "reports"
        val CREATED_AT = ReportDocument::createdAt.name
        val CLOSED_AT = ReportDocument::closedAt.name
        val STATUS = ReportDocument::status.name

        fun blockPath(uid: String, learnerId: String) = "users/$uid/$BLOCKS/$learnerId"

        fun preferencesPath(uid: String) = "users/$uid/settings/preferences"
    }
}
