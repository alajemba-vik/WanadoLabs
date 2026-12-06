package com.wanadolabs.data.challenge

/**
 * Why a challenge operation could not be done. The screens put each into words (ChallengeWords.kt,
 * strings_social.xml). Invitation failures are [com.wanadolabs.data.invitation.InvitationProblem]s
 * instead.
 */
enum class ChallengeProblem {
    /** Challenges need an account; the official labs never do. */
    SIGN_IN_FIRST,
    /** The catalog has too few labs for that workshop, difficulty and length. */
    NOT_ENOUGH_LABS,
    /** The learner made as many challenges as a day allows. */
    CHALLENGE_LIMIT,
    /** The learner made as many invitation links as a day allows. */
    LINK_LIMIT,
    /** Only the learner who made the challenge may do that. */
    NOT_CREATOR,
    /** The learner has not joined this challenge. */
    NOT_PARTICIPANT,
    /** Every place in the challenge is taken. */
    FULL,
    /** The challenge's time ran out. */
    EXPIRED,
    CANCELLED,
    /** Someone has finished, so the challenge can no longer be cancelled. */
    HAS_RESULTS,
    /** The recipient already has an invitation to this challenge. */
    ALREADY_INVITED,
    /** The recipient already takes part. */
    ALREADY_JOINED,
    /** Direct invitations go only to league co-members and previous opponents. */
    RECIPIENT_NOT_ALLOWED,
    /**
     * The rules refused a direct invitation to an allowed recipient: they don't take rematch
     * invitations, or they blocked the inviter. Which one is never said.
     */
    RECIPIENT_UNAVAILABLE,
    /** A lab's result was sent before an earlier lab's, or for a lab already played. */
    OUT_OF_ORDER,
    /** The lab on this device is not the version the challenge pinned. */
    WRONG_LAB_VERSION,
    /** The challenge pinned a lab version older than the current one, so it can't be played. */
    OLDER_LAB_VERSION,
    /** The learner finished every lab; nothing more can change. */
    ALREADY_FINISHED,
    /** The learner left the challenge. */
    WITHDRAWN,
}

/** A challenge operation failed because of [problem]. The message is for logs only. */
class ChallengeException(val problem: ChallengeProblem) : Exception(problem.name)
