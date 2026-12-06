package com.wanadolabs.data.community

import com.wanadolabs.data.remote.firestore.DocumentIds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// The Firestore documents of the community library (docs/SOCIAL_BACKEND.md, section 7). Field
// names are the ones firebase/firestore.rules checks; screens only ever see the models.

/** Collection and field names that queries and transforms name as text. */
internal object CommunityPaths {
    const val LABS = "communityLabs"
    const val VERSIONS = "versions"
    const val LIKES = "likes"
    const val LEARNERS = "learners"
    const val SAVED = "saved"
    const val MODERATION = "moderation"

    fun lab(labId: String) = "$LABS/$labId"

    fun version(labId: String, number: Int) = "$LABS/$labId/$VERSIONS/$number"

    fun like(labId: String, uid: String) = "$LABS/$labId/$LIKES/$uid"

    fun learner(labId: String, uid: String) = "$LABS/$labId/$LEARNERS/$uid"

    fun userParent(uid: String) = "users/$uid"

    fun saved(uid: String, labId: String) = "users/$uid/$SAVED/$labId"

    fun privateLab(uid: String, labId: String) = "users/$uid/labs/$labId"

    fun admin(uid: String) = "admins/$uid"

    fun moderation(entryId: String) = "$MODERATION/$entryId"
}

/**
 * Whether [text] could be a community lab's id (a [DocumentIds.newDocumentId]), as a link gives it.
 */
internal fun isLabId(text: String): Boolean = LAB_ID.matches(text)

private val LAB_ID = Regex("[A-Za-z0-9_-]{${DocumentIds.DOCUMENT_ID_LENGTH}}")

/** The name an enum value is stored under, for query filters. */
internal fun <E : Enum<E>> KSerializer<E>.storedName(value: E): String =
    descriptor.getElementName(value.ordinal)

/**
 * What an author writes about a lab, stored whole as one map in each version and in the lab itself,
 * so the rules compare the two with one equality.
 */
@Serializable
internal data class ListingDocument(
    val title: String = "",
    val summary: String = "",
    val description: String? = null,
    val objectives: List<String> = emptyList(),
    val workshop: CommunityWorkshop = CommunityWorkshop.ELECTRONICS,
    val difficulty: Int? = null,
    val estimatedMinutes: Int? = null,
    val stepCount: Int = 0,
    val engineVersion: Int = 0,
    val artworkId: LabArtwork = LabArtwork.CIRCUIT,
    val keywords: List<String> = emptyList(),
) {
    fun toListing() =
        LabListing(
            title = title,
            summary = summary,
            workshop = workshop,
            artwork = artworkId,
            description = description,
            objectives = objectives,
            difficulty = difficulty,
            estimatedTime = estimatedMinutes?.minutes,
        )

    companion object {
        /** [listing] as stored for a lab of [stepCount] steps, with its search keywords. */
        fun of(listing: LabListing, stepCount: Int): ListingDocument {
            val stored = listing.trimmed()
            return ListingDocument(
                title = stored.title,
                summary = stored.summary,
                description = stored.description,
                objectives = stored.objectives,
                workshop = stored.workshop,
                difficulty = stored.difficulty,
                estimatedMinutes = stored.estimatedTime?.inWholeMinutes?.toInt(),
                stepCount = stepCount,
                engineVersion = CommunityLimits.ENGINE_VERSION,
                artworkId = stored.artwork,
                keywords = Keywords.forLab(stored.title, stored.summary, stored.description),
            )
        }
    }
}

/** The counters of a lab, in a map of their own so content edits and counting never mix. */
@Serializable
internal data class LabStatsDocument(
    val likes: Int = 0,
    val saves: Int = 0,
    val opens: Int = 0,
    val starts: Int = 0,
    val learners: Int = 0,
    val completers: Int = 0,
) {
    fun toStats() = LabStats(likes, saves, opens, starts, learners, completers)

    companion object {
        // Field paths for FieldTransform.Increment, written once here.
        const val LIKES = "stats.likes"
        const val SAVES = "stats.saves"
        const val OPENS = "stats.opens"
        const val STARTS = "stats.starts"
        const val LEARNERS = "stats.learners"
        const val COMPLETERS = "stats.completers"
    }
}

/**
 * The last moderation decision, on the lab: [entryId] is its entry in moderation/. Its time is the
 * lab's `moderatedAt`, a field of its own so the server can set it (a merge can't set one field of
 * a map it replaces).
 */
@Serializable
internal data class LabModerationDocument(
    val entryId: String = "",
    val outcome: ModerationOutcome = ModerationOutcome.REJECTED,
    val reason: ModerationReason? = null,
)

