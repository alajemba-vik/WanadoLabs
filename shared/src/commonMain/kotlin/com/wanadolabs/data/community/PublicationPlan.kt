package com.wanadolabs.data.community

/** What the author asked for when publishing a lab. */
internal enum class PublicationGoal {
    /** Open it to anyone with its link. */
    LINK,
    /** Send it to moderators for the public library. */
    LIBRARY,
    /** A new version, shared as it was. */
    KEEP,
}

/**
 * The state a publication moves to: whether a new version is written, and its status and visibility
 * afterwards. Every move here is one the rules allow an author (the `communityIs…` functions in
 * firebase/firestore.rules): a lab is never made public here, only by a moderator.
 */
internal data class PublicationPlan(
    val newVersion: Boolean,
    val status: PublicationStatus,
    val visibility: LabVisibility,
) {
    companion object {
        /** The status and visibility of a lab shared for the first time for [goal]. */
        fun first(goal: PublicationGoal): Pair<PublicationStatus, LabVisibility> =
            when (goal) {
                PublicationGoal.LINK -> PublicationStatus.DRAFT to LabVisibility.UNLISTED
                PublicationGoal.LIBRARY ->
                    PublicationStatus.PENDING_MODERATION to LabVisibility.PRIVATE
                PublicationGoal.KEEP -> throw CommunityException(CommunityProblem.UNAVAILABLE)
            }

        /**
         * The next state of [lab] for [goal], when the lab file or listing [changed] since its
         * latest version. A lab in the library compares against its approved listing, so asking
         * again while a new version waits for moderators writes one more version.
         */
        fun next(
            lab: CommunityLabDocument,
            changed: Boolean,
            goal: PublicationGoal,
        ): PublicationPlan {
            if (lab.status == PublicationStatus.RESTRICTED)
                throw CommunityException(CommunityProblem.RESTRICTED)
            // In the library: public until withdrawn, and any change goes back to moderators.
            if (lab.approvedVersion != null) {
                val status = if (changed) PublicationStatus.PENDING_MODERATION else lab.status
                return PublicationPlan(changed, status, lab.visibility)
            }
            val rejected = lab.status == PublicationStatus.REJECTED
            val status =
                when (goal) {
                    PublicationGoal.LIBRARY ->
                        if (rejected && !changed)
                            throw CommunityException(CommunityProblem.UNCHANGED_SINCE_REJECTED)
                        else PublicationStatus.PENDING_MODERATION
                    PublicationGoal.LINK,
                    PublicationGoal.KEEP ->
                        if (rejected && changed) PublicationStatus.DRAFT else lab.status
                }
            val visibility =
                if (goal == PublicationGoal.LINK) LabVisibility.UNLISTED else lab.visibility
            return PublicationPlan(changed, status, visibility)
        }

        /** [lab] back to its author only. A lab in the library is withdrawn instead. */
        fun stopSharing(lab: CommunityLabDocument): PublicationPlan =
            when {
                lab.status == PublicationStatus.RESTRICTED ->
                    throw CommunityException(CommunityProblem.RESTRICTED)
                lab.status == PublicationStatus.WITHDRAWN ->
                    throw CommunityException(CommunityProblem.WITHDRAWN)
                lab.approvedVersion != null -> throw CommunityException(CommunityProblem.IN_LIBRARY)
                else -> PublicationPlan(false, lab.status, LabVisibility.PRIVATE)
            }

        /** [lab] withdrawn for good; a restricted lab stays as moderators left it. */
        fun withdraw(lab: CommunityLabDocument): PublicationPlan =
            if (lab.status == PublicationStatus.RESTRICTED)
                throw CommunityException(CommunityProblem.RESTRICTED)
            else PublicationPlan(false, PublicationStatus.WITHDRAWN, LabVisibility.PRIVATE)
    }
}
