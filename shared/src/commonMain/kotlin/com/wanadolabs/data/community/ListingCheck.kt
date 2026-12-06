package com.wanadolabs.data.community

import kotlin.time.Duration.Companion.minutes

/** The parts of a [LabListing] with limits (see [CommunityLimits]). */
enum class ListingPart {
    TITLE,
    SUMMARY,
    DESCRIPTION,
    /** Too many objectives, or one too long. */
    OBJECTIVES,
    DIFFICULTY,
    ESTIMATED_TIME,
}

/**
 * The first part of this listing the library would refuse, or null when it can be published.
 * Lengths are counted after trimming, as the listing is stored ([trimmed]).
 */
fun LabListing.invalidPart(): ListingPart? {
    val listing = trimmed()
    return with(CommunityLimits) {
        when {
            listing.title.length !in TITLE_MIN..TITLE_MAX -> ListingPart.TITLE
            listing.summary.length !in 1..SUMMARY_MAX -> ListingPart.SUMMARY
            (listing.description?.length ?: 0) > DESCRIPTION_MAX -> ListingPart.DESCRIPTION
            listing.objectives.size > OBJECTIVES_MAX ||
                listing.objectives.any { it.length > OBJECTIVE_MAX } -> ListingPart.OBJECTIVES
            listing.difficulty != null && listing.difficulty !in 1..DIFFICULTY_MAX ->
                ListingPart.DIFFICULTY
            listing.estimatedTime != null &&
                (listing.estimatedTime < 1.minutes || listing.estimatedTime > ESTIMATE_MAX) ->
                ListingPart.ESTIMATED_TIME
            else -> null
        }
    }
}

/**
 * The listing as stored: words trimmed, a blank description absent, blank objectives dropped. The
 * full description keeps its paragraphs.
 */
fun LabListing.trimmed(): LabListing =
    copy(
        title = title.trim(),
        summary = summary.trim(),
        description = description?.trim()?.ifEmpty { null },
        objectives = objectives.map(String::trim).filter(String::isNotEmpty),
    )
