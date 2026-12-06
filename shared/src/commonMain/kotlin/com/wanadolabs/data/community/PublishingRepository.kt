package com.wanadolabs.data.community

import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor

/**
 * Sharing and publishing Lab Studio labs (docs/SOCIAL_BACKEND.md, section 7, "Lab Studio
 * integration"). A private lab (UserLabsRepository) stays its author's working copy; sharing it
 * makes a community lab whose versions are immutable copies of the lab file, so a learner, a saved
 * entry or a challenge always plays exactly the version it got. There is no second lab format: a
 * version's lab file is the private lab's file, byte for byte.
 *
 * Sharing and publishing are separate: [shareByLink] makes the lab open to anyone with its link
 * (`/lab/{id}`) at once; [submitToLibrary] asks moderators to put it in the public library, and
 * nothing is public until one approves it. Every operation needs a [ValidatedLab], so only a lab
 * that passed Lab Studio's checker just now becomes a version.
 *
 * Failures: [CommunityException] (listing, state, daily version limit),
 * [com.wanadolabs.data.remote.firestore.FirestoreException],
 * [com.wanadolabs.data.remote.NetworkException].
 */
interface PublishingRepository {
    /**
     * The community lab [lab] was shared as, or null when it never was (or only as a lab its author
     * withdrew). Journey: Lab Studio shows the open lab's publication status.
     */
    suspend fun publicationOf(lab: UserLab): Result<Publication?>

    /**
     * One page of everything the author shared, in any state, most recently changed first. Journey:
     * My library, Published.
     */
    suspend fun myPublications(after: PageCursor? = null): Result<ItemPage<Publication>>

    /**
     * Opens [lab] to anyone with its link: shares it for the first time (version 1), or writes a
     * new version when the lab or its [listing] changed since. A lab already in the library keeps
     * its public link. Journey: Lab Studio, Share by link.
     */
    suspend fun shareByLink(lab: ValidatedLab, listing: LabListing): Result<Publication>

    /**
     * Sends [lab] to moderators for the public library, writing a new version first when it
     * changed. It stays as shared as it was (private or by link) until approved. Journey: Lab
     * Studio, Submit for publication.
     */
    suspend fun submitToLibrary(lab: ValidatedLab, listing: LabListing): Result<Publication>

    /**
     * Writes [lab] as a new version of its publication, shared as it was. A lab in the library goes
     * back to moderators and keeps showing its approved version until they approve this one. Fails
     * with [CommunityProblem.UNAVAILABLE] when it was never shared. Journey: Lab Studio, Update.
     */
    suspend fun update(lab: ValidatedLab, listing: LabListing): Result<Publication>

    /**
     * Turns publication [id]'s link off: back to its author only. A lab in the library is withdrawn
     * instead ([CommunityProblem.IN_LIBRARY]). Journey: Lab Studio, Stop sharing.
     */
    suspend fun stopLinkSharing(id: String): Result<Publication>

    /**
     * Withdraws publication [id] for good: nobody else opens it again, even where saved or pinned
     * by a challenge. The private lab stays; sharing it again makes a new link. Journey: Lab
     * Studio, Withdraw.
     */
    suspend fun withdraw(id: String): Result<Publication>
}
