package com.wanadolabs.safety

import com.wanadolabs.community.CommunityFixtures
import com.wanadolabs.data.community.LabListing
import com.wanadolabs.data.community.LabVisibility
import com.wanadolabs.data.community.Publication
import com.wanadolabs.data.community.PublicationStatus
import com.wanadolabs.data.community.PublishingRepository
import com.wanadolabs.data.community.ValidatedLab
import com.wanadolabs.data.league.League
import com.wanadolabs.data.league.LeagueDetails
import com.wanadolabs.data.league.LeagueEmblem
import com.wanadolabs.data.league.LeagueRepository
import com.wanadolabs.data.model.UserLab
import com.wanadolabs.data.remote.firestore.ItemPage
import com.wanadolabs.data.remote.firestore.PageCursor
import kotlin.time.Instant

/**
 * The league and publishing repositories account deletion leaves and withdraws through, keeping
 * what it asked of them. Their own rules and writes are tested in their own areas.
 */
internal object DeletionFakes {
    /** The learner is in [joined] until they leave each one. */
    class LeavingLeagues : LeagueRepository {
        val joined = ArrayList<String>()
        val left = ArrayList<String>()

        override suspend fun myLeagues(after: PageCursor?) =
            Result.success(ItemPage(joined.map(::leagueNamed), next = null))

        override suspend fun leave(leagueId: String): Result<Unit> {
            joined -= leagueId
            left += leagueId
            return Result.success(Unit)
        }

        override suspend fun create(details: LeagueDetails, memberLimit: Int) = unused<League>()

        override suspend fun edit(leagueId: String, details: LeagueDetails) = unused<League>()

        override suspend fun league(leagueId: String) = unused<League>()

        override suspend fun remove(leagueId: String, uid: String) = unused<Unit>()

        override suspend fun transferOwnership(leagueId: String, uid: String) = unused<Unit>()

        private fun leagueNamed(id: String) =
            League(
                id,
                LeagueDetails("League", "", LeagueEmblem.entries.first()),
                ownerId = "u1",
                memberLimit = 2,
                memberCount = 1,
                roundCount = 0,
                activeRoundId = null,
                createdAt = Instant.fromEpochSeconds(0),
            )
    }

    /** Withdraws by keeping the lab's id in [withdrawn]. */
    class WithdrawingPublishing : PublishingRepository {
        val withdrawn = ArrayList<String>()

        override suspend fun withdraw(id: String) =
            Result.success(
                    CommunityFixtures.lab(PublicationStatus.WITHDRAWN, LabVisibility.PRIVATE)
                        .toPublication(id)
                )
                .also { withdrawn += id }

        override suspend fun publicationOf(lab: UserLab) = unused<Publication?>()

        override suspend fun myPublications(after: PageCursor?) = unused<ItemPage<Publication>>()

        override suspend fun shareByLink(lab: ValidatedLab, listing: LabListing) =
            unused<Publication>()

        override suspend fun submitToLibrary(lab: ValidatedLab, listing: LabListing) =
            unused<Publication>()

        override suspend fun update(lab: ValidatedLab, listing: LabListing) = unused<Publication>()

        override suspend fun stopLinkSharing(id: String) = unused<Publication>()
    }

    private fun <T> unused(): Result<T> = error("Account deletion doesn't use this")
}
