package com.wanadolabs.data.league

import kotlin.time.Duration.Companion.days

/**
 * Every limit a league keeps. The security rules check each one again (functions such as
 * `leagueNameMax()` in firebase/firestore.rules), and RulesMirrorTest fails when the two differ, so
 * change a number in both places at once. The points a round earns are in
 * [com.wanadolabs.data.progression.LeaguePointsPolicy].
 */
object LeaguePolicy {
    /** A league's name, trimmed, on one line. */
    val NAME_LENGTH = 3..40

    const val DESCRIPTION_MAX = 280

    /** How many members a league may have, its owner included. */
    val MEMBER_LIMIT = 2..30

    /** How long a round stays open after the owner starts it, unless everyone finishes sooner. */
    val ROUND_TIME = 7.days

    /** How long an invitation works after it is made. */
    val INVITATION_TIME = 7.days

    /**
     * Leagues a learner may start in one rate window
     * ([com.wanadolabs.data.remote.firestore.RateLimits]).
     */
    const val CREATES_PER_WINDOW = 3

    /** League invitations a learner may make in one rate window. */
    const val INVITES_PER_WINDOW = 30

    /**
     * What a name or description may not contain, matched in lower case: an email address, a link
     * or a phone number. Every member and anyone holding an invitation reads them, and leagues are
     * for learners who may be young. The rules match the same alternatives.
     */
    const val CONTACT_DETAILS = "@|http|www|[0-9]{5}"

    private val contactDetails = Regex(CONTACT_DETAILS)

    /** Whether [name] may be a league's name: already trimmed, on one line, no contact details. */
    fun isValidName(name: String): Boolean =
        name.length in NAME_LENGTH &&
            name.trim() == name &&
            '\n' !in name &&
            !hasContactDetails(name)

    /** Whether [description] may be a league's description. */
    fun isValidDescription(description: String): Boolean =
        description.length <= DESCRIPTION_MAX && !hasContactDetails(description)

    private fun hasContactDetails(text: String): Boolean =
        contactDetails.containsMatchIn(text.lowercase())
}
