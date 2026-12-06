package com.wanadolabs.data.progression

/**
 * The signed-in learner's progression on the server: stars per lab, XP through the reward ledger,
 * the daily streak, and the level and rank derived from XP (docs/SOCIAL_BACKEND.md, section 4).
 *
 * Official labs stay fully offline: [com.wanadolabs.data.repository.ProgressRepository] keeps the
 * device's record and hands each finished lab to [submitOfficialCompletion], which keeps it in an
 * outbox on the device until the server confirms it. Sending is idempotent (deterministic ids,
 * stars that only rise), so an interrupted or repeated sync never pays twice.
 *
 * Progression needs the optional identity setup (the profile holds the XP): until the learner sets
 * it up, completions simply wait in the outbox.
 *
 * Calls returning a [Result] fail with a [com.wanadolabs.data.identity.ProfileException] when the
 * learner isn't signed in or has no profile, otherwise with the call's own failure.
 */
interface ProgressionRepository {
    /** The signed-in learner's completions still waiting for the server, oldest first. */
    val pending: List<PendingCompletion>

    /** The signed-in learner's reward claims still waiting for the server, oldest first. */
    val pendingRewards: List<RewardClaim>

    /**
     * Why the last sync stopped, or null when it finished (or is waiting for identity setup). The
     * completions and claims it couldn't send stay in [pending] and [pendingRewards]. A claim the
     * rules refused for good is dropped, and the refusal is kept here too.
     */
    val syncProblem: Throwable?

    /**
     * The learner's confirmed progression, or null when they haven't set up their identity. Used by
     * the profile page and the progress card.
     */
    suspend fun progression(): Result<Progression?>

    /**
     * Queues an official lab finished with [stars] on this device and starts sending it when signed
     * in. Labs that aren't official (the learner's own) are ignored: they earn no XP.
     */
    fun submitOfficialCompletion(labId: String, stars: Int)

    /**
     * Queues a community lab (someone else's) finished with [stars] at its [version], for the
     * learner's stars in that lab. Its XP is a separate [reward] for its first completion.
     */
    fun submitCommunityCompletion(communityLabId: String, version: Int, stars: Int)

    /**
     * Sends every waiting completion, then every waiting reward claim, in order, one at a time, and
     * stops at the first that fails (it stays waiting). The app calls this itself when a lab is
     * finished and at sign-in; screens may call it to retry.
     */
    suspend fun sync(): Result<Unit>

    /**
     * Counts today in the learner's streak, after a qualifying result another feature confirmed (a
     * challenge lab, a league round's lab, a community lab). Idempotent: a day already counted
     * returns the streak unchanged. Returns the streak as it now stands.
     */
    suspend fun recordActiveDay(): Result<Streak>

    /**
     * Pays the XP [claim] earns, once: a ranked challenge finished, or someone else's community lab
     * completed for the first time. Call it after the result's own commit is confirmed.
     *
     * The claim is kept on the device first and sent behind any claims already waiting. When it
     * can't be answered now (offline, or another failure that may pass) it stays in
     * [pendingRewards] and the outcome is [RewardOutcome.PENDING]; the next [sync] sends it again,
     * and its ledger id is deterministic, so it is never paid twice. Fails, with the claim dropped,
     * only when the rules refuse it for good (the challenge or lab is no longer eligible, or the
     * account is being deleted), and when nobody is signed in (nothing can be kept then).
     */
    suspend fun reward(claim: RewardClaim): Result<RewardOutcome>

    /**
     * Records that the learner was shown [rank] ([Progression.newRank]), so it isn't shown again.
     */
    fun acknowledgeRank(rank: Rank)
}
