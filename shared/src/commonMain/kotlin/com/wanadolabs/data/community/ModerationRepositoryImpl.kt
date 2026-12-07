package com.wanadolabs.data.community

import com.wanadolabs.data.activity.ActivityNotice
import com.wanadolabs.data.identity.IdentityPaths
import com.wanadolabs.data.identity.ProfileDocument
import com.wanadolabs.data.progression.RewardLedger
import com.wanadolabs.data.remote.firestore.DocumentIds
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.FirestoreClient
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.SetMode
import com.wanadolabs.data.remote.networkResult
import com.wanadolabs.data.repository.AuthRepository
import com.wanadolabs.data.social.FollowUps
import kotlinx.serialization.Serializable

/** [ModerationRepository] on Cloud Firestore; the rules check every decision again. */
class ModerationRepositoryImpl(
    private val auth: AuthRepository,
    private val firestore: FirestoreClient,
    private val followUps: FollowUps,
) : ModerationRepository {
    override suspend fun isModerator(): Result<Boolean> = networkResult {
        val uid = auth.account?.uid ?: return@networkResult false
        firestore.get<PresenceDocument>(CommunityPaths.admin(uid)) != null
    }

    override suspend fun queue(after: PageCursor?): Result<ItemPage<Publication>> = networkResult {
        signedIn()
        val page = firestore.query<CommunityLabDocument>(LibraryQueries.moderationQueue(), after)
        ItemPage(page.items.map { it.data.toPublication(it.id) }, page.next)
    }

    override suspend fun versionToReview(labId: String): Result<CommunityLabVersion> =
        networkResult {
            val number = waiting(labId).version
            readVersion(firestore, labId, number)
        }

    override suspend fun approve(labId: String): Result<Unit> = networkResult {
        approveWaiting(labId, reward = true)
    }

    override suspend fun approveOwn(labId: String): Result<Unit> = networkResult {
        approveWaiting(labId, reward = false)
    }

    private suspend fun approveWaiting(labId: String, reward: Boolean) {
        val lab = waiting(labId)
        val version =
            firestore.get<VersionDocument>(CommunityPaths.version(labId, lab.version))?.data
                ?: throw CommunityException(CommunityProblem.UNAVAILABLE)
        val entryId = DocumentIds.newDocumentId()
        val update =
            ApprovalUpdate(
                listing = version.listing,
                status = PublicationStatus.PUBLISHED,
                visibility = LabVisibility.PUBLIC,
                approvedVersion = lab.version,
                moderation = LabModerationDocument(entryId, ModerationOutcome.APPROVED),
            )
        // The first approval sets publishedAt; later ones keep it, so "recent" means first shown.
        val times =
            listOfNotNull(UPDATED_AT, MODERATED_AT, PUBLISHED_AT.takeIf { lab.publishedAt == null })
        firestore.commit(
            listOf(
                entryWrite(entryId, labId, lab.version, ModerationOutcome.APPROVED, reason = null),
                DocumentWrite.set(
                    CommunityPaths.lab(labId),
                    update,
                    SetMode.MERGE,
                    times.map(FieldTransform::ServerTime),
                ),
            ) + if (reward) contribution(lab, labId) else emptyList()
        )
        val notice = ActivityNotice.publicationApproved(lab.authorId, labId, lab.version)
        followUps.notify(listOf(notice))
    }

    /**
     * The author's reward for their lab's first approval, paid in the approving commit, where the
     * rules see it published: none for a lab approved before, or an author without a profile to
     * hold the XP.
     */
    private suspend fun contribution(
        lab: CommunityLabDocument,
        labId: String,
    ): List<DocumentWrite> {
        if (lab.approvedVersion != null) return emptyList()
        firestore.get<ProfileDocument>(IdentityPaths.profile(lab.authorId)) ?: return emptyList()
        return RewardLedger.contributionWrites(lab.authorId, labId)
    }

    override suspend fun reject(labId: String, reason: ModerationReason): Result<Unit> =
        networkResult {
            val lab = waiting(labId)
            // A lab in the library stays there with the version moderators approved before.
            val status =
                if (lab.approvedVersion != null) PublicationStatus.PUBLISHED
                else PublicationStatus.REJECTED
            decide(labId, lab.version, ModerationOutcome.REJECTED, reason, status, lab.visibility)
            val notice = ActivityNotice.publicationRejected(lab.authorId, labId, lab.version)
            followUps.notify(listOf(notice))
        }

    override suspend fun restrict(labId: String, reason: ModerationReason): Result<Unit> =
        networkResult {
            signedIn()
            val lab =
                firestore.get<CommunityLabDocument>(CommunityPaths.lab(labId))?.data
                    ?: throw CommunityException(CommunityProblem.UNAVAILABLE)
            decide(
                labId,
                lab.version,
                ModerationOutcome.RESTRICTED,
                reason,
                PublicationStatus.RESTRICTED,
                LabVisibility.PRIVATE,
            )
        }

    /** Logs a rejection or restriction of [labId] at [version] and moves the lab to match. */
    private suspend fun decide(
        labId: String,
        version: Int,
        outcome: ModerationOutcome,
        reason: ModerationReason,
        status: PublicationStatus,
        visibility: LabVisibility,
    ) {
        val entryId = DocumentIds.newDocumentId()
        firestore.commit(
            entryWrite(entryId, labId, version, outcome, reason),
            DocumentWrite.set(
                CommunityPaths.lab(labId),
                DecisionUpdate(status, visibility, LabModerationDocument(entryId, outcome, reason)),
                SetMode.MERGE,
                listOf(UPDATED_AT, MODERATED_AT).map(FieldTransform::ServerTime),
            ),
        )
    }

    private fun entryWrite(
        entryId: String,
        labId: String,
        version: Int,
        outcome: ModerationOutcome,
        reason: ModerationReason?,
    ) =
        DocumentWrite.set(
            CommunityPaths.moderation(entryId),
            ModerationEntryDocument(labId, version, signedIn(), outcome, reason),
            transforms = listOf(FieldTransform.ServerTime(ModerationEntryDocument::at.name)),
            precondition = Precondition.Exists(false),
        )

    /** [labId] as read now, which must be waiting for a decision. */
    private suspend fun waiting(labId: String): CommunityLabDocument {
        signedIn()
        val lab =
            firestore.get<CommunityLabDocument>(CommunityPaths.lab(labId))?.data
                ?: throw CommunityException(CommunityProblem.UNAVAILABLE)
        if (lab.status != PublicationStatus.PENDING_MODERATION)
            throw CommunityException(CommunityProblem.ALREADY_REVIEWED)
        return lab
    }

    private fun signedIn(): String =
        auth.account?.uid ?: throw CommunityException(CommunityProblem.SIGN_IN_FIRST)

    private companion object {
        val UPDATED_AT = CommunityLabDocument::updatedAt.name
        val PUBLISHED_AT = CommunityLabDocument::publishedAt.name
        val MODERATED_AT = CommunityLabDocument::moderatedAt.name
    }
}

/** The fields an approval changes on a lab (merged; counters untouched). */
@Serializable
private data class ApprovalUpdate(
    val listing: ListingDocument,
    val status: PublicationStatus,
    val visibility: LabVisibility,
    val approvedVersion: Int,
    val moderation: LabModerationDocument,
)

/** The fields a rejection or restriction changes on a lab (merged). */
@Serializable
private data class DecisionUpdate(
    val status: PublicationStatus,
    val visibility: LabVisibility,
    val moderation: LabModerationDocument,
)
