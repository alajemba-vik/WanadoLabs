package com.wanadolabs

import com.wanadolabs.data.activity.ActivityNotice
import com.wanadolabs.data.progression.RewardClaim
import com.wanadolabs.data.social.FollowUps

/**
 * [FollowUps] that only remember what they were asked, for repository tests: the progression and
 * activity they set off are tested in their own areas.
 */
class RecordedFollowUps : FollowUps {
    /** Each [labPlayed]'s reward, null for a lab that earned none, in order. */
    val labsPlayed = ArrayList<RewardClaim?>()
    /** Each [communityLabCompleted]: lab id and whether it was the first time. */
    val communityCompletions = ArrayList<Pair<String, Boolean>>()
    val notices = ArrayList<ActivityNotice>()

    override suspend fun labPlayed(reward: RewardClaim?) {
        labsPlayed += reward
    }

    override suspend fun communityLabCompleted(
        labId: String,
        version: Int,
        stars: Int,
        firstTime: Boolean,
    ) {
        communityCompletions += labId to firstTime
    }

    override suspend fun notify(notices: List<ActivityNotice>) {
        this.notices += notices
    }
}