/** communityLabs/{labId}: a shared lab's card, state and counters. */
@Serializable
internal data class CommunityLabDocument(
    val authorId: String = "",
    val sourceLabId: String = "",
    val listing: ListingDocument = ListingDocument(),
    val version: Int = 0,
    val checksum: String = "",
    val approvedVersion: Int? = null,
    val status: PublicationStatus = PublicationStatus.DRAFT,
    val visibility: LabVisibility = LabVisibility.PRIVATE,
    val moderation: LabModerationDocument? = null,
    val moderatedAt: Instant? = null,
    val stats: LabStatsDocument = LabStatsDocument(),
    val createdAt: Instant? = null,
    val updatedAt: Instant? = null,
    val publishedAt: Instant? = null,
) {
    /** The version others play: the approved one in the library, the latest by link. */
    val servedVersion: Int
        get() =
            if (visibility != LabVisibility.PUBLIC) version
            else checkNotNull(approvedVersion) { "The rules make a lab public only when approved" }

    fun toCard(id: String) =
        CommunityLabCard(
            id = id,
            authorId = authorId,
            title = listing.title,
            summary = listing.summary,
            workshop = listing.workshop,
            artwork = listing.artworkId,
            difficulty = listing.difficulty,
            estimatedTime = listing.estimatedMinutes?.minutes,
            stepCount = listing.stepCount,
            stats = stats.toStats(),
            publishedAt = publishedAt,
        )

    fun toPublication(id: String) =
        Publication(
            id = id,
            authorId = authorId,
            sourceLabId = sourceLabId,
            listing = listing.toListing(),
            stepCount = listing.stepCount,
            version = version,
            approvedVersion = approvedVersion,
            checksum = checksum,
            status = status,
            visibility = visibility,
            moderation = moderation?.let { ModerationNote(it.outcome, it.reason, moderatedAt) },
            stats = stats.toStats(),
            updatedAt = updatedAt,
            publishedAt = publishedAt,
        )
}

/**
 * A new community lab: version 1 with nothing counted yet. The timestamps are left out for the
 * server to set.
 */
@Serializable
internal data class NewLabDocument(
    val authorId: String,
    val sourceLabId: String,
    val listing: ListingDocument,
    val version: Int,
    val checksum: String,
    val status: PublicationStatus,
    val visibility: LabVisibility,
    val stats: LabStatsDocument = LabStatsDocument(),
)

/** The fields an author's new version changes on the lab (merged; counters untouched). */
@Serializable
internal data class LabVersionUpdate(
    val listing: ListingDocument,
    val version: Int,
    val checksum: String,
    val status: PublicationStatus,
    val visibility: LabVisibility,
)

/** The fields a change of state alone touches (merged). */
@Serializable
internal data class LabStateUpdate(
    val status: PublicationStatus,
    val visibility: LabVisibility,
)

/**
 * communityLabs/{labId}/versions/{n}: one immutable version. [spec] is the lab file as Lab Studio
 * saved it; [checksum] its SHA-256, which the rules recompute; [solutionRuns] the checker's report
 * that the lab's solution was replayed to the end for every starting variant.
 */
@Serializable
internal data class VersionDocument(
    val listing: ListingDocument = ListingDocument(),
    val spec: String = "",
    val checksum: String = "",
    val solutionRuns: Int = 0,
    val createdAt: Instant? = null,
)

/** Any document, read only to learn whether it is there. */
@Serializable internal class PresenceDocument

/** users/{uid}/saved/{labId}: a reference to a lab, never a copy of it. */
@Serializable internal data class SavedDocument(val labId: String, val savedAt: Instant? = null)

/** communityLabs/{labId}/likes/{uid}. */
@Serializable internal data class LikeDocument(val uid: String, val createdAt: Instant? = null)

/** How far one learner got with a lab, stored on [LearnerDocument]. */
@Serializable
internal enum class LearnerState {
    @SerialName("opened") OPENED,
    @SerialName("started") STARTED,
    @SerialName("completed") COMPLETED;

    fun toProgress() =
        when (this) {
            OPENED -> LearnerProgress.OPENED
            STARTED -> LearnerProgress.STARTED
            COMPLETED -> LearnerProgress.COMPLETED
        }
}

/**
 * communityLabs/{labId}/learners/{uid}: one learner's record of a lab, behind the counters.
 * [starts] counts their tries; the state only moves forward.
 */
@Serializable
internal data class LearnerDocument(
    val uid: String,
    val state: LearnerState,
    val starts: Int,
    val openedAt: Instant? = null,
    val startedAt: Instant? = null,
    val completedAt: Instant? = null,
)

/** moderation/{entryId}: one decision, kept as the moderation log. */
@Serializable
internal data class ModerationEntryDocument(
    val labId: String,
    val version: Int,
    val adminId: String,
    val outcome: ModerationOutcome,
    val reason: ModerationReason? = null,
    val at: Instant? = null,
)
