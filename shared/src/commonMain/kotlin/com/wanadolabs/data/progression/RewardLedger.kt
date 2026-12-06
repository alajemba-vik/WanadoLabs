package com.wanadolabs.data.progression

import com.wanadolabs.data.identity.IdentityPaths
import com.wanadolabs.data.identity.ProfileDocument
import com.wanadolabs.data.remote.firestore.DocumentWrite
import com.wanadolabs.data.remote.firestore.FieldTransform
import com.wanadolabs.data.remote.firestore.Precondition
import com.wanadolabs.data.remote.firestore.SetMode

/** What earned a reward. [id] is how the ledger and the rules name it. */
enum class RewardSource(val id: String) {
    /** Stars newly earned in an official lab. */
    LAB("lab"),
    /** A ranked challenge finished. */
    CHALLENGE("challenge"),
    /** The first completion of a lab another learner published. */
    COMMUNITY("community"),
    /** The learner's own lab approved for the public library (written by a moderator). */
    CONTRIBUTION("contribution"),
}

/**
 * Whether a lab is one of WanadoLabs' own or a published community lab. [id] is how it's stored.
 */
enum class LabKind(val id: String) {
    OFFICIAL("official"),
    COMMUNITY("community"),
}

/**
 * How a reward is written. XP changes only here: a ledger entry with a deterministic id and, in the
 * same commit, the profile's `xp` raised by exactly its amount. The rules recompute the amount from
 * the source, and an id can exist once, so a reward can't be invented, inflated or paid twice
 * (docs/SOCIAL_BACKEND.md, "The reward ledger").
 */
internal object RewardLedger {
    private const val SEPARATOR = ProgressPaths.SEPARATOR

    /** The ledger id of the reward for reaching [stars] in the lab [labKey]. */
    fun labRewardId(labKey: String, stars: Int) =
        listOf(RewardSource.LAB.id, labKey, stars).joinToString(SEPARATOR)

    /** The ledger id of the reward [source] gives for [entityId] (a challenge or community lab). */
    fun rewardId(source: RewardSource, entityId: String) = source.id + SEPARATOR + entityId

    /**
     * The writes that pay [xp] to [uid] under [rewardId]: the ledger entry, which must not exist
     * yet, and the profile's `xp` raised by an increment (never a computed total, so concurrent
     * rewards add up).
     */
    fun writes(
        uid: String,
        source: RewardSource,
        entityId: String,
        rewardId: String,
        xp: Int,
    ): List<DocumentWrite> =
        listOf(
            DocumentWrite.set(
                ProgressPaths.reward(uid, rewardId),
                RewardDocument(source.id, entityId, xp),
                transforms = listOf(FieldTransform.ServerTime(RewardDocument::createdAt.name)),
                precondition = Precondition.Exists(false),
            ),
            DocumentWrite.set(
                IdentityPaths.profile(uid),
                RewardMark(rewardId),
                mode = SetMode.MERGE,
                transforms =
                    listOf(FieldTransform.Increment(ProfileDocument::xp.name, xp.toLong())),
                precondition = Precondition.Exists(true),
            ),
        )

    /**
     * The author's reward for their first lab approved for the public library, for the moderator's
     * approval commit (area D): only an admin may write it, and the rules check the lab is the
     * author's and published in the same commit.
     */
    fun contributionWrites(authorUid: String, communityLabId: String): List<DocumentWrite> =
        writes(
            authorUid,
            RewardSource.CONTRIBUTION,
            communityLabId,
            rewardId(RewardSource.CONTRIBUTION, communityLabId),
            RewardPolicy.CONTRIBUTION_XP,
        )
}

/**
 * What a [RewardClaim] pays and the daily limit it counts against, as the rules check it
 * (`withinRateLimit` with [limitedAction] and [perDay] in firebase/firestore.rules).
 */
internal data class RewardTerms(
    val source: RewardSource,
    val entityId: String,
    val xp: Int,
    val limitedAction: String,
    val perDay: Int,
) {
    companion object {
        /** The rate-limit actions the rules name for capped rewards. */
        const val CHALLENGE_XP_ACTION = "challengeXp"
        const val COMMUNITY_XP_ACTION = "communityXp"

        fun of(claim: RewardClaim): RewardTerms =
            when (claim) {
                is RewardClaim.Challenge ->
                    RewardTerms(
                        RewardSource.CHALLENGE,
                        claim.challengeId,
                        claim.labCount * RewardPolicy.CHALLENGE_XP_PER_LAB,
                        CHALLENGE_XP_ACTION,
                        RewardPolicy.CHALLENGE_REWARDS_PER_DAY,
                    )
                is RewardClaim.CommunityLab ->
                    RewardTerms(
                        RewardSource.COMMUNITY,
                        claim.communityLabId,
                        RewardPolicy.COMMUNITY_LAB_XP,
                        COMMUNITY_XP_ACTION,
                        RewardPolicy.COMMUNITY_REWARDS_PER_DAY,
                    )
            }
    }
}
