package com.wanadolabs.data.community

import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.fields.electronics.ElectronicsField
import com.wanadolabs.fields.hardware.HardwareField
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Who may open a community lab. Kept apart from [PublicationStatus]: a lab can be shared by link
 * while it waits for moderation, and the security rules decide every read from these two.
 */
@Serializable
enum class LabVisibility {
    /** Its author (and moderators) only. Every lab starts here. */
    @SerialName("private") PRIVATE,
    /** Anyone holding its link; never listed or searchable. */
    @SerialName("unlisted") UNLISTED,
    /** In the community library. Only a moderator's approval makes a lab public. */
    @SerialName("public") PUBLIC,
}

/** Where a community lab is on its way to the library. */
@Serializable
enum class PublicationStatus {
    /** Shared privately or by link; not sent to the library. */
    @SerialName("draft") DRAFT,
    /**
     * Lab Studio's checker is running on the lab before it is sent. Never stored: the rules only
     * accept a version together with the checker's report, so this is the moment in between.
     */
    @SerialName("pending_validation") PENDING_VALIDATION,
    /**
     * Sent to the library, waiting for a moderator. A published lab keeps showing its approved
     * version meanwhile.
     */
    @SerialName("pending_moderation") PENDING_MODERATION,
    @SerialName("published") PUBLISHED,
    /** A moderator turned it down for the library; link sharing may go on. */
    @SerialName("rejected") REJECTED,
    /** Its author took it down. Final: sharing the lab again makes a new community lab. */
    @SerialName("withdrawn") WITHDRAWN,
    /** A moderator took it down. Final, and the lab can't be shared again. */
    @SerialName("restricted") RESTRICTED;

    /**
     * Nobody but its author opens it any more, even where it was saved or a challenge pinned it.
     */
    val locked: Boolean
        get() = this == WITHDRAWN || this == RESTRICTED
}

/** The two workshops a community lab can belong to, by their field ids. */
@Serializable
enum class CommunityWorkshop(val fieldId: String) {
    @SerialName(ElectronicsField.ID) ELECTRONICS(ElectronicsField.ID),
    @SerialName(HardwareField.ID) HARDWARE(HardwareField.ID);

    companion object {
        /** The workshop of a lab of field [fieldId], or null for a field with no community. */
        fun of(fieldId: String): CommunityWorkshop? = entries.firstOrNull { it.fieldId == fieldId }
    }
}

/**
 * The approved pictures a community lab's card may use. Cards never show uploaded pictures, so a
 * public card can't carry anything a moderator hasn't seen. Ids match the bundled illustrations.
 */
@Serializable
enum class LabArtwork {
    @SerialName("circuit") CIRCUIT,
    @SerialName("meter") METER,
    @SerialName("computer") COMPUTER;

    companion object {
        /** The picture a lab of [workshop] gets until its author picks another. */
        fun defaultFor(workshop: CommunityWorkshop): LabArtwork =
            when (workshop) {
                CommunityWorkshop.ELECTRONICS -> CIRCUIT
                CommunityWorkshop.HARDWARE -> COMPUTER
            }
    }
}

/**
 * What an author writes about their lab for others: the card ([title], [summary], [artwork]) and
 * the detail page ([description], [objectives]). [difficulty] (1 to
 * [CommunityLimits.DIFFICULTY_MAX]) and [estimatedTime] stay null unless the author gave them; the
 * app never guesses them.
 */
data class LabListing(
    val title: String,
    val summary: String,
    val workshop: CommunityWorkshop,
    val artwork: LabArtwork = LabArtwork.defaultFor(workshop),
    val description: String? = null,
    val objectives: List<String> = emptyList(),
    val difficulty: Int? = null,
    val estimatedTime: Duration? = null,
)

/** The counters on a community lab. Each counts learners other than its author, once each. */
data class LabStats(
    /** Learners who like it; one like per learner, removable. */
    val likes: Int,
    /** Learners who keep it in their library. */
    val saves: Int,
    /** Learners who opened its detail page at least once. Repeat visits never count again. */
    val opens: Int,
    /** Times it was started, repeats included: every try by every learner. */
    val starts: Int,
    /** Unique learners who started it at least once: the learners it reached. */
    val learners: Int,
    /** Unique learners who completed it at least once; repeats never count again. */
    val completers: Int,
)

/** A community lab as a list shows it: no description, no lab file. */
data class CommunityLabCard(
    val id: String,
    /** The author's learner id; their public name comes from their profile. */
    val authorId: String,
    val title: String,
    val summary: String,
    val workshop: CommunityWorkshop,
    val artwork: LabArtwork,
    val difficulty: Int?,
    val estimatedTime: Duration?,
    val stepCount: Int,
    val stats: LabStats,
    /** When moderators first approved it; null for a lab that was never public. */
    val publishedAt: Instant?,
)

/** How far the signed-in learner got with a community lab. */
enum class LearnerProgress {
    NONE,
    OPENED,
    STARTED,
    COMPLETED,
}

/** What the signed-in learner may do with a community lab. */
enum class LabPermission {
    /** Play it: anyone signed in who can open it. */
    START,
    /** Keep it in their library: not its author. */
    SAVE,
    LIKE,
    /** Tell moderators about it (area E's reports): not its author. */
    REPORT,
    /** Change, share or withdraw it in Lab Studio: its author. */
    EDIT,
}

/** The signed-in learner's own relation to a lab; all false and empty when signed out. */
data class LabViewer(
    val saved: Boolean,
    val liked: Boolean,
    val progress: LearnerProgress,
    val permissions: Set<LabPermission>,
)

/**
 * A community lab's detail page. Loaded on demand; the runnable lab file is not part of it (see
 * [CommunityRepository.start]).
 */
data class CommunityLabDetail(
    val card: CommunityLabCard,
    val description: String?,
    val objectives: List<String>,
    /** The version a learner plays: the approved one in the library, the latest by link. */
    val servedVersion: Int,
    val engineVersion: Int,
    val status: PublicationStatus,
    val visibility: LabVisibility,
    val viewer: LabViewer,
)

/**
 * One immutable version of a community lab, ready to run: [spec] is the lab file exactly as Lab
 * Studio saved it, and its SHA-256 matched [checksum] when it was read.
 */
data class CommunityLabVersion(
    val labId: String,
    val number: Int,
    val spec: String,
    val checksum: String,
    val title: String,
    val engineVersion: Int,
)

/**
 * A lab in the learner's library: a reference, never a copy. [lab] is null when the lab can't be
 * opened any more (withdrawn, restricted or made private): the entry stays until the learner
 * removes it.
 */
data class SavedCommunityLab(val labId: String, val savedAt: Instant?, val lab: CommunityLabCard?)

/** A list of the library's labs, one page at a time. [next] is null on the last page. */
data class CommunityPage<T>(val items: List<T>, val next: PageCursor?)

/** The lists the community library offers. Every one is public labs only, one page at a time. */
sealed interface LibraryShelf {
    /** Newest first; one workshop's when [workshop] is given. */
    data class Recent(val workshop: CommunityWorkshop? = null) : LibraryShelf

    /** Most liked first; one workshop's when [workshop] is given. */
    data class Popular(val workshop: CommunityWorkshop? = null) : LibraryShelf

    /** Labs whose title, summary or start of description hold every word of [text]. */
    data class Search(val text: String) : LibraryShelf

    /** One creator's public labs, newest first. */
    data class ByCreator(val authorId: String) : LibraryShelf
}
