package com.wanadolabs.data.community

import com.wanadolabs.data.model.UserLab
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What a moderator decided about a lab. */
@Serializable
enum class ModerationOutcome {
    @SerialName("approved") APPROVED,
    @SerialName("rejected") REJECTED,
    /** Taken down: nobody but its author opens it again. */
    @SerialName("restricted") RESTRICTED,
}

/** Why a moderator rejected or restricted a lab. Stored as a code; the app words it. */
@Serializable
enum class ModerationReason {
    @SerialName("inappropriate") INAPPROPRIATE,
    @SerialName("harassment") HARASSMENT,
    @SerialName("personal_info") PERSONAL_INFO,
    @SerialName("promotion") PROMOTION,
    @SerialName("harmful") HARMFUL,
    @SerialName("misleading_science") MISLEADING_SCIENCE,
    /** The lab doesn't work as a lab, whatever the checker found. */
    @SerialName("broken") BROKEN,
}

/** The last moderation decision on a lab; [reason] is null for an approval. */
data class ModerationNote(
    val outcome: ModerationOutcome,
    val reason: ModerationReason?,
    val at: Instant?,
)

/**
 * A Lab Studio lab as its author sees it once shared: the community lab made from the private lab
 * [sourceLabId]. [version] is the latest version written; [approvedVersion] the one moderators
 * approved for the library (null until then). [listing] is what others see: for a lab in the
 * library it stays the approved version's until moderators approve a newer one.
 */
data class Publication(
    val id: String,
    val authorId: String,
    val sourceLabId: String,
    val listing: LabListing,
    val stepCount: Int,
    val version: Int,
    val approvedVersion: Int?,
    /** SHA-256 of version [version]'s lab file, to tell whether the private lab changed since. */
    val checksum: String,
    val status: PublicationStatus,
    val visibility: LabVisibility,
    val moderation: ModerationNote?,
    val stats: LabStats,
    val updatedAt: Instant?,
    val publishedAt: Instant?,
) {
    /** Its link opens it for others: shared by link or in the library, and not taken down. */
    val linkWorks: Boolean
        get() = visibility != LabVisibility.PRIVATE && !status.locked
}

/**
 * A private lab that passed Lab Studio's checker just now, ready to become a version: its file
 * read, every part and step was valid, and the lab's own solution was replayed to the end for each
 * of its [solutionRuns] starting variants. This is structural validation only. It shows the lab
 * works as a lab; it is not a scientific review, and nothing in the app may call such a lab
 * verified. Moderation by a person is the check before the library.
 */
class ValidatedLab(val lab: UserLab, val stepCount: Int, val solutionRuns: Int) {
    init {
        require(solutionRuns >= 1) { "A validated lab replayed its solution at least once" }
    }
}
