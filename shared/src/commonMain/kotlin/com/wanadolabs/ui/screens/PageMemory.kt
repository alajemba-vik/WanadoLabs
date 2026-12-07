package com.wanadolabs.ui.screens

/**
 * What a page last showed, kept while the app runs. A page you leave (Leagues, a challenge) gives
 * its reading here, and the next time it opens it shows that at once and refreshes quietly behind
 * it, as apps do, instead of loading from nothing. Each reading names the account it belongs to, so
 * another account never sees it.
 */
class PageMemory {
    private val pages = mutableMapOf<String, Any>()

    /** The reading kept under [key], if it was kept as a [T]. */
    inline fun <reified T : Any> recall(key: String): T? = peek(key) as? T

    fun peek(key: String): Any? = pages[key]

    fun keep(key: String, page: Any) {
        pages[key] = page
    }
}
