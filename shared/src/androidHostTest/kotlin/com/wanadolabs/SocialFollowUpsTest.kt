package com.wanadolabs

import com.wanadolabs.data.activity.ActivityAction
import com.wanadolabs.data.activity.ActivityCategory
import com.wanadolabs.data.activity.ActivityNotice
import com.wanadolabs.data.activity.ActivityPage
import com.wanadolabs.data.activity.ActivityRepository
import com.wanadolabs.data.identity.ProfileException
import com.wanadolabs.data.identity.ProfileProblem
import com.wanadolabs.data.progression.PendingCompletion
import com.wanadolabs.data.progression.Progression
import com.wanadolabs.data.progression.ProgressionRepository
import com.wanadolabs.data.progression.Rank
import com.wanadolabs.data.progression.RewardClaim
import com.wanadolabs.data.progression.RewardOutcome
import com.wanadolabs.data.progression.Streak
import com.wanadolabs.data.remote.firestore.FirestoreException
import com.wanadolabs.data.remote.firestore.FirestoreProblem
import com.wanadolabs.data.remote.firestore.PageCursor
import com.wanadolabs.data.social.SocialFollowUps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

/** What one area's confirmed event sets off in progression and activity. */
class SocialFollowUpsTest {
    private val progression = RecordingProgression()
    private val activity = RecordingActivity()
    private val followUps = SocialFollowUps(progression, activity)

    @Test
    fun aRewardedResultCountsTheDayPaysAndAnnouncesTheRankUnacknowledged() = runBlocking {
        progression.newRank = Rank.CURIOUS_EXPLORER

        followUps.labPlayed(RewardClaim.Challenge("c1", 3))

        assertEquals(listOf("day", "reward"), progression.calls)
        assertEquals(
            listOf(ActivityCategory.RANK_PROMOTION),
            activity.delivered.map { it.category },
        )
        // The screens still show the promotion and acknowledge it themselves.
        assertTrue(progression.acknowledged.isEmpty())
        assertNull(followUps.problem)
    }

    @Test
    fun aLearnerWithoutAnIdentityHasNothingToFollowUp() = runBlocking {
        progression.failure = ProfileException(ProfileProblem.NOT_SET_UP)

        followUps.labPlayed(reward = null)

        assertNull(followUps.problem)
        assertTrue(activity.delivered.isEmpty())
    }

    @Test
    fun aFailedFollowUpIsKeptForTheScreens() = runBlocking {
        activity.failure = FirestoreException(FirestoreProblem.UNAVAILABLE)

        followUps.notify(listOf(ActivityNotice.challengeDeclined("u2", "c1")))

        assertEquals(activity.failure, followUps.problem)
    }

    @Test
    fun aFirstCommunityCompletionKeepsTheStarsAndClaimsItsReward() = runBlocking {
        followUps.communityLabCompleted("lab1", version = 2, stars = 3, firstTime = true)
        followUps.communityLabCompleted("lab1", version = 2, stars = 3, firstTime = false)

        assertEquals(listOf("lab1@2:3", "day", "reward", "lab1@2:3", "day"), progression.calls)
    }

    private class RecordingProgression : ProgressionRepository {
        val calls = ArrayList<String>()
        val acknowledged = ArrayList<Rank>()
        var newRank: Rank? = null
        var failure: Exception? = null
        override val pending = emptyList<PendingCompletion>()
        override val pendingRewards = emptyList<RewardClaim>()
        override val syncProblem: Throwable? = null

        override suspend fun progression() =
            Result.success(Progression(0, 0, 0, emptyMap(), 0, newRank))

        override fun submitOfficialCompletion(labId: String, stars: Int) = Unit

        override fun submitCommunityCompletion(communityLabId: String, version: Int, stars: Int) {
            calls += "$communityLabId@$version:$stars"
        }

        override suspend fun sync() = Result.success(Unit)

        override suspend fun recordActiveDay(): Result<Streak> {
            failure?.let {
                return Result.failure(it)
            }
            calls += "day"
            return Result.success(Streak())
        }

        override suspend fun reward(claim: RewardClaim): Result<RewardOutcome> {
            calls += "reward"
            return Result.success(RewardOutcome.GRANTED)
        }

        override fun acknowledgeRank(rank: Rank) {
            acknowledged += rank
        }
    }

    private class RecordingActivity : ActivityRepository {
        val delivered = ArrayList<ActivityNotice>()
        var failure: Exception? = null

        override suspend fun deliver(notices: List<ActivityNotice>): Result<Unit> {
            failure?.let {
                return Result.failure(it)
            }
            delivered += notices
            return Result.success(Unit)
        }

        override suspend fun feed(after: PageCursor?) =
            Result.success(ActivityPage(emptyList(), next = null))

        override suspend fun unreadCount() = Result.success(0)

        override suspend fun markRead(entryId: String) = Result.success(Unit)

        override suspend fun markAllRead() = Result.success(Unit)

        override suspend fun recordAnswer(entryId: String, action: ActivityAction) =
            Result.success(Unit)
    }
}
