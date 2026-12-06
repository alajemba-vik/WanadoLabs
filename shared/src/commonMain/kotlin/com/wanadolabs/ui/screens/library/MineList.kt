package com.wanadolabs.ui.screens.library

import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.Publication
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.community.PublishingRepository
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.utils.Sha256

/** The Library's tabs. */
enum class LibraryTab {
    /** Labs other learners shared (the community). */
    EXPLORE,

    /** Every lab the learner made, shared or not. */
    MINE,

    /** Labs the learner saved from Explore. */
    SAVED,
}

/**
 * Where one of the learner's labs stands. Sharing doesn't make a second lab: a published lab is the
 * same lab, open to others, so Mine shows each lab once with its status.
 */
enum class MineStatus {
    /** Only the learner can open it. */
    DRAFT,

    /** Anyone with its link can open it; it isn't listed in Explore. */
    LINK_ONLY,

    /** Waiting for a moderator before it is listed in Explore. */
    IN_REVIEW,

    /** Listed in Explore. */
    PUBLISHED,

    /** A moderator didn't approve it. */
    NOT_APPROVED,

    /** The learner took it out of Explore. */
    WITHDRAWN,

    /** Taken down by a moderator; only the learner opens it. */
    UNAVAILABLE;

    companion object {
        /** The status a [publication] gives its lab. */
        fun of(publication: Publication): MineStatus =
            when (publication.status) {
                PublicationStatus.DRAFT ->
                    if (publication.visibility == LabVisibility.UNLISTED) LINK_ONLY else DRAFT
                PublicationStatus.PENDING_VALIDATION,
                PublicationStatus.PENDING_MODERATION -> IN_REVIEW
                PublicationStatus.PUBLISHED ->
                    if (publication.visibility == LabVisibility.UNLISTED) LINK_ONLY else PUBLISHED
                PublicationStatus.REJECTED -> NOT_APPROVED
                PublicationStatus.WITHDRAWN -> WITHDRAWN
                PublicationStatus.RESTRICTED -> UNAVAILABLE
            }
    }
}

/**
 * One of the learner's labs in Mine: the private [lab] (null when it was deleted but its shared
 * copy remains) and its [publication] (null when it was never shared). [olderVersionShared] is true
 * when others open an older version than the one saved now.
 */
data class MineEntry(
    val lab: UserLab?,
    val publication: Publication?,
    val status: MineStatus,
    val olderVersionShared: Boolean,
) {
    val id: String
        get() = lab?.id ?: publication?.id.orEmpty()
}

/**
 * Mine: each of [labs] once, newest first, with its publication's status; then the publications
 * whose private lab is gone. [checksum] hashes a lab file the way publications record it.
 */
fun mineEntries(
    labs: List<UserLab>,
    publications: List<Publication>,
    checksum: (String) -> String = ::labChecksum,
): List<MineEntry> {
    val bySource = publications.associateBy { it.sourceLabId }
    val own =
        labs
            .sortedByDescending { it.updatedAt }
            .map { lab ->
                val shared = bySource[lab.id]
                MineEntry(
                    lab,
                    shared,
                    shared?.let(MineStatus::of) ?: MineStatus.DRAFT,
                    olderVersionShared =
                        shared != null && shared.linkWorks && checksum(lab.json) != shared.checksum,
                )
            }
    val labIds = labs.map { it.id }.toSet()
    val orphans =
        publications
            .filter { it.sourceLabId !in labIds }
            .map { MineEntry(null, it, MineStatus.of(it), olderVersionShared = false) }
    return own + orphans
}

/**
 * Everything the learner shared, read a page at a time up to [maxPages] (far more than anyone
 * shares), for Mine and Lab Studio's My labs.
 */
suspend fun PublishingRepository.allMyPublications(
    maxPages: Int = MAX_PUBLICATION_PAGES
): Result<List<Publication>> {
    val all = mutableListOf<Publication>()
    var cursor: PageCursor? = null
    var pages = 0
    do {
        val page =
            myPublications(cursor).getOrElse {
                return Result.failure(it)
            }
        all += page.items
        cursor = page.next
        pages += 1
    } while (cursor != null && pages < maxPages)
    return Result.success(all.distinctBy { it.id })
}

private const val MAX_PUBLICATION_PAGES = 10

/** SHA-256 of a lab file, as a publication's checksum records it. */
fun labChecksum(json: String): String = Sha256.hex(json.encodeToByteArray())
