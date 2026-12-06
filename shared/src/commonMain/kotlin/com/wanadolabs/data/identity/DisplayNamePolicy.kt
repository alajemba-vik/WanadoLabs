package com.wanadolabs.data.identity

/**
 * What a display name may be: an alias of [MIN_LENGTH] to [MAX_LENGTH] characters, starting with a
 * letter or digit, with no contact details and no word on [BlockedWords].
 *
 * The security rules check the length, the characters, the digit run and web addresses
 * (`isDisplayName()` in firebase/firestore.rules). Rules can't hold a word list worth the name, so
 * the words and domains are checked here only (docs/SOCIAL_BACKEND.md, "What the rules can't
 * prove").
 */
object DisplayNamePolicy {
    const val MIN_LENGTH = 2
    const val MAX_LENGTH = 24

    /** The longest run of digits allowed: five or more could be a phone number. */
    const val MAX_DIGIT_RUN = 4

    /** The characters a display name is made of (mirrored in the rules). */
    const val CHARACTERS_PATTERN = "^[A-Za-z0-9][A-Za-z0-9 ._'-]*$"

    private val CHARACTERS = Regex(CHARACTERS_PATTERN)
    private val DIGIT_RUN = Regex("[0-9]{${MAX_DIGIT_RUN + 1},}")
    private val SPACES = Regex("\\s+")

    /** The form [raw] is stored in: trimmed, with each run of spaces made one space. */
    fun normalise(raw: String): String = raw.trim().replace(SPACES, " ")

    /** Why [name], already [normalise]d, can't be a display name, or null when it can. */
    fun problemWith(name: String): ProfileProblem? =
        when {
            name.length !in MIN_LENGTH..MAX_LENGTH -> ProfileProblem.DISPLAY_NAME_LENGTH
            !CHARACTERS.matches(name) -> ProfileProblem.DISPLAY_NAME_CHARACTERS
            DIGIT_RUN.containsMatchIn(name) || BlockedWords.looksLikeAnAddress(name) ->
                ProfileProblem.DISPLAY_NAME_CONTACT
            BlockedWords.isIn(name) -> ProfileProblem.DISPLAY_NAME_WORDS
            else -> null
        }

    /** [raw] normalised, or a [ProfileException] saying why it can't be a display name. */
    fun validated(raw: String): String {
        val name = normalise(raw)
        problemWith(name)?.let { throw ProfileException(it) }
        return name
    }
}

/**
 * The words a display name may not hold, and the signs of a web address. This is the one list the
 * app filters names with; extend it here.
 *
 * Names are folded before matching: lower-cased, with digits read as the letters they stand in for
 * (`4` as `a`, `0` as `o`, …), so `B4dW0rd` is caught as `badword`.
 */
object BlockedWords {
    /** Refused wherever they appear, even inside a longer word or split by dots and spaces. */
    private val ANYWHERE =
        setOf(
            "fuck",
            "shit",
            "bitch",
            "nigger",
            "nigga",
            "faggot",
            "whore",
            "slut",
            "porn",
            "nazi",
            "hitler",
            "killyourself",
        )

    /**
     * Refused only as a whole word, because they hide inside innocent ones (grape, Hancock,
     * Scunthorpe, swanky).
     */
    private val WHOLE_WORDS =
        setOf(
            "rape",
            "dick",
            "cock",
            "cunt",
            "pussy",
            "fag",
            "wank",
            "retard",
            "kys",
            "sex",
            "xxx",
        )

    /** Endings that make a name read as a web address. */
    private val DOMAINS =
        setOf("com", "net", "org", "io", "me", "gg", "co", "uk", "tv", "app", "dev")

    private val LOOKALIKES =
        mapOf('0' to 'o', '1' to 'i', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't', '8' to 'b')
    private val NOT_LETTER = Regex("[^a-z]+")

    /** Whether [name] holds a blocked word. */
    fun isIn(name: String): Boolean {
        val folded = fold(name)
        val joined = folded.replace(NOT_LETTER, "")
        val words = folded.split(NOT_LETTER).toSet()
        return ANYWHERE.any { it in joined } || WHOLE_WORDS.any { it in words }
    }

    /** Whether [name] contains `http`, `www` or a dot followed by a domain ending. */
    fun looksLikeAnAddress(name: String): Boolean {
        val lower = name.lowercase()
        if ("http" in lower || "www" in lower) return true
        return lower.split('.').drop(1).any { part -> part.substringBefore(' ') in DOMAINS }
    }

    private fun fold(name: String): String =
        name.lowercase().map { LOOKALIKES[it] ?: it }.joinToString("")
}
