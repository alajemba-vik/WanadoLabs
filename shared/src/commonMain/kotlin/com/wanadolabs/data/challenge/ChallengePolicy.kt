package com.wanadolabs.data.challenge

import kotlin.time.Duration.Companion.days

/**
 * The numbers that bound a challenge. The security rules repeat each one (`challengeDays()` and the
 * others in area B of firebase/firestore.rules), and RulesMirrorTest fails when they differ: change
 * both at once.
 */
object ChallengePolicy {
    /** How long a challenge takes results after it is made; then it has expired. */
    val LIFETIME = 7.days

    /** How long an invitation can be accepted after it is made. */
    val INVITATION_LIFETIME = 7.days

    /** The creator and at least one other learner. */
    const val MIN_PARTICIPANTS = 2

    /** A small group of friends, never a public contest. */
    const val MAX_PARTICIPANTS = 8

    /** Challenges a learner may make a day (rematches included). */
    const val CHALLENGES_PER_DAY = 10

    /**
     * Invitation links a learner may make a day. Direct invitations need no limit of their own:
     * there is at most one per recipient and challenge, and challenges are limited above.
     */
    const val LINKS_PER_DAY = 30

    /** The rate-limit actions (limits/{uid}/actions/{action}) the rules count these in. */
    internal const val CHALLENGE_ACTION = "challenge"
    internal const val LINK_ACTION = "challengeLink"
}
