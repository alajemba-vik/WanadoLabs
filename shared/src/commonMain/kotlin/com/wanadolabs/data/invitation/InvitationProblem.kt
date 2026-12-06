package com.wanadolabs.data.invitation

/**
 * Why an invitation could not be used, for challenge and league invitations alike. The screens put
 * each into words (strings_social.xml).
 */
enum class InvitationProblem {
    /** No invitation has that token: mistyped, or never made. */
    INVALID,
    EXPIRED,
    /** The person who sent it withdrew it. */
    REVOKED,
    /** Every place it offered is taken. */
    USED_UP,
    /** A direct invitation meant for someone else. */
    NOT_FOR_YOU,
    /** The challenge or league it leads to is full, finished or closed. */
    CLOSED,
    /**
     * The rules refused the join although everything the app can see allows it: one of the two
     * learners blocked the other. Which one is never said.
     */
    UNAVAILABLE,
    /** Signed out: the app keeps the invitation and continues after sign-in. */
    SIGN_IN_FIRST,
}

/** An invitation could not be used because of [problem]. The message is for logs only. */
class InvitationException(val problem: InvitationProblem) : Exception(problem.name)
