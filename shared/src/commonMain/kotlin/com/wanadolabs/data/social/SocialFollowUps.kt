package com.wanadolabs.data.social

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.wanadolabs.data.activity.ActivityNotice
import com.wanadolabs.data.activity.ActivityRepository
import com.wanadolabs.data.identity.ProfileException
import com.wanadolabs.data.identity.ProfileProblem
import com.wanadolabs.data.progression.ProgressionRepository
import com.wanadolabs.data.progression.RewardClaim
import com.wanadolabs.data.progression.RewardOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * What one feature's confirmed event sets off in the others. The challenge, league and community
 * repositories call it after their own commit succeeded; [SocialFollowUps] is the app's.
 */
interface FollowUps {
    /**
     * After a lab result the server confirmed, in a challenge, a league round or a community lab:
     * counts today in the streak, pays [reward] when the result earned one, and announces a rank it
     * reached.
     */
    suspend fun labPlayed(reward: RewardClaim?)

    /**
     * After someone else's community lab [labId] was completed at [version] with [stars], the
     * completion recorded on the lab: keeps the learner's stars for it and, on their [firstTime],
     * pays its XP; otherwise as [labPlayed].
     */
    suspend fun communityLabCompleted(
        labId: String,
        version: Int,
        stars: Int,
        firstTime: Boolean,
    )

    /** After an event other learners hear about: puts [notices] in their feeds. */
    suspend fun notify(notices: List<ActivityNotice>)
}

/**
 * [FollowUps] on the progression and activity repositories (docs/SOCIAL_BACKEND.md, "Integration"):
 * the streak, XP and rank from a lab played in a challenge, a league round or the community
 * library, and the activity entries an event puts in other learners' feeds.
 *
 * Each follow-up is its own commit, made after the event's commit succeeded, so no event's commit
 * grows past the rules' budget. The event has happened by then, so a failed follow-up doesn't undo
 * it or fail the call that made it: it is kept in [problem] for the screens to show, as
 * [ProgressionRepository.syncProblem] is. Every follow-up is idempotent (deterministic ids), so the
 * next event, or the same one sent again, repeats it safely.
 *
 * XP is never lost to a failed follow-up: [ProgressionRepository.reward] keeps the claim on the
 * device until the server answers it for good, so a claim that couldn't be sent yet
 * ([RewardOutcome.PENDING]) isn't a problem here; only a claim the rules refused for good is.
 */
class SocialFollowUps(
    private val progression: ProgressionRepository,
    private val activity: ActivityRepository,
) : FollowUps {
    /** Why the last follow-up failed, or null when it succeeded. */
    var problem by mutableStateOf<Throwable?>(null)
        private set

    /**
     * A rank reached is put in the learner's own feed. A learner who hasn't set up their identity
     * has no streak or XP to add to, so nothing is done for them.
     */
    override suspend fun labPlayed(reward: RewardClaim?) {
        keep(
            runCatching {
                progression.recordActiveDay().getOrThrow()
                reward?.let { progression.reward(it).getOrThrow() }
                announceRank()
            }
        )
    }

    override suspend fun communityLabCompleted(
        labId: String,
        version: Int,
        stars: Int,
        firstTime: Boolean,
    ) {
        progression.submitCommunityCompletion(labId, version, stars)
        labPlayed(RewardClaim.CommunityLab(labId).takeIf { firstTime })
    }

    override suspend fun notify(notices: List<ActivityNotice>) {
        if (notices.isEmpty()) return
        keep(activity.deliver(notices))
    }

    /**
     * Announces ranks reached through official labs and late rewards too: each time the progression
     * outbox changes (completions confirmed, claims answered, their XP paid), checks for a new
     * rank. Started once, from Koin.
     */
    fun announceRanksAfterSyncs(scope: CoroutineScope) {
        scope.launch {
            snapshotFlow { progression.pending.size to progression.pendingRewards.size }
                .distinctUntilChanged()
                .drop(1)
                .collect { keep(runCatching { announceRank() }) }
        }
    }

    /**
     * Keeps [outcome]'s failure in [problem]. Being signed out or without an identity isn't one:
     * there is simply no progression to follow up on.
     */
    private fun keep(outcome: Result<Unit>) {
        val failure = outcome.exceptionOrNull()
        val noProgression =
            (failure as? ProfileException)?.problem in
                setOf(ProfileProblem.SIGN_IN_FIRST, ProfileProblem.NOT_SET_UP)
        problem = failure.takeUnless { noProgression }
    }

    /**
     * Puts a rank reached since the learner was last told into their own feed. It isn't
     * acknowledged here: the screens still show the promotion, then call
     * [ProgressionRepository.acknowledgeRank]. The entry's id names the rank, so it is written
     * once.
     */
    private suspend fun announceRank() {
        val rank = progression.progression().getOrThrow()?.newRank ?: return
        activity.deliver(listOf(ActivityNotice.rankPromotion(rank))).getOrThrow()
    }
}
