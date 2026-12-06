package com.wanadolabs.ui.components

import com.wanadolabs.data.community.CommunityException
import com.wanadolabs.data.community.CommunityLimits
import com.wanadolabs.data.community.CommunityProblem
import com.wanadolabs.data.community.ListingPart
import wanadolabs.shared.generated.resources.Res
import wanadolabs.shared.generated.resources.problem_community_already_reviewed
import wanadolabs.shared.generated.resources.problem_community_damaged
import wanadolabs.shared.generated.resources.problem_community_in_library
import wanadolabs.shared.generated.resources.problem_community_needs_newer_app
import wanadolabs.shared.generated.resources.problem_community_no_workshop
import wanadolabs.shared.generated.resources.problem_community_not_publishable
import wanadolabs.shared.generated.resources.problem_community_restricted
import wanadolabs.shared.generated.resources.problem_community_save_first
import wanadolabs.shared.generated.resources.problem_community_sign_in
import wanadolabs.shared.generated.resources.problem_community_too_many_versions
import wanadolabs.shared.generated.resources.problem_community_unavailable
import wanadolabs.shared.generated.resources.problem_community_unchanged
import wanadolabs.shared.generated.resources.problem_community_withdrawn
import wanadolabs.shared.generated.resources.problem_listing_description
import wanadolabs.shared.generated.resources.problem_listing_difficulty
import wanadolabs.shared.generated.resources.problem_listing_estimated_time
import wanadolabs.shared.generated.resources.problem_listing_objectives
import wanadolabs.shared.generated.resources.problem_listing_summary
import wanadolabs.shared.generated.resources.problem_listing_title

/** The words for a community library failure (area D's branch of [dataProblemWords]). */
internal fun CommunityException.words(): UiText =
    when (problem) {
        CommunityProblem.SIGN_IN_FIRST -> UiText.Resource(Res.string.problem_community_sign_in)
        CommunityProblem.SAVE_FIRST -> UiText.Resource(Res.string.problem_community_save_first)
        // The checker's own finding: it is written for whoever fixes the lab.
        CommunityProblem.NOT_PUBLISHABLE ->
            UiText.Resource(
                Res.string.problem_community_not_publishable,
                findings.firstOrNull().orEmpty(),
            )
        CommunityProblem.LISTING_INVALID -> listingWords(checkNotNull(part))
        CommunityProblem.NO_WORKSHOP -> UiText.Resource(Res.string.problem_community_no_workshop)
        CommunityProblem.UNAVAILABLE -> UiText.Resource(Res.string.problem_community_unavailable)
        CommunityProblem.RESTRICTED -> UiText.Resource(Res.string.problem_community_restricted)
        CommunityProblem.WITHDRAWN -> UiText.Resource(Res.string.problem_community_withdrawn)
        CommunityProblem.IN_LIBRARY -> UiText.Resource(Res.string.problem_community_in_library)
        CommunityProblem.UNCHANGED_SINCE_REJECTED ->
            UiText.Resource(Res.string.problem_community_unchanged)
        CommunityProblem.TOO_MANY_VERSIONS ->
            UiText.Resource(Res.string.problem_community_too_many_versions)
        CommunityProblem.NEEDS_NEWER_APP ->
            UiText.Resource(Res.string.problem_community_needs_newer_app)
        CommunityProblem.DAMAGED -> UiText.Resource(Res.string.problem_community_damaged)
        CommunityProblem.ALREADY_REVIEWED ->
            UiText.Resource(Res.string.problem_community_already_reviewed)
    }

/** What [part] of a listing must be, with the limits from [CommunityLimits]. */
private fun listingWords(part: ListingPart): UiText =
    with(CommunityLimits) {
        when (part) {
            ListingPart.TITLE ->
                UiText.Resource(Res.string.problem_listing_title, TITLE_MIN, TITLE_MAX)
            ListingPart.SUMMARY -> UiText.Resource(Res.string.problem_listing_summary, SUMMARY_MAX)
            ListingPart.DESCRIPTION ->
                UiText.Resource(Res.string.problem_listing_description, DESCRIPTION_MAX)
            ListingPart.OBJECTIVES ->
                UiText.Resource(
                    Res.string.problem_listing_objectives,
                    OBJECTIVES_MAX,
                    OBJECTIVE_MAX,
                )
            ListingPart.DIFFICULTY ->
                UiText.Resource(Res.string.problem_listing_difficulty, DIFFICULTY_MAX)
            ListingPart.ESTIMATED_TIME ->
                UiText.Resource(
                    Res.string.problem_listing_estimated_time,
                    ESTIMATE_MAX.inWholeMinutes.toInt(),
                )
        }
    }
