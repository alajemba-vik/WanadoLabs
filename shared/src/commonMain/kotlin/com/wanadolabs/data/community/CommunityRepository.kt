package com.wanadolabs.data.community

import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor

/**
 * The community library as a learner uses it: finding labs, reading about them, playing them,
 * keeping them in their library and liking them (docs/SOCIAL_BACKEND.md, section 7). Authors share
 * and publish through [PublishingRepository]; moderators decide through [ModerationRepository].
 *
 * Every operation returns a [Result]. Failures are a [CommunityException] when the library knows
 * why, a [com.wanadolabs.data.remote.firestore.FirestoreException] when Firestore refused, a
 * [com.wanadolabs.data.remote.NetworkException] offline. The security rules decide what each
 * learner may read or write; nothing here is enforced by hiding things on screen.
 *
 * Reporting a lab is area E's (SafetyRepository, a report of kind `lab`); restricting one is
 * [ModerationRepository.restrict].
 */
interface CommunityRepository {
    /**
     * One page of [shelf], continuing after [after]. Cards only: descriptions and lab files are
     * read when a lab is opened. Library journeys: browse, Electronics, PC Hardware, popular,
     * search, a creator's labs.
     */
    suspend fun discover(
        shelf: LibraryShelf,
        after: PageCursor? = null,
    ): Result<ItemPage<CommunityLabCard>>

    /**
     * A lab's detail page, with the signed-in learner's saved, liked and played state and what they
     * may do with it. Fails with [CommunityProblem.UNAVAILABLE] when the lab can't be opened
     * (withdrawn, restricted, private or no such lab). Library journey: open a lab, also from an
     * unlisted link (`/lab/{id}`), signed out too.
     */
    suspend fun detail(labId: String): Result<CommunityLabDetail>

    /**
     * Counts the signed-in learner's first visit to [detail]'s lab (its `opens`). Does nothing for
     * a learner who opened it before, its author, or a signed-out visitor.
     */
    suspend fun recordOpen(detail: CommunityLabDetail): Result<Unit>

    /**
     * Downloads the version of [labId] the learner plays (the author: the latest; others: the
     * served one), checks its checksum and engine version, and counts the start. The lab file is
     * read here and nowhere earlier. Journey: Start on a lab's detail page.
     */
    suspend fun start(labId: String): Result<CommunityLabVersion>

    /** Reads the immutable version pinned to a friendly challenge, without a new library start. */
    suspend fun pinnedVersion(labId: String, version: Int): Result<CommunityLabVersion>

    /**
     * Records that the signed-in learner completed [labId], playing its [version] for [stars], and
     * says whether it was their first completion (only that one counts in `completers`, and only
     * that one earns XP). The learner's stars, streak and XP follow in their own commits. Nothing
     * is counted for the lab's author. Journey: finishing a community lab on the bench.
     */
    suspend fun recordCompletion(
        labId: String,
        version: Int,
        stars: Int,
    ): Result<CommunityCompletion>

    /** Keeps [labId] in the learner's library. Saving a lab already saved succeeds unchanged. */
    suspend fun save(labId: String): Result<Unit>

    /**
     * Takes [labId] out of the learner's library. The lab itself is never touched; removing one
     * that isn't saved succeeds.
     */
    suspend fun removeSave(labId: String): Result<Unit>

    /** Likes [labId]: once per learner, no XP. Liking it again succeeds unchanged. */
    suspend fun like(labId: String): Result<Unit>

    /** Takes the learner's like back; succeeds when there was none. */
    suspend fun unlike(labId: String): Result<Unit>

    /**
     * One page of the labs the learner saved, newest first. A lab that can't be opened any more
     * comes back with no card, so the library can say so and offer to remove it. Journey: My
     * library, Saved.
     */
    suspend fun savedLabs(after: PageCursor? = null): Result<ItemPage<SavedCommunityLab>>

    /**
     * What [authorId]'s public labs add up to, and the creator achievements they earned. Journey: a
     * creator's profile, and the learner's own.
     */
    suspend fun creatorSummary(authorId: String): Result<CreatorSummary>
}

/**
 * A completion recorded by [CommunityRepository.recordCompletion]: [firstTime] when this was the
 * learner's first completion of the lab (and they are not its author).
 */
data class CommunityCompletion(val labId: String, val firstTime: Boolean)
