package com.wanadolabs.data.identity

import kotlin.time.Duration.Companion.days

/**
 * What a username may be. A username is unique after normalisation: its normalised form is the id
 * of its reservation at usernames/{username}, so Firestore itself refuses a second holder.
 *
 * The security rules repeat every rule here (`isUsername()` and the `username…()` constants in
 * firebase/firestore.rules); RulesMirrorTest and IdentityRulesMirrorTest fail when they differ.
 */
object UsernamePolicy {
    const val MIN_LENGTH = 3
    const val MAX_LENGTH = 20

    /** How long a learner waits between two username changes, so names can't be churned. */
    val CHANGE_INTERVAL = 30.days

    /**
     * Names nobody may hold, so no learner can pass for the app, its guide or its moderators.
     * Mirrored by `usernameReserved()` in the rules.
     */
    val RESERVED: List<String> =
        listOf(
            "admin",
            "administrator",
            "moderator",
            "mod",
            "support",
            "help",
            "system",
            "official",
            "staff",
            "root",
            "wanadolabs",
            "wanado",
            "puffpuff",
            "puff_puff",
            "null",
            "undefined",
        )

    /** The characters a normalised username is made of (mirrored in the rules). */
    const val CHARACTERS_PATTERN = "^[a-z0-9_]+$"

    private val CHARACTERS = Regex(CHARACTERS_PATTERN)

    /**
     * The form [raw] is stored and compared in: trimmed and lower-cased. Anything else (an accent,
     * a space, a symbol) is refused by [problemWith] rather than changed, so what the learner sees
     * is what they get.
     */
    fun normalise(raw: String): String = raw.trim().lowercase()

    /** Why [username], already [normalise]d, can't be held, or null when it can. */
    fun problemWith(username: String): ProfileProblem? =
        when {
            username.length < MIN_LENGTH -> ProfileProblem.USERNAME_TOO_SHORT
            username.length > MAX_LENGTH -> ProfileProblem.USERNAME_TOO_LONG
            !CHARACTERS.matches(username) -> ProfileProblem.USERNAME_CHARACTERS
            username in RESERVED -> ProfileProblem.USERNAME_RESERVED
            else -> null
        }

    /** [raw] normalised, or a [ProfileException] saying why it can't be a username. */
    fun validated(raw: String): String {
        val username = normalise(raw)
        problemWith(username)?.let { throw ProfileException(it) }
        return username
    }
}
