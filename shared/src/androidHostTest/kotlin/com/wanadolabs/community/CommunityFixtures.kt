package com.wanadolabs.community

import com.wanadolabs.data.community.CommunityLabDocument
import com.wanadolabs.data.community.CommunityWorkshop
import com.wanadolabs.data.community.LabListing
import com.wanadolabs.data.community.LabStatsDocument
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.ListingDocument
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.community.VersionDocument
import com.wanadolabs.utils.Sha256
import kotlin.time.Instant

/** Community labs and versions for the repository tests. */
internal object CommunityFixtures {
    /** A lab id as the app makes them: 20 URL-safe characters. */
    const val LAB = "LabA0000000000000001"
    const val OTHER_LAB = "LabB0000000000000002"
    const val AUTHOR = "author1"
    const val SPEC = """{"id": "user/series", "title": "Resistors in series"}"""

    val listing =
        LabListing(
            title = "Resistors in series",
            summary = "Why two resistors in a row let less current through.",
            workshop = CommunityWorkshop.ELECTRONICS,
        )

    fun lab(
        status: PublicationStatus = PublicationStatus.PUBLISHED,
        visibility: LabVisibility = LabVisibility.PUBLIC,
        version: Int = 1,
        approvedVersion: Int? = 1,
        author: String = AUTHOR,
        listing: LabListing = CommunityFixtures.listing,
        stats: LabStatsDocument = LabStatsDocument(),
        spec: String = SPEC,
    ) =
        CommunityLabDocument(
            authorId = author,
            sourceLabId = "private1",
            listing = ListingDocument.of(listing, stepCount = 4),
            version = version,
            checksum = Sha256.hex(spec.encodeToByteArray()),
            approvedVersion = approvedVersion,
            status = status,
            visibility = visibility,
            stats = stats,
            publishedAt = approvedVersion?.let { Instant.parse("2026-12-01T09:00:00Z") },
        )

    fun version(spec: String = SPEC, checksum: String = Sha256.hex(spec.encodeToByteArray())) =
        VersionDocument(
            listing = ListingDocument.of(listing, stepCount = 4),
            spec = spec,
            checksum = checksum,
            solutionRuns = 1,
        )
}
