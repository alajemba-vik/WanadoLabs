package com.wanadolabs.data.league

/**
 * Why a league call could not go ahead, where the league knows more than the database's own
 * [com.wanadolabs.data.remote.firestore.FirestoreProblem]. Invitations that can't be used fail with
 * an [com.wanadolabs.data.invitation.InvitationProblem] instead. The screens put each into words
 * (strings_social.xml).
 */
enum class LeagueProblem {
    /** Leagues need an account; nobody is signed in. */
    SIGN_IN_FIRST,
    /** The name is too short or long, spans lines, or holds contact details ([LeaguePolicy]). */
    NAME_INVALID,
    /** The description is too long or holds contact details. */
    DESCRIPTION_INVALID,
    /** The learner has started [LeaguePolicy.CREATES_PER_WINDOW] leagues in this window. */
    CREATE_LIMIT,
    /** The learner has made [LeaguePolicy.INVITES_PER_WINDOW] invitations in this window. */
    INVITE_LIMIT,
    /** The learner is not (or no longer) a member of the league. */
    NOT_A_MEMBER,
    /** Only the league's owner may do this. */
    NOT_OWNER,
    /** Every place in the league is taken, so an invitation would lead nowhere. */
    FULL,
    /** The learner invited is a member already. */
    ALREADY_MEMBER,
    /**
     * The learner can't be invited directly: not a previous opponent, or they don't take such
     * invitations. Which one is not said, so a block stays private.
     */
    CANNOT_INVITE,
    /** A round is still open; the next can start when it ends. */
    ROUND_ACTIVE,
    /** The round has ended: its time ran out or everyone finished. */
    ROUND_CLOSED,
    /** The learner joined after the round started, so they play from the next one. */
    NOT_ELIGIBLE,
    /**
     * A result doesn't follow the attempt as the server holds it: an earlier lab is missing, or
     * another device already recorded a different result for this lab.
     */
    OUT_OF_ORDER,
    /** The catalog has too few labs to draw a round with that scope, difficulty and length. */
    NO_LABS,
}

/** A league call could not go ahead because of [problem]. The message is for logs only. */
class LeagueException(val problem: LeagueProblem) : Exception(problem.name)
