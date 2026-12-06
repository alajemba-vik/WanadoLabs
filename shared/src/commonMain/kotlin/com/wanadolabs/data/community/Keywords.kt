package com.wanadolabs.data.community

/**
 * Search for the community library without a search service. Firestore has no full-text search, so
 * each lab stores a short list of keywords and a search asks for labs whose list contains one typed
 * word (`array-contains`, the one such filter a query may have); the page that comes back is then
 * narrowed on the device by the other words. Both sides use [wordsOf], so a lab and a search always
 * agree on what a word is.
 *
 * A lab's keywords: every word of its title with each of its prefixes of [PREFIX_MIN] letters or
 * more (so typing "resis" finds "Resistors"), then the words of its summary, then the first words
 * of its description, at most [CommunityLimits.KEYWORDS_MAX].
 */
object Keywords {
    /** The shortest title prefix stored; shorter ones would match nearly every lab. */
    const val PREFIX_MIN = 3

    /** The shortest word kept ("pc", "ic" and "5v" matter here). */
    private const val WORD_MIN = 2

    /** Words too common to search by. */
    private val STOP_WORDS =
        ("a an and are as at be by for from how in into is it its of on or that the this to " +
                "what when why with you your")
            .split(' ')
            .toSet()

    /** Letters with accents, and the plain letter each searches as. */
    private val FOLDS: Map<Char, Char> = buildMap {
        "àáâãäåā".forEach { put(it, 'a') }
        "çćč".forEach { put(it, 'c') }
        "èéêëēė".forEach { put(it, 'e') }
        "ìíîïī".forEach { put(it, 'i') }
        "ñń".forEach { put(it, 'n') }
        "òóôõöøō".forEach { put(it, 'o') }
        "ùúûüū".forEach { put(it, 'u') }
        "ýÿ".forEach { put(it, 'y') }
        "śš".forEach { put(it, 's') }
        "źžż".forEach { put(it, 'z') }
    }

    /** The keywords a lab with this [title], [summary] and [description] is found by. */
    fun forLab(title: String, summary: String, description: String?): List<String> {
        val titleWords = wordsOf(title)
        val prefixes = titleWords.flatMap { word ->
            (PREFIX_MIN until word.length).map { word.take(it) }
        }
        return (titleWords + prefixes + wordsOf(summary) + wordsOf(description.orEmpty()))
            .distinct()
            .take(CommunityLimits.KEYWORDS_MAX)
    }

    /**
     * The word a search for [text] asks Firestore for: its longest word, the one most likely to
     * narrow the list. Null when [text] holds no word to search by.
     */
    fun queryWord(text: String): String? = wordsOf(text).maxByOrNull { it.length }

    /**
     * Whether a lab with [keywords] matches every word of [text]: each is one of its keywords or
     * begins one.
     */
    fun matches(keywords: List<String>, text: String): Boolean =
        wordsOf(text).all { word -> keywords.any { it.startsWith(word) } }

    /** [text]'s searchable words: lower-case, accents folded, common words dropped, in order. */
    fun wordsOf(text: String): List<String> =
        text
            .lowercase()
            .map { FOLDS[it] ?: it }
            .joinToString("")
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= WORD_MIN && it !in STOP_WORDS }
            .distinct()
}
