package com.wanadolabs.data.community

import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.remote.firestore.DocumentIds
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.FirestoreDocument
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.RateLimits
import com.wanadolabs.data.remote.firestore.RateWindow
import com.wanadolabs.data.remote.firestore.SetMode
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.repository.UserLabsRepository
import com.wanadolabs.utils.Sha256
import kotlin.time.Clock
import kotlinx.serialization.Serializable

/**
 * [PublishingRepository] on Cloud Firestore. Every new version is one commit: the version (which
 * can never change afterwards), the lab moved to it, and the author's daily count of versions; a
 * lab's first version also links the private lab to it. How each state may change is decided in
 * [PublicationPlan] and checked again by the rules.
 */
class PublishingRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val userLabs: UserLabsRepository,
    private val clock: Clock = Clock.System,
) : PublishingRepository {
    override suspend fun publicationOf(lab: UserLab): Result<Publication?> = networkResult {
        signedIn()
        lab.communityLabId
            ?.let { firestore.get<CommunityLabDocument>(CommunityPaths.lab(it)) }
            ?.takeUnless { it.data.status == PublicationStatus.WITHDRAWN }
            ?.let { it.data.toPublication(it.id) }
    }

    override suspend fun myPublications(after: PageCursor?): Result<ItemPage<Publication>> =
        networkResult {
            val page =
                firestore.query<CommunityLabDocument>(
                    LibraryQueries.authorLabs(signedIn()),
                    after,
                )
            ItemPage(page.items.map { it.data.toPublication(it.id) }, page.next)
        }

    override suspend fun shareByLink(lab: ValidatedLab, listing: LabListing) =
        publish(lab, listing, PublicationGoal.LINK)

    override suspend fun submitToLibrary(lab: ValidatedLab, listing: LabListing) =
        publish(lab, listing, PublicationGoal.LIBRARY)

    override suspend fun update(lab: ValidatedLab, listing: LabListing) =
        publish(lab, listing, PublicationGoal.KEEP)

    override suspend fun stopLinkSharing(id: String): Result<Publication> = networkResult {
        changeState(id) { PublicationPlan.stopSharing(it) }
    }

    override suspend fun withdraw(id: String): Result<Publication> = networkResult {
        changeState(id) { PublicationPlan.withdraw(it) }
    }

    private suspend fun publish(
        validated: ValidatedLab,
        listing: LabListing,
        goal: PublicationGoal,
    ): Result<Publication> = networkResult {
        val uid = signedIn()
        listing.invalidPart()?.let {
            throw CommunityException(CommunityProblem.LISTING_INVALID, part = it)
        }
        val source = validated.lab
        val content =
            VersionContent(
                ListingDocument.of(listing, validated.stepCount),
                source.json,
                Sha256.hex(source.json.encodeToByteArray()),
                validated.solutionRuns,
            )
        val current =
            source.communityLabId
                ?.let { firestore.get<CommunityLabDocument>(CommunityPaths.lab(it)) }
                ?.takeUnless { it.data.status == PublicationStatus.WITHDRAWN }
        if (current == null) create(uid, source, content, goal)
        else change(uid, current, content, goal)
    }

    /** Shares [source] for the first time: version 1, linked from the private lab. */
    private suspend fun create(
        uid: String,
        source: UserLab,
        content: VersionContent,
        goal: PublicationGoal,
    ): Publication {
        val (status, visibility) = PublicationPlan.first(goal)
        val labId = DocumentIds.newDocumentId()
        val lab =
            NewLabDocument(
                authorId = uid,
                sourceLabId = source.id,
                listing = content.listing,
                version = 1,
                checksum = content.checksum,
                status = status,
                visibility = visibility,
            )
        firestore.commit(
            DocumentWrite.set(
                CommunityPaths.privateLab(uid, source.id),
                PublicationLink(labId),
                SetMode.MERGE,
                precondition = Precondition.Exists(true),
            ),
            DocumentWrite.set(
                CommunityPaths.lab(labId),
                lab,
                transforms = serverTimes(CREATED_AT, UPDATED_AT),
                precondition = Precondition.Exists(false),
            ),
            versionWrite(labId, 1, content),
            countVersion(uid),
        )
        userLabs.linkPublication(source.id, labId)
        return reread(labId)
    }

    /** Moves an existing publication as [goal] asks: a new version, a new state, or nothing. */
    private suspend fun change(
        uid: String,
        current: FirestoreDocument<CommunityLabDocument>,
        content: VersionContent,
        goal: PublicationGoal,
    ): Publication {
        val lab = current.data
        val plan = PublicationPlan.next(lab, content.changes(lab), goal)
        val labPath = CommunityPaths.lab(current.id)
        when {
            plan.newVersion -> {
                val number = lab.version + 1
                // A lab in the library keeps its approved listing until moderators approve this.
                val shown = if (lab.approvedVersion != null) lab.listing else content.listing
                val update =
                    LabVersionUpdate(shown, number, content.checksum, plan.status, plan.visibility)
                firestore.commit(
                    versionWrite(current.id, number, content),
                    DocumentWrite.set(
                        labPath,
                        update,
                        SetMode.MERGE,
                        serverTimes(UPDATED_AT),
                    ),
                    countVersion(uid),
                )
            }
            plan.status != lab.status || plan.visibility != lab.visibility ->
                firestore.commit(stateWrite(labPath, plan.status, plan.visibility))
            else -> return lab.toPublication(current.id)
        }
        return reread(current.id)
    }

    private suspend fun changeState(
        id: String,
        decide: (CommunityLabDocument) -> PublicationPlan,
    ): Publication {
        signedIn()
        val current =
            firestore.get<CommunityLabDocument>(CommunityPaths.lab(id))
                ?: throw CommunityException(CommunityProblem.UNAVAILABLE)
        val plan = decide(current.data)
        if (plan.status == current.data.status && plan.visibility == current.data.visibility)
            return current.data.toPublication(id)
        firestore.commit(stateWrite(CommunityPaths.lab(id), plan.status, plan.visibility))
        return reread(id)
    }

    private fun stateWrite(path: String, status: PublicationStatus, visibility: LabVisibility) =
        DocumentWrite.set(
            path,
            LabStateUpdate(status, visibility),
            SetMode.MERGE,
            serverTimes(UPDATED_AT),
        )

    private fun versionWrite(labId: String, number: Int, content: VersionContent) =
        DocumentWrite.set(
            CommunityPaths.version(labId, number),
            VersionDocument(
                listing = content.listing,
                spec = content.spec,
                checksum = content.checksum,
                solutionRuns = content.solutionRuns,
            ),
            transforms = serverTimes(VersionDocument::createdAt.name),
            precondition = Precondition.Exists(false),
        )

    /**
     * The author's count of new versions, which the rules require in the same commit. A spent
     * window is refused here with a reason rather than by the rules with a bare refusal.
     */
    private suspend fun countVersion(uid: String): DocumentWrite {
        val action = CommunityLimits.VERSION_ACTION
        val window = firestore.get<RateWindow>(RateLimits.path(uid, action))
        val now = clock.now()
        if (RateLimits.isSpent(window, now, CommunityLimits.VERSIONS_PER_DAY))
            throw CommunityException(CommunityProblem.TOO_MANY_VERSIONS)
        return RateLimits.countOne(uid, action, window, now)
    }

    private suspend fun reread(id: String): Publication {
        val lab =
            firestore.get<CommunityLabDocument>(CommunityPaths.lab(id))
                ?: throw CommunityException(CommunityProblem.UNAVAILABLE)
        return lab.data.toPublication(id)
    }

    private fun signedIn(): String =
        auth.account?.uid ?: throw CommunityException(CommunityProblem.SIGN_IN_FIRST)

    private companion object {
        val CREATED_AT = CommunityLabDocument::createdAt.name
        val UPDATED_AT = CommunityLabDocument::updatedAt.name

        fun serverTimes(vararg fields: String) = fields.map(FieldTransform::ServerTime)
    }
}

/** A version about to be written: its listing, lab file, checksum and the checker's report. */
private class VersionContent(
    val listing: ListingDocument,
    val spec: String,
    val checksum: String,
    val solutionRuns: Int,
) {
    /** Whether this differs from what [lab] has: a new lab file, or a new listing. */
    fun changes(lab: CommunityLabDocument): Boolean =
        checksum != lab.checksum || listing != lab.listing
}

/** The link a shared private lab keeps to its community lab (merged into users/{uid}/labs). */
@Serializable private data class PublicationLink(val communityLabId: String)
