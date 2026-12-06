package com.wanadolabs.data.community

import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.social.FollowUps
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * [CommunityRepository] on Cloud Firestore (docs/SOCIAL_BACKEND.md, section 7). Every counter moves
 * by exactly one in the same commit as the record it counts (a like, a save, a learner's record),
 * as the security rules require, and with a server-side increment so concurrent learners never
 * overwrite each other.
 */
class CommunityRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val followUps: FollowUps,
) : CommunityRepository {
    override suspend fun discover(
        shelf: LibraryShelf,
        after: PageCursor?,
    ): Result<ItemPage<CommunityLabCard>> = networkResult {
        val query = LibraryQueries.of(shelf) ?: return@networkResult ItemPage(emptyList(), null)
        val page = firestore.query<CommunityLabDocument>(query, after)
        val found =
            if (shelf !is LibraryShelf.Search) page.items
            else page.items.filter { Keywords.matches(it.data.listing.keywords, shelf.text) }
        ItemPage(found.map { it.data.toCard(it.id) }, page.next)
    }

    override suspend fun detail(labId: String): Result<CommunityLabDetail> = networkResult {
        val lab = readableLab(labId).data
        val uid = auth.account?.uid
        val viewer =
            when (uid) {
                null -> LabViewer(false, false, LearnerProgress.NONE, emptySet())
                lab.authorId ->
                    LabViewer(
                        false,
                        false,
                        LearnerProgress.NONE,
                        setOf(LabPermission.START, LabPermission.EDIT),
                    )
                else -> viewerOf(labId, uid)
            }
        CommunityLabDetail(
            card = lab.toCard(labId),
            description = lab.listing.description,
            objectives = lab.listing.objectives,
            servedVersion = if (uid == lab.authorId) lab.version else lab.servedVersion,
            engineVersion = lab.listing.engineVersion,
            status = lab.status,
            visibility = lab.visibility,
            viewer = viewer,
        )
    }

    /** What learner [uid], not the author, has done with [labId]: three reads at once. */
    private suspend fun viewerOf(labId: String, uid: String): LabViewer = coroutineScope {
        val saved = async { firestore.get<SavedDocument>(CommunityPaths.saved(uid, labId)) }
        val liked = async { firestore.get<LikeDocument>(CommunityPaths.like(labId, uid)) }
        val learner = async { firestore.get<LearnerDocument>(CommunityPaths.learner(labId, uid)) }
        LabViewer(
            saved = saved.await() != null,
            liked = liked.await() != null,
            progress = learner.await()?.data?.state?.toProgress() ?: LearnerProgress.NONE,
            permissions =
                setOf(
                    LabPermission.START,
                    LabPermission.SAVE,
                    LabPermission.LIKE,
                    LabPermission.REPORT,
                ),
        )
    }

    override suspend fun recordOpen(detail: CommunityLabDetail): Result<Unit> = networkResult {
        val uid = auth.account?.uid ?: return@networkResult
        val counted =
            LabPermission.EDIT in detail.viewer.permissions ||
                detail.viewer.progress != LearnerProgress.NONE
        if (!counted) record(detail.card.id, uid, LearnerEvent.OPEN)
    }

    override suspend fun start(labId: String): Result<CommunityLabVersion> = networkResult {
        val uid = signedIn()
        val lab = readableLab(labId).data
        val author = lab.authorId == uid
        val number = if (author) lab.version else lab.servedVersion
        val version = readVersion(firestore, labId, number)
        if (!author) record(labId, uid, LearnerEvent.START)
        version
    }

    override suspend fun pinnedVersion(labId: String, version: Int): Result<CommunityLabVersion> =
        networkResult {
            signedIn()
            readableLab(labId)
            readVersion(firestore, labId, version)
        }

    override suspend fun recordCompletion(
        labId: String,
        version: Int,
        stars: Int,
    ): Result<CommunityCompletion> = networkResult {
        val uid = signedIn()
        if (readableLab(labId).data.authorId == uid)
            return@networkResult CommunityCompletion(labId, firstTime = false)
        val firstTime = record(labId, uid, LearnerEvent.COMPLETE)
        followUps.communityLabCompleted(labId, version, stars, firstTime)
        CommunityCompletion(labId, firstTime)
    }

    /**
     * Records [event] for [uid] on [labId] and says whether anything changed. A commit refused
     * because the record changed meanwhile (the same learner on two devices) is decided again from
     * a fresh read, once.
     */
    private suspend fun record(labId: String, uid: String, event: LearnerEvent): Boolean {
        val path = CommunityPaths.learner(labId, uid)
        var tries = 0
        while (true) {
            val writes = learnerWrites(labId, uid, firestore.get<LearnerDocument>(path), event)
            if (writes.isEmpty()) return false
            try {
                firestore.commit(writes)
                return true
            } catch (failure: FirestoreException) {
                tries++
                if (failure.problem != FirestoreProblem.CONFLICT || tries == RECORD_TRIES)
                    throw failure
            }
        }
    }

    override suspend fun save(labId: String): Result<Unit> = networkResult {
        val uid = signedIn()
        val path = CommunityPaths.saved(uid, labId)
        toggle(path, labId, LabStatsDocument.SAVES, on = true) {
            DocumentWrite.set(
                path,
                SavedDocument(labId),
                transforms = listOf(FieldTransform.ServerTime(SavedDocument::savedAt.name)),
                precondition = Precondition.Exists(false),
            )
        }
    }

    override suspend fun removeSave(labId: String): Result<Unit> = networkResult {
        val path = CommunityPaths.saved(signedIn(), labId)
        toggle(path, labId, LabStatsDocument.SAVES, on = false) {
            DocumentWrite.delete(path, Precondition.Exists(true))
        }
    }

    override suspend fun like(labId: String): Result<Unit> = networkResult {
        val uid = signedIn()
        val path = CommunityPaths.like(labId, uid)
        toggle(path, labId, LabStatsDocument.LIKES, on = true) {
            DocumentWrite.set(
                path,
                LikeDocument(uid),
                transforms = listOf(FieldTransform.ServerTime(LikeDocument::createdAt.name)),
                precondition = Precondition.Exists(false),
            )
        }
    }

    override suspend fun unlike(labId: String): Result<Unit> = networkResult {
        val path = CommunityPaths.like(labId, signedIn())
        toggle(path, labId, LabStatsDocument.LIKES, on = false) {
            DocumentWrite.delete(path, Precondition.Exists(true))
        }
    }

    /**
     * Makes the record at [path] exist ([on]) or not, with [counter] moving by one in the same
     * commit. Already as asked: nothing is written. A precondition refused because another device
     * did the same meanwhile means it is done.
     */
    private suspend fun toggle(
        path: String,
        labId: String,
        counter: String,
        on: Boolean,
        write: () -> DocumentWrite,
    ) {
        if ((firestore.get<PresenceDocument>(path) != null) == on) return
        try {
            firestore.commit(write(), counterWrite(labId, listOf(counter to if (on) 1L else -1L)))
        } catch (failure: FirestoreException) {
            val doneElsewhere =
                failure.problem == FirestoreProblem.CONFLICT &&
                    (firestore.get<PresenceDocument>(path) != null) == on
            if (!doneElsewhere) throw failure
        }
    }

    override suspend fun savedLabs(after: PageCursor?): Result<ItemPage<SavedCommunityLab>> =
        networkResult {
            val page = firestore.query<SavedDocument>(LibraryQueries.saved(signedIn()), after)
            val entries = coroutineScope {
                page.items
                    .map { saved ->
                        async {
                            SavedCommunityLab(
                                labId = saved.id,
                                savedAt = saved.data.savedAt,
                                lab = openableLab(saved.id)?.data?.toCard(saved.id),
                            )
                        }
                    }
                    .awaitAll()
            }
            ItemPage(entries, page.next)
        }

    override suspend fun creatorSummary(authorId: String): Result<CreatorSummary> = networkResult {
        val query = LibraryQueries.creatorLabs(authorId, CommunityLimits.CREATOR_LABS_COUNTED)
        val labs = firestore.query<CommunityLabDocument>(query).items
        val totals = CreatorTotals.of(labs.map { it.data.stats.toStats() })
        CreatorSummary(totals, CreatorAchievement.earnedBy(totals))
    }

    private fun signedIn(): String =
        auth.account?.uid ?: throw CommunityException(CommunityProblem.SIGN_IN_FIRST)

    /** The lab, when this learner may open it; [CommunityProblem.UNAVAILABLE] otherwise. */
    private suspend fun readableLab(labId: String): FirestoreDocument<CommunityLabDocument> =
        openableLab(labId) ?: throw CommunityException(CommunityProblem.UNAVAILABLE)

    /**
     * The lab, or null when this learner can't open it: no such lab, or the rules refuse it
     * (private, withdrawn, restricted). A link's id that can't be a lab id is never sent.
     */
    private suspend fun openableLab(labId: String): FirestoreDocument<CommunityLabDocument>? {
        if (!isLabId(labId)) return null
        val lab =
            try {
                firestore.get<CommunityLabDocument>(CommunityPaths.lab(labId))
            } catch (refused: FirestoreException) {
                if (refused.problem == FirestoreProblem.PERMISSION_DENIED) null else throw refused
            }
        return lab?.takeUnless { it.data.status.locked && it.data.authorId != auth.account?.uid }
    }

    private companion object {
        /** A learner record raced by another device is read and decided again once. */
        const val RECORD_TRIES = 2
    }
}
